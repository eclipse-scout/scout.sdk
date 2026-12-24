/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.java.testing;

import static java.lang.System.lineSeparator;
import static java.util.function.Function.identity;
import static java.util.stream.Collectors.joining;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.eclipse.scout.sdk.core.builder.ISourceBuilder;
import org.eclipse.scout.sdk.core.generator.ISourceGenerator;
import org.eclipse.scout.sdk.core.java.JavaTypes;
import org.eclipse.scout.sdk.core.java.apidef.Api;
import org.eclipse.scout.sdk.core.java.apidef.Api.ChildElementType;
import org.eclipse.scout.sdk.core.java.apidef.IApiSpecification;
import org.eclipse.scout.sdk.core.java.apidef.ITypeNameSupplier;
import org.eclipse.scout.sdk.core.java.builder.JavaBuilderContext;
import org.eclipse.scout.sdk.core.java.generator.compilationunit.ICompilationUnitGenerator;
import org.eclipse.scout.sdk.core.java.model.api.Flags;
import org.eclipse.scout.sdk.core.java.model.api.IAnnotatable;
import org.eclipse.scout.sdk.core.java.model.api.IAnnotation;
import org.eclipse.scout.sdk.core.java.model.api.IField;
import org.eclipse.scout.sdk.core.java.model.api.IJavaEnvironment;
import org.eclipse.scout.sdk.core.java.model.api.IMember;
import org.eclipse.scout.sdk.core.java.model.api.IMethod;
import org.eclipse.scout.sdk.core.java.model.api.IType;
import org.eclipse.scout.sdk.core.testing.SdkAssertions;
import org.eclipse.scout.sdk.core.util.Ensure;
import org.eclipse.scout.sdk.core.util.SuperHierarchySpliterator.ISuperHierarchyElement;

/**
 * <h3>{@link SdkJavaAssertions}</h3>
 *
 * @since 3.9.0 2013-04-05
 */
public final class SdkJavaAssertions {

  private SdkJavaAssertions() {
  }

  /**
   * Asserts that the primary class with given simple name, qualifier and source compiles within the given
   * {@link IJavaEnvironment}.
   *
   * @param env
   *     The {@link IJavaEnvironment} to do the compilation.
   * @param source
   *     The source of the whole compilation unit of the given primary class.
   * @param qualifier
   *     The qualifier of the class (e.g. org.eclipse.scout.sdk.test)
   * @param simpleName
   *     The simple name of the class (e.g. MyClass)
   * @return The {@link IType} representing the given type and source.
   * @throws AssertionError
   *     if the given type has compile-errors within the given {@link IJavaEnvironment}.
   */
  public static IType assertNoCompileErrors(IJavaEnvironment env, CharSequence source, String qualifier, String simpleName) {
    return assertNoCompileErrors(CoreJavaTestingUtils.registerCompilationUnit(env, source, qualifier, simpleName));
  }

  /**
   * Asserts that the compilation unit created using the specified {@link ICompilationUnitGenerator} compiles within the
   * specified {@link IJavaEnvironment}.
   *
   * @param env
   *     The {@link IJavaEnvironment} to do the compilation.
   * @param generator
   *     The {@link ICompilationUnitGenerator} to build.
   * @return The {@link IType} that corresponds to the main type of the specified {@link ICompilationUnitGenerator}.
   */
  public static IType assertNoCompileErrors(IJavaEnvironment env, ICompilationUnitGenerator<?> generator) {
    return assertNoCompileErrors(CoreJavaTestingUtils.registerCompilationUnit(env, generator));
  }

  /**
   * Asserts that the specified {@link IType} has no compile errors.
   *
   * @param t
   *     The {@link IType} to check. Must not be {@code null}.
   * @return the input {@link IType}.
   * @throws AssertionError
   *     if there are compilation errors.
   */
  @SuppressWarnings("HardcodedLineSeparator")
  public static IType assertNoCompileErrors(IType t) {
    var compileErrors = t.javaEnvironment().compileErrors(t);
    if (compileErrors.isEmpty()) {
      return t;
    }

    var errors = String.join("\n", compileErrors);
    var msg = "Compilation Failure: \n" + errors + "\nSource:\n" + t.requireCompilationUnit().source().orElseThrow();
    throw new AssertionError(msg);
  }

  /**
   * Asserts that the source output of the given {@link ISourceGenerator} equals the content of the given file path.
   *
   * @param env
   *     The {@link IJavaEnvironment} in which the specified {@link ISourceGenerator} should be executed. Must not
   *     be {@code null}.
   * @param fileWithExpectedContent
   *     The absolute path on the java classpath where the reference file can be found.
   * @param generator
   *     The {@link ISourceGenerator} to use. Must not be {@code null}.
   */
  public static void assertEqualsRefFile(IJavaEnvironment env, String fileWithExpectedContent, ISourceGenerator<ISourceBuilder<?>> generator) {
    CharSequence src = Ensure.notNull(generator).toSource(identity(), new JavaBuilderContext(Ensure.notNull(env)));
    SdkAssertions.assertEqualsRefFile(fileWithExpectedContent, src);
  }

