/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.s.dataobject;

import static java.util.Collections.emptyList;
import static java.util.Collections.unmodifiableList;
import static java.util.Comparator.comparingInt;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toList;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.eclipse.scout.sdk.core.java.JavaTypes;
import org.eclipse.scout.sdk.core.java.builder.IJavaBuilderContext;
import org.eclipse.scout.sdk.core.java.builder.JavaBuilderContext;
import org.eclipse.scout.sdk.core.java.builder.comment.IJavaElementCommentBuilder;
import org.eclipse.scout.sdk.core.java.builder.comment.JavaElementCommentBuilder;
import org.eclipse.scout.sdk.core.java.generator.IAnnotatableGenerator;
import org.eclipse.scout.sdk.core.java.generator.method.IMethodGenerator;
import org.eclipse.scout.sdk.core.java.imports.CompilationUnitScopedImportCollector;
import org.eclipse.scout.sdk.core.java.imports.ImportCollector;
import org.eclipse.scout.sdk.core.java.imports.ImportValidator;
import org.eclipse.scout.sdk.core.java.model.api.IAnnotatable;
import org.eclipse.scout.sdk.core.java.model.api.IAnnotation;
import org.eclipse.scout.sdk.core.java.model.api.ICompilationUnit;
import org.eclipse.scout.sdk.core.java.model.api.IJavaElement;
import org.eclipse.scout.sdk.core.java.model.api.IMethod;
import org.eclipse.scout.sdk.core.java.model.api.IType;
import org.eclipse.scout.sdk.core.java.model.api.MissingTypeException;
import org.eclipse.scout.sdk.core.log.SdkLog;
import org.eclipse.scout.sdk.core.s.environment.IEnvironment;
import org.eclipse.scout.sdk.core.s.environment.IFuture;
import org.eclipse.scout.sdk.core.s.environment.IProgress;
import org.eclipse.scout.sdk.core.s.environment.SdkFuture;
import org.eclipse.scout.sdk.core.s.java.annotation.GeneratedAnnotation;
import org.eclipse.scout.sdk.core.s.java.apidef.IScoutAnnotationApi;
import org.eclipse.scout.sdk.core.s.java.apidef.IScoutApi;
import org.eclipse.scout.sdk.core.s.java.generator.annotation.ScoutAnnotationGenerator;
import org.eclipse.scout.sdk.core.s.java.generator.method.IScoutMethodGenerator;
import org.eclipse.scout.sdk.core.s.java.generator.method.ScoutDoMethodGenerator;
import org.eclipse.scout.sdk.core.util.SourceRegions;
import org.eclipse.scout.sdk.core.util.SourceSyntax;
import org.eclipse.scout.sdk.core.util.Strings;

@SuppressWarnings("MethodMayBeStatic")
public class DoConvenienceMethodsUpdateOperation implements BiConsumer<IEnvironment, IProgress> {

  private static final Pattern IMPORT_PATTERN = Pattern.compile(JavaTypes.IMPORT + "\\s+[\\w.]+;");
  private static final Pattern PACKAGE_PATTERN = Pattern.compile("package\\s+[\\w.]+\\s*;");
  private static final Comparator<Replacement> REPLACEMENT_COMPARATOR = comparingInt(Replacement::offset).thenComparing(Replacement::order);

  private final List<IType> m_dataObjects = new ArrayList<>();
  private String m_lineSeparator;

  @Override
  public void accept(IEnvironment environment, IProgress progress) {
    var dataObjectsByCompilationUnit = dataObjects().stream()
        .distinct()
        .collect(groupingBy(IType::requireCompilationUnit, LinkedHashMap::new, toList()));
    progress.init(dataObjectsByCompilationUnit.size(), toString());
    var writeOperations = dataObjectsByCompilationUnit.entrySet().stream()
        .flatMap(e -> updateCompilationUnit(e.getKey(), e.getValue(), environment, progress.newChild(1)).stream())
        .toList();
    SdkFuture.awaitAll(writeOperations);
    if (writeOperations.stream().anyMatch(IFuture::isCancelled)) {
      throw new CancellationException("The update of the DO convenience methods was canceled.");
    }
  }