  /**
   * @see SdkJavaAssertions#assertTypeExists(IType, CharSequence, String)
   */
  public static IType assertTypeExists(IType declaringType, CharSequence typeName) {
    return assertTypeExists(declaringType, typeName, null);
  }

  /**
   * fails if the {@code declaringType} does not contain an inner type named {@code typeName}.
   *
   * @return the type if found.
   */
  public static IType assertTypeExists(IType declaringType, CharSequence typeName, String message) {
    assertNotNull(declaringType);

    return declaringType.innerTypes().withSimpleName(typeName).first()
        .orElseThrow(() -> new AssertionError(message == null
            ? "Type '" + typeName + "' in type '" + declaringType.name() + "' does not exist!"
            : message));
  }

  public static IMethod assertMethodExist(IType type, CharSequence methodName) {
    return assertMethodExist(type, methodName, new String[0]);
  }

  public static IMethod assertMethodExist(IType type, CharSequence methodName, String[] parameterTypes) {
    return assertMethodExist(type, methodName, parameterTypes, null);
  }

  /**
   * fails if the {@code type} does not contain a method named {@code methodName}.
   *
   * @return the method if found
   */
  public static IMethod assertMethodExist(IType type, CharSequence methodName, String[] parameterTypes, String message) {
    var methodId = JavaTypes.createMethodIdentifier(methodName, Arrays.asList(parameterTypes));
    return type.methods().stream()
        .filter(method -> method.identifier(true).equals(methodId))
        .findAny()
        .orElseThrow(() -> {
          if (message != null) {
            return new AssertionError(message);
          }
          var parameters = Arrays.stream(parameterTypes)
              .map(parameterType -> "'" + parameterType + "'")
              .collect(joining(", "));
          return new AssertionError("Method '" + methodName + "' in type '" + type.name() + "' does not exist! [parameters: " + parameters + ']');
        });
  }

  public static void assertMethodReturnType(IMethod method, ITypeNameSupplier expectedType) {
    assertMethodReturnType(method, expectedType.fqn());
  }

  public static void assertMethodReturnType(IMethod method, ITypeNameSupplier expectedType, String message) {
    assertMethodReturnType(method, expectedType.fqn(), message);
  }

  public static void assertMethodReturnType(IMethod method, String expectedType) {
    assertMethodReturnType(method, expectedType, "Method return type not equal!");
  }

  public static void assertMethodReturnType(IMethod method, String expectedType, String message) {
    var typeRef = method.requireReturnType().reference();
    assertEquals(expectedType, typeRef, message);
  }

  /**
   * @see SdkJavaAssertions#assertFieldExist(IType, String, String)
   */
  public static IField assertFieldExist(IType type, String fieldName) {
    return assertFieldExist(type, fieldName, null);
  }

  /**
   * fails if the type does not have a field named {@code fieldName}.
   *
   * @return the field if it exists.
   */
  public static IField assertFieldExist(IType type, String fieldName, String message) {
    return type.fields().withName(fieldName).first()
        .orElseThrow(() -> new AssertionError(message == null
            ? "Field '" + fieldName + "' in type '" + type.name() + "' does not exist!"
            : message));
  }

  public static void assertFieldType(IField field, String expectedType) {
    assertFieldType(field, expectedType, "Field '" + field.elementName() + "' does not have the expected type!");
  }

  public static void assertFieldType(IField field, String expectedType, String message) {
    var typeRef = field.dataType().reference();
    assertEquals(expectedType, typeRef, message);
  }

  public static void assertHasSuperClass(IType type, ITypeNameSupplier expectedSuperClass) {
    assertHasSuperClass(type, expectedSuperClass.fqn());
  }

  public static void assertHasSuperClass(IType type, ITypeNameSupplier expectedSuperClass, String message) {
    assertHasSuperClass(type, expectedSuperClass.fqn(), message);
  }

  public static void assertHasSuperClass(IType type, String expectedSuperClass) {
    assertHasSuperClass(type, expectedSuperClass, "Type '" + type.name() + "' does not have expected supertype!");
  }

  public static void assertHasSuperClass(IType type, String expectedSuperClass, String message) {
    var refSuperTypeSig = type.requireSuperClass().reference();
    assertEquals(expectedSuperClass, refSuperTypeSig, message);
  }

  public static void assertHasSuperInterfaces(IType type, String[] interfaceTypes) {
    assertHasSuperInterfaces(type, interfaceTypes, "Type '" + type.name() + "' does not have the same interfaces!");
  }

  public static void assertHasSuperInterfaces(ISuperHierarchyElement<IType> type, String[] expectedInterfaces, String message) {
    var interfaces = type.superInterfaces()
        .map(IType::reference)
        .toList();
    assertEquals(Arrays.asList(expectedInterfaces), interfaces, message);
  }

  /**
   * Asserts that the given annotation exists on the given object.
   */
  public static IAnnotation assertAnnotation(IAnnotatable annotatable, ITypeNameSupplier annotation) {
    return assertAnnotation(annotatable, annotation.fqn());
  }

  /**
   * Asserts that the given annotation exists on the given object.
   */
  public static IAnnotation assertAnnotation(IAnnotatable annotatable, CharSequence fqAnnotationTypeName) {
    return annotatable.annotations().withName(fqAnnotationTypeName).first()
        .orElseThrow(() -> new AssertionError("Element '" + annotatable.elementName() + "' does not have the expected annotation '" + fqAnnotationTypeName + "'."));
  }

  /**
   * Asserts that the flags of the given {@link IMember} are exactly the ones specified. Neither missing nor additional
   * flags are accepted.
   *
   * @param member
   *     The {@link IMember} whose flags should be checked.
   * @param flags
   *     The expected {@link Flags}.
   */
  public static void assertHasFlags(IMember member, int flags) {
    assertHasFlags(member, flags, null);
  }

  /**
   * Asserts that the flags of the given {@link IMember} are exactly the ones specified. Neither missing nor additional
   * flags are accepted.
   *
   * @param member
   *     The {@link IMember} whose flags should be checked.
   * @param flags
   *     The expected {@link Flags}.
   * @param message
   *     The message to use if the flags are different or {@code null} to use a default message.
   */
  public static void assertHasFlags(IMember member, int flags, String message) {
    var memberFlags = member.flags();
    if (flags == memberFlags) {
      return;
    }
    fail(message == null ? "Member '" + member.elementName() + "' has flags " + flagsToString(memberFlags) + " expected " + flagsToString(flags) + '!' : message);
  }

  private static String flagsToString(int flags) {
    return '[' + Flags.toString(flags) + "] (0x" + Integer.toHexString(flags) + ')';
  }

  public static <A extends IApiSpecification> void assertApiValid(Class<A> api, IJavaEnvironment environment) {
    assertApiValid(api, environment, null);
  }

  public static <A extends IApiSpecification> void assertApiValid(Class<A> apiSpec, IJavaEnvironment environment, ApiValidationFilter<A> validateOthers) {
    var api = environment.requireApi(apiSpec);
    var errors = Api.dump(api).entrySet().stream()
        .map(e -> collectApiClassErrors(e.getKey(), e.getValue(), environment, api, validateOthers))
        .flatMap(Collection::stream)
        .collect(joining(lineSeparator()));
    if (errors.isEmpty()) {
      return;
    }
    fail("API validation failed with the following errors:" + lineSeparator() + errors + lineSeparator());
  }

  static <A extends IApiSpecification> Collection<String> collectApiClassErrors(String fqn, Map<ChildElementType, Map<String, String>> children, IJavaEnvironment env, A api, ApiValidationFilter<A> validateOthers) {
    var typeOpt = env.findType(fqn);
    if (typeOpt.isEmpty()) {
      return List.of(" - Type '" + fqn + "' could not be found.");
    }

    var type = typeOpt.orElseThrow();
    var errors = new ArrayList<String>();
    errors.addAll(testMethods(children.get(ChildElementType.METHOD_NAME).values(), type));
    errors.addAll(testMethods(children.get(ChildElementType.ANNOTATION_ELEMENT_NAME).values(), type));
    var notMatchingConvention = children.get(ChildElementType.OTHER);
    if (notMatchingConvention == null || notMatchingConvention.isEmpty()) {
      return errors;
    }

    if (validateOthers != null) {
      // if a validation strategy is present: reduce to the invalid candidates
      notMatchingConvention = validateOthers.invalid(notMatchingConvention, type, api);
      if (notMatchingConvention == null || notMatchingConvention.isEmpty()) {
        return errors;
      }
    }

    errors.add(" - The following methods in type '" + fqn + "' do not follow the naming convention: " + notMatchingConvention.values());
    return errors;
  }

  static Collection<String> testMethods(Collection<String> methodNames, IType owner) {
    if (methodNames == null || methodNames.isEmpty()) {
      return List.of();
    }
    return methodNames.stream()
        .filter(name -> !owner.methods().withName(name).existsAny())
        .map(name -> " - Method '" + name + "' cannot be found in type '" + owner.name() + "'.")
        .toList();
  }

  @FunctionalInterface
  public interface ApiValidationFilter<A extends IApiSpecification> {
    Map<String, String> invalid(Map<String, String> candidates, IType type, A api);
  }
}