  /**
   * @param dataObjects
   *          All data objects to update in the given {@link ICompilationUnit}. Must not be empty.
   */
  protected Optional<IFuture<IType>> updateCompilationUnit(ICompilationUnit compilationUnit, List<IType> dataObjects, IEnvironment environment, IProgress progress) {
    var models = dataObjects.stream()
        .flatMap(dataObject -> DataObjectModel.wrap(dataObject).stream())
        .toList();
    return buildNewSource(compilationUnit, models)
        .map(newSrc -> write(newSrc, dataObjects.getFirst(), environment, progress));
  }

  protected IFuture<IType> write(CharSequence newSource, IType dataObjectType, IEnvironment environment, IProgress progress) {
    return environment.writeCompilationUnitAsync(newSource, dataObjectType.requireCompilationUnit(), progress);
  }

  protected Optional<CharSequence> buildNewSource(ICompilationUnit compilationUnit, Collection<DataObjectModel> dataObjects) {
    var originalSource = compilationUnit.source();
    if (originalSource.isEmpty()) {
      return Optional.empty(); // cannot update. no source available
    }

    var cuSource = originalSource.orElseThrow().asCharSequence();
    var buildContext = createBuildContext(compilationUnit);
    var replacements = dataObjects.stream()
        .flatMap(dataObject -> buildReplacementsFor(dataObject, cuSource, buildContext).stream())
        .sorted(REPLACEMENT_COMPARATOR)
        .toList();
    if (replacements.isEmpty()) {
      return Optional.empty(); // nothing to do
    }
    return Optional.of(insertMissingImports(buildContext, applyModifications(replacements, cuSource)));
  }

  /**
   * @return A context that collects the imports missing in the given {@link ICompilationUnit}.
   */
  protected IJavaBuilderContext createBuildContext(ICompilationUnit compilationUnit) {
    var importCollector = new ImportCollector(new JavaBuilderContext(compilationUnit.javaEnvironment()));
    compilationUnit.imports()
        .filter(existingImport -> !existingImport.isStatic())
        .forEach(existingImport -> importCollector.addImport(existingImport.name(), true));
    var scopedCollector = new CompilationUnitScopedImportCollector(importCollector, compilationUnit.containingPackage().elementName());
    return new JavaBuilderContext(null, new ImportValidator(scopedCollector));
  }

  protected List<Replacement> buildReplacementsFor(DataObjectModel dataObject, CharSequence cuSource, IJavaBuilderContext buildContext) {
    var dataObjectType = dataObject.unwrap();
    var replacedMethods = new HashSet<IMethod>();
    var scoutApi = dataObjectType.javaEnvironment().requireApi(IScoutApi.class);
    var insertIndex = endOfTypeBody(dataObjectType);

    // methods to add or update 
    var replacements = dataObject
        .nodes().stream()
        .flatMap(node -> buildMethodGeneratorsFor(node, dataObjectType, scoutApi))
        .flatMap(gen -> buildReplacements(gen, dataObjectType, insertIndex, cuSource, buildContext, replacedMethods))
        .collect(toList());

    // already existing methods which are no longer necessary: all annotated methods which are not updated
    dataObjectType.methods()
        .withAnnotationFrom(IScoutApi.class, IScoutApi::Generated)
        .stream()
        .filter(m -> !replacedMethods.contains(m))
        .filter(this::hasDoConvenienceGeneratedAnnotation)
        .map(m -> toMethodDeleteReplacement(m, cuSource))
        .forEach(replacements::add);
    replacements.sort(REPLACEMENT_COMPARATOR);
    addConvenienceMethodsMarkerCommentToFirst(replacements);
    return replacements;
  }

  protected void addConvenienceMethodsMarkerCommentToFirst(Collection<Replacement> replacements) {
    replacements.stream()
        .filter(r -> !r.newSource().isEmpty()) // not a delete replacement
        .findFirst()
        .ifPresent(r -> r.setNewSource(lineSeparator() + ScoutDoMethodGenerator.convenienceMethodsMarkerComment(lineSeparator()) + lineSeparator() + r.newSource()));
  }

  protected CharSequence insertMissingImports(IJavaBuilderContext buildContext, CharSequence newSource) {
    var importsToAdd = buildContext
        .validator().importCollector()
        .createImportDeclarations(false)
        .collect(joining(lineSeparator(), lineSeparator(), ""));
    if (Strings.isBlank(importsToAdd)) {
      return newSource;
    }
    var regions = SourceRegions.parse(newSource, SourceSyntax.JAVA);
    return endOfFirstMatchInCode(IMPORT_PATTERN, newSource, regions)
        .map(pos -> insertInto(newSource, importsToAdd, pos))
        .or(() -> endOfFirstMatchInCode(PACKAGE_PATTERN, newSource, regions)
            .map(pos -> insertInto(newSource, lineSeparator() + importsToAdd, pos)))
        .orElseGet(() -> insertInto(newSource, importsToAdd + lineSeparator(), 0));
  }

  private static Optional<Integer> endOfFirstMatchInCode(Pattern pattern, CharSequence source, SourceRegions regions) {
    return pattern.matcher(source).results()
        .filter(r -> regions.isInCode(r.start()))
        .findFirst()
        .map(MatchResult::end);
  }

  protected CharSequence insertInto(CharSequence target, String insertText, int pos) {
    return new StringBuilder(target).insert(pos, insertText);
  }

  protected CharSequence applyModifications(Iterable<Replacement> replacements, CharSequence originalSource) {
    var newSource = new StringBuilder();
    var startPos = 0;
    for (var replacement : replacements) {
      newSource.append(originalSource, startPos, replacement.offset());
      newSource.append(replacement.newSource());
      startPos = replacement.offset() + replacement.length();
    }
    newSource.append(originalSource, startPos, originalSource.length());
    return newSource.toString();
  }

  /**
   * @return {@code true} if the given {@link IMethod} has the given identifier. {@code false} if not or if a parameter
   *         type of the {@link IMethod} does not exist.
   */
  protected boolean hasIdentifier(IMethod method, String identifier) {
    try {
      return identifier.equals(method.identifier());
    }
    catch (MissingTypeException e) {
      SdkLog.debug("Method '{}' in type '{}' has parameter types which cannot be found.", method.elementName(), method.requireDeclaringType().name(), e);
      return false;
    }
  }

  /**
   * @return The position in the compilation unit after the last member or comment in the body of the given {@link IType}.
   */
  protected int endOfTypeBody(IJavaElement type) {
    var typeSource = type.source().orElseThrow();
    var source = typeSource.asCharSequence();
    var regions = SourceRegions.parse(source, SourceSyntax.JAVA);
    var pos = source.length() - 1;
    while (source.charAt(pos) != '}' || !regions.isInCode(pos)) {
      pos--; // the source of a type may include comments after the closing brace
    }
    while (Character.isWhitespace(source.charAt(pos - 1))) {
      pos--;
    }
    return typeSource.start() + pos;
  }

  protected Stream<Replacement> buildReplacements(IMethodGenerator<?, ?> generator, IType dataObjectType, int insertIndex, CharSequence cuSource, IJavaBuilderContext context, Collection<IMethod> replacedMethods) {
    var methodIdentifier = generator.identifier(context);
    var existingMethod = dataObjectType
        .methods()
        .withName(generator.elementName(context).orElseThrow()).stream()
        .filter(m -> hasIdentifier(m, methodIdentifier))
        .findAny();

    var newSource = generator.toJavaSource(context); // pass a shared BuilderContext to collect imports
    var newMethodReplacement = new Replacement(insertIndex, 0, newSource);
    if (existingMethod.isEmpty()) {
      return Stream.of(newMethodReplacement);
    }

    // additionally delete existing method
    var methodToDelete = existingMethod.orElseThrow();
    replacedMethods.add(methodToDelete);
    var methodDeleteReplacement = toMethodDeleteReplacement(methodToDelete, cuSource);
    return Stream.of(methodDeleteReplacement, newMethodReplacement);
  }

  protected boolean hasDoConvenienceGeneratedAnnotation(IAnnotatable annotatable) {
    var generatedValues = annotatable.annotations()
        .withManagedWrapper(GeneratedAnnotation.class)
        .first()
        .map(GeneratedAnnotation::value)
        .map(Arrays::asList)
        .orElse(emptyList());
    if (generatedValues.isEmpty()) {
      return false;
    }
    return generatedValues.contains(ScoutAnnotationGenerator.DO_CONVENIENCE_METHODS_GENERATED_COMMENT);
  }

  protected Replacement toMethodDeleteReplacement(IMethod method, CharSequence cuSource) {
    var sourceRange = method.source().orElseThrow();
    var methodStartOffset = sourceRange.start();

    var declarationStartRelativeToMethodSource = method.sourceOfDeclaration().orElseThrow().start() - sourceRange.start();
    var pos = Strings.indexOf(ScoutDoMethodGenerator.CONVENIENCE_METHOD_MARKER_START, sourceRange.asCharSequence(), 0, declarationStartRelativeToMethodSource);
    if (pos > 0) {
      // if a convenience marker comment start is found before the method declaration start
      methodStartOffset += pos;
    }
    while (methodStartOffset >= 1 && Character.isWhitespace(cuSource.charAt(methodStartOffset - 1))) {
      methodStartOffset--;
    }
    return new Replacement(methodStartOffset, sourceRange.end() - methodStartOffset + 1, "");
  }

  protected Stream<IScoutMethodGenerator<?, ?>> buildMethodGeneratorsFor(DataObjectNode node, IType owner, IScoutAnnotationApi scoutApi) {
    return ScoutDoMethodGenerator.createConvenienceMethods(node.name(), node.kind(), node.dataType().reference(), node.isInherited(), owner)
        .map(generator -> addAnnotationsAndJavaDoc(generator, node, scoutApi));
  }

  protected IScoutMethodGenerator<?, ?> addAnnotationsAndJavaDoc(IScoutMethodGenerator<?, ?> generator, DataObjectNode node, IScoutAnnotationApi scoutApi) {
    copyAnnotations(node.method(), generator, scoutApi);
    if (node.hasJavaDoc()) {
      generator.withComment(b -> appendJavaDocLink(b, node.name()));
    }
    return generator;
  }

  protected void copyAnnotations(IAnnotatable source, IAnnotatableGenerator<?> target, IScoutAnnotationApi scoutApi) {
    source.annotations().stream()
        .filter(a -> !isAnnotationIgnoredForCopy(a, scoutApi))
        .map(IAnnotation::toWorkingCopy)
        .forEach(target::withAnnotation);
  }

  protected boolean isAnnotationIgnoredForCopy(IAnnotation a, IScoutAnnotationApi scoutApi) {
    var annotationFqn = a.type().name();
    return Override.class.getName().equals(annotationFqn)
        || scoutApi.AttributeName().fqn().equals(annotationFqn)
        || scoutApi.ValueFormat().fqn().equals(annotationFqn);
  }

  protected void appendJavaDocLink(IJavaElementCommentBuilder<?> b, String name) {
    b.appendJavaDocStart().nl()
        .append("* See ").appendLink(JavaElementCommentBuilder.LINK_MEMBER_DELIMITER + name + "()").append('.').nl()
        .appendBlockCommentEnd().nl();
  }

  protected static class Replacement {

    private static final AtomicLong ORDER_SEQUENCE = new AtomicLong();
    private final int m_offset;
    private final int m_length;
    private CharSequence m_newSource;
    private final long m_order;

    public Replacement(int offset, int length, CharSequence newSource) {
      m_offset = offset;
      m_length = length;
      m_newSource = newSource;
      m_order = ORDER_SEQUENCE.incrementAndGet();
    }

    public int offset() {
      return m_offset;
    }

    public int length() {
      return m_length;
    }

    public long order() {
      return m_order;
    }

    public CharSequence newSource() {
      return m_newSource;
    }

    public void setNewSource(CharSequence src) {
      m_newSource = src;
    }
  }

  public List<IType> dataObjects() {
    return unmodifiableList(m_dataObjects);
  }

  public DoConvenienceMethodsUpdateOperation withDataObjects(Collection<IType> dos) {
    m_dataObjects.clear();
    m_dataObjects.addAll(dos);
    return this;
  }

  public DoConvenienceMethodsUpdateOperation withLineSeparator(String lineSeparator) {
    m_lineSeparator = lineSeparator;
    return this;
  }

  public String lineSeparator() {
    return m_lineSeparator;
  }

  @Override
  public String toString() {
    return "Update DataObject convenience methods";
  }
}
