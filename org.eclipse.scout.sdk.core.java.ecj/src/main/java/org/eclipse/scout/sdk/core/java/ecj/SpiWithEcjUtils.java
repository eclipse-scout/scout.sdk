/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.java.ecj;

import static java.util.Collections.emptyList;
import static java.util.stream.Collectors.toList;
import static org.eclipse.scout.sdk.core.log.SdkLog.onTrace;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import org.eclipse.jdt.core.compiler.CharOperation;
import org.eclipse.jdt.internal.compiler.ASTVisitor;
import org.eclipse.jdt.internal.compiler.ast.ASTNode;
import org.eclipse.jdt.internal.compiler.ast.AbstractMethodDeclaration;
import org.eclipse.jdt.internal.compiler.ast.AbstractVariableDeclaration;
import org.eclipse.jdt.internal.compiler.ast.AllocationExpression;
import org.eclipse.jdt.internal.compiler.ast.Annotation;
import org.eclipse.jdt.internal.compiler.ast.ArrayInitializer;
import org.eclipse.jdt.internal.compiler.ast.CharLiteral;
import org.eclipse.jdt.internal.compiler.ast.ClassLiteralAccess;
import org.eclipse.jdt.internal.compiler.ast.DoubleLiteral;
import org.eclipse.jdt.internal.compiler.ast.Expression;
import org.eclipse.jdt.internal.compiler.ast.FalseLiteral;
import org.eclipse.jdt.internal.compiler.ast.FieldDeclaration;
import org.eclipse.jdt.internal.compiler.ast.FloatLiteral;
import org.eclipse.jdt.internal.compiler.ast.FunctionalExpression;
import org.eclipse.jdt.internal.compiler.ast.Initializer;
import org.eclipse.jdt.internal.compiler.ast.IntLiteral;
import org.eclipse.jdt.internal.compiler.ast.Literal;
import org.eclipse.jdt.internal.compiler.ast.Location;
import org.eclipse.jdt.internal.compiler.ast.LongLiteral;
import org.eclipse.jdt.internal.compiler.ast.MarkerAnnotation;
import org.eclipse.jdt.internal.compiler.ast.MemberValuePair;
import org.eclipse.jdt.internal.compiler.ast.MessageSend;
import org.eclipse.jdt.internal.compiler.ast.NameReference;
import org.eclipse.jdt.internal.compiler.ast.NormalAnnotation;
import org.eclipse.jdt.internal.compiler.ast.NullLiteral;
import org.eclipse.jdt.internal.compiler.ast.QualifiedNameReference;
import org.eclipse.jdt.internal.compiler.ast.Reference;
import org.eclipse.jdt.internal.compiler.ast.SingleMemberAnnotation;
import org.eclipse.jdt.internal.compiler.ast.StringLiteral;
import org.eclipse.jdt.internal.compiler.ast.TrueLiteral;
import org.eclipse.jdt.internal.compiler.ast.TypeDeclaration;
import org.eclipse.jdt.internal.compiler.ast.TypeParameter;
import org.eclipse.jdt.internal.compiler.ast.UnaryExpression;
import org.eclipse.jdt.internal.compiler.classfmt.ClassFileConstants;
import org.eclipse.jdt.internal.compiler.impl.Constant;
import org.eclipse.jdt.internal.compiler.impl.StringConstant;
import org.eclipse.jdt.internal.compiler.lookup.AnnotationBinding;
import org.eclipse.jdt.internal.compiler.lookup.ArrayBinding;
import org.eclipse.jdt.internal.compiler.lookup.BaseTypeBinding;
import org.eclipse.jdt.internal.compiler.lookup.BinaryTypeBinding;
import org.eclipse.jdt.internal.compiler.lookup.Binding;
import org.eclipse.jdt.internal.compiler.lookup.BlockScope;
import org.eclipse.jdt.internal.compiler.lookup.ClassScope;
import org.eclipse.jdt.internal.compiler.lookup.ElementValuePair;
import org.eclipse.jdt.internal.compiler.lookup.ExtraCompilerModifiers;
import org.eclipse.jdt.internal.compiler.lookup.FieldBinding;
import org.eclipse.jdt.internal.compiler.lookup.MethodBinding;
import org.eclipse.jdt.internal.compiler.lookup.MethodScope;
import org.eclipse.jdt.internal.compiler.lookup.MissingTypeBinding;
import org.eclipse.jdt.internal.compiler.lookup.ReferenceBinding;
import org.eclipse.jdt.internal.compiler.lookup.Scope;
import org.eclipse.jdt.internal.compiler.lookup.TypeBinding;
import org.eclipse.jdt.internal.compiler.lookup.TypeIds;
import org.eclipse.jdt.internal.compiler.lookup.TypeVariableBinding;
import org.eclipse.jdt.internal.compiler.lookup.UnresolvedReferenceBinding;
import org.eclipse.jdt.internal.compiler.lookup.VoidTypeBinding;
import org.eclipse.jdt.internal.compiler.lookup.WildcardBinding;
import org.eclipse.jdt.internal.compiler.problem.DefaultProblem;
import org.eclipse.scout.sdk.core.java.JavaTypes;
import org.eclipse.scout.sdk.core.java.ecj.metavalue.MetaValueFactory;
import org.eclipse.scout.sdk.core.java.model.api.Flags;
import org.eclipse.scout.sdk.core.java.model.api.IArrayMetaValue;
import org.eclipse.scout.sdk.core.java.model.api.IMetaValue;
import org.eclipse.scout.sdk.core.java.model.api.MetaValueType;
import org.eclipse.scout.sdk.core.java.model.api.MissingTypeException;
import org.eclipse.scout.sdk.core.java.model.spi.AbstractJavaEnvironment;
import org.eclipse.scout.sdk.core.java.model.spi.AbstractSpiElement;
import org.eclipse.scout.sdk.core.java.model.spi.AnnotatableSpi;
import org.eclipse.scout.sdk.core.java.model.spi.AnnotationElementSpi;
import org.eclipse.scout.sdk.core.java.model.spi.AnnotationSpi;
import org.eclipse.scout.sdk.core.java.model.spi.CompilationUnitSpi;
import org.eclipse.scout.sdk.core.java.model.spi.FieldSpi;
import org.eclipse.scout.sdk.core.java.model.spi.JavaElementSpi;
import org.eclipse.scout.sdk.core.java.model.spi.MemberSpi;
import org.eclipse.scout.sdk.core.java.model.spi.MethodParameterSpi;
import org.eclipse.scout.sdk.core.java.model.spi.MethodSpi;
import org.eclipse.scout.sdk.core.java.model.spi.TypeParameterSpi;
import org.eclipse.scout.sdk.core.java.model.spi.TypeSpi;
import org.eclipse.scout.sdk.core.log.SdkLog;
import org.eclipse.scout.sdk.core.util.SdkException;
import org.eclipse.scout.sdk.core.util.SourceRange;
import org.eclipse.scout.sdk.core.util.Strings;

public final class SpiWithEcjUtils {

  private static final String DEPRECATED_ANNOTATION_FQN = Deprecated.class.getName();

  private SpiWithEcjUtils() {
  }

  static List<TypeParameterSpi> createTypeParameters(AbstractMemberWithEcj<?> owner, TypeVariableBinding[] typeParams) {
    if (typeParams == null || typeParams.length < 1) {
      return emptyList();
    }

    List<TypeParameterSpi> result = new ArrayList<>(typeParams.length);
    var index = 0;
    var env = (JavaEnvironmentWithEcj) owner.getJavaEnvironment();
    for (var param : typeParams) {
      result.add(env.createBindingTypeParameter(owner, param, index));
      index++;
    }
    return result;
  }

  static List<TypeSpi> bindingsToTypes(JavaEnvironmentWithEcj env, TypeBinding[] bindings, Supplier<List<TypeSpi>> newElementsLookupStrategy) {
    return bindingsToTypes(env, bindings, null, newElementsLookupStrategy);
  }

  /**
   * @param newElementsLookupStrategy
   *     Provides the types that correspond to the given bindings after a reload.
   */
  static List<TypeSpi> bindingsToTypes(JavaEnvironmentWithEcj env, TypeBinding[] bindings, TypeSpi declaringType, Supplier<List<TypeSpi>> newElementsLookupStrategy) {
    if (bindings == null || bindings.length < 1) {
      return emptyList();
    }

    return Arrays.stream(bindings)
        .map(binding -> {
          var key = TypeKey.of(binding);
          return bindingToType(env, binding, declaringType, () -> findTypeWithKey(newElementsLookupStrategy.get(), key));
        })
        .filter(Objects::nonNull)
        .toList();
  }

  private static TypeSpi findTypeWithKey(Collection<TypeSpi> types, TypeKey key) {
    if (types == null) {
      return null;
    }
    return types.stream()
        .filter(type -> key.equals(TypeKey.of(type)))
        .findFirst()
        .orElse(null);
  }

  /**
   * Finds the same type in the current compiler. If it no longer exists, the type returned by the lookup strategy is
   * used, even if it is another type.
   *
   * @param newElementLookupStrategy
   *     Provides the type that is used by the new owner.
   * @return The new type or {@code null} if there is none, if it cannot be resolved or if only one of the types is an
   * array.
   */
  static TypeSpi findNewType(AbstractTypeWithEcj old, WildcardKind wildcardKind, Supplier<TypeSpi> newElementLookupStrategy) {
    var newType = lookupNewType(newElementLookupStrategy);
    var candidate = old.getClass().isInstance(newType) ? (AbstractTypeWithEcj) newType : null;
    var oldBinding = old.getInternalBinding();
    if (candidate != null && Strings.equals(candidate.getInternalBinding().signableName(), oldBinding.signableName())) {
      return candidate;
    }
    var env = old.javaEnvWithEcj();
    var typeWithSameName = bindingToType(env, env.findNewBinding(oldBinding), null, wildcardKind, () -> null);
    return typeWithSameName == null ? candidate : typeWithSameName;
  }

  private static TypeSpi lookupNewType(Supplier<TypeSpi> newElementLookupStrategy) {
    try {
      return newElementLookupStrategy.get();
    }
    catch (MissingTypeException e) {
      SdkLog.debug("New type cannot be resolved.", onTrace(e));
      return null;
    }
  }

  /**
   * @param newElementLookupStrategy
   *     Provides the type at the same place after a reload. It must obtain the type from the new owner so that the new
   *     type does not refer to elements of the previous compiler.
   */
  static TypeSpi bindingToType(JavaEnvironmentWithEcj env, TypeBinding b, Supplier<TypeSpi> newElementLookupStrategy) {
    return bindingToType(env, b, null, newElementLookupStrategy);
  }

  static TypeSpi bindingToType(JavaEnvironmentWithEcj env, TypeBinding b, TypeSpi declaringType, Supplier<TypeSpi> newElementLookupStrategy) {
    return bindingToType(env, b, declaringType, WildcardKind.NONE, newElementLookupStrategy);
  }

  static List<TypeParameterSpi> toTypeParameterSpi(TypeParameter[] typeParams, AbstractMemberWithEcj<?> method, JavaEnvironmentWithEcj env) {
    if (typeParams == null || typeParams.length < 1) {
      return emptyList();
    }
    return IntStream.range(0, typeParams.length)
        .mapToObj(i -> env.createDeclarationTypeParameter(method, typeParams[i], i))
        .collect(toList());
  }

  static SourceRange createSourceRange(Location node, CompilationUnitSpi cu, JavaEnvironmentWithEcj env) {
    if (node == null) {
      return null;
    }
    if (cu == null) {
      return null;
    }
    return env.getSource(cu, node.sourceStart(), node.sourceEnd());
  }

  /**
   * Finds the annotation of the same type on the new owner. If the annotation is repeated, the one at the same position
   * is returned.
   */
  static AnnotationSpi findNewAnnotation(AnnotationSpi old) {
    var owner = old.getOwner();
    var newOwner = (AnnotatableSpi) ((AbstractSpiElement<?>) owner).internalFindNewElement();
    if (newOwner == null) {
      return null;
    }
    var typeName = annotationTypeNameOf(old);
    var position = annotationsWithType(owner, typeName).indexOf(old);
    return annotationsWithType(newOwner, typeName).stream()
        .skip(Math.max(position, 0))
        .findFirst()
        .orElse(null);
  }

  private static List<AnnotationSpi> annotationsWithType(AnnotatableSpi owner, String typeName) {
    return owner.getAnnotations().stream()
        .filter(annotation -> typeName.equals(annotationTypeNameOf(annotation)))
        .collect(toList());
  }

  /**
   * @return The fully qualified name of the annotation type. Also, available if the type cannot be resolved.
   */
  static String annotationTypeNameOf(AnnotationSpi annotation) {
    var type = switch (annotation) {
      case BindingAnnotationWithEcj binding -> BindingAnnotationWithEcj.getBindingAnnotationType(binding);
      case DeclarationAnnotationWithEcj declaration -> DeclarationAnnotationWithEcj.getAnnotationTypeBinding(declaration);
      default -> throw new SdkException("Unknown annotation type: {}", annotation.getClass().getName());
    };
    return type == null ? "" : qualifiedNameOf(type.qualifiedPackageName(), type.qualifiedSourceName());
  }

  /**
   * @return The source of the {@code static} initializer or {@code null} if there is none.
   */
  static SourceRange sourceOfStaticInitializer(TypeDeclaration declaration, CompilationUnitSpi cu, JavaEnvironmentWithEcj env) {
    if (declaration.fields == null) {
      return null;
    }
    return Arrays.stream(declaration.fields)
        .filter(field -> field instanceof Initializer && field.isStatic())
        .findFirst()
        .map(field -> env.getSource(cu, field.declarationSourceStart, field.declarationSourceEnd))
        .orElse(null);
  }

  static SourceRange sourceOfAnnotationElement(JavaElementSpi element, MemberValuePair declaration, JavaEnvironmentWithEcj env) {
    if (declaration == null) {
      return null;
    }
    return sourceOfAnnotationElement(element, declaration.sourceStart, declaration.value == null ? declaration.sourceEnd : endOf(declaration.value), env);
  }

  static SourceRange sourceOfAnnotationExpression(JavaElementSpi element, MemberValuePair declaration, JavaEnvironmentWithEcj env) {
    if (declaration == null || declaration.value == null) {
      return null;
    }
    return sourceOfAnnotationElement(element, declaration.value.sourceStart, endOf(declaration.value), env);
  }

  private static SourceRange sourceOfAnnotationElement(JavaElementSpi element, int start, int end, JavaEnvironmentWithEcj env) {
    return env.getSource(declaringTypeOf(element).getCompilationUnit(), start, end);
  }

  private static int endOf(Expression expression) {
    return expression instanceof Annotation annotation ? annotation.declarationSourceEnd : expression.sourceEnd;
  }

  private static boolean isNeverConstant(Expression initialization) {
    return initialization instanceof MessageSend || initialization instanceof AllocationExpression || initialization instanceof FunctionalExpression;
  }

  /**
   * Computes the value of a field.
   *
   * @return The compiled value as returned by {@link #compileExpression(Expression, ClassScope, JavaEnvironmentWithEcj)}.
   */
  static Object compileInitializer(FieldDeclaration field, ClassScope scope, JavaEnvironmentWithEcj env) {
    if (isNeverConstant(field.initialization)) {
      return null;
    }
    synchronized (env.lock()) {
      if (field.initialization != null && field.binding != null) {
        var declaringType = scope.referenceContext;
        field.resolve(field.isStatic() ? declaringType.staticInitializerScope : declaringType.initializerScope);
        var constant = constantOf(field.binding, env);
        if (constant != null) {
          return constant;
        }
      }
      return compileExpression(field.initialization, scope, env);
    }
  }

  /**
   * Resolves the annotations of an element declared in a compilation unit including their values.
   */
  static void resolveAnnotations(AnnotatableSpi owner, JavaEnvironmentWithEcj env) {
    synchronized (env.lock()) {
      if (owner instanceof DeclarationMethodParameterWithEcj parameter) {
        var method = parameter.getDeclaringMethod().getInternalMethodDeclaration().binding;
        if (method != null) {
          method.getParameterAnnotations();
        }
        return;
      }
      var binding = switch (owner) {
        case DeclarationTypeWithEcj type -> type.getInternalTypeDeclaration().binding;
        case DeclarationFieldWithEcj field -> field.getInternalFieldDeclaration().binding;
        case DeclarationMethodWithEcj method -> method.getInternalMethodDeclaration().binding;
        default -> null;
      };
      if (binding != null) {
        binding.getAnnotations();
      }
    }
  }

  /**
   * @return The constant value of the field or {@code null} if it is not a constant.
   */
  static Constant constantOf(FieldBinding field, JavaEnvironmentWithEcj env) {
    var declaration = nvl(field.original(), field).sourceField();
    if (declaration != null && isNeverConstant(declaration.initialization)) {
      return null;
    }
    synchronized (env.lock()) {
      var constant = field.constant();
      return Constant.NotAConstant.equals(constant) ? null : constant;
    }
  }

  static AnnotationElementSpi findNewAnnotationElementIn(AnnotationSpi annotation, String name) {
    var newDeclaringAnnotation = (AnnotationSpi) ((AbstractSpiElement<?>) annotation).internalFindNewElement();
    if (newDeclaringAnnotation == null) {
      return null;
    }
    return newDeclaringAnnotation.getValues().get(name);
  }

  static MethodSpi findNewMethod(MethodSpi old) {
    var newType = (TypeSpi) ((AbstractSpiElement<?>) old.getDeclaringType()).internalFindNewElement();
    if (newType == null) {
      return null;
    }

    return newType.getMethods().stream()
        .filter(method -> isSameMethod(old, method))
        .findFirst()
        .orElse(null);
  }

  private static boolean isSameMethod(MethodSpi a, MethodSpi b) {
    if (!a.getElementName().equals(b.getElementName()) || a.getParameters().size() != b.getParameters().size()) {
      return false;
    }
    try {
      return a.getMethodId().equals(b.getMethodId());
    }
    catch (MissingTypeException e) {
      SdkLog.debug("Parameter types of method '{}' cannot be resolved. Comparing their simple names.", a.getElementName(), onTrace(e));
      return simpleParameterTypeNamesOf(a).equals(simpleParameterTypeNamesOf(b));
    }
  }

  /**
   * @return The simple names of the parameter types. Also, available for types that cannot be resolved.
   */
  private static List<String> simpleParameterTypeNamesOf(MethodSpi method) {
    return method.getParameters().stream()
        .map(parameter -> switch (parameter) {
          case BindingMethodParameterWithEcj binding -> new String(binding.getInternalBinding().erasure().sourceName());
          case DeclarationMethodParameterWithEcj declaration -> {
            var type = declaration.getInternalArgument().type;
            yield new String(type.getLastToken()) + JavaTypes.arrayMarker(type.dimensions());
          }
          default -> throw new SdkException("Unknown parameter type: {}", parameter.getClass().getName());
        })
        .toList();
  }

  static String qualifiedNameOf(char[] pck, char[] sourceName) {
    var pckLen = pck.length;
    var hasPackage = pckLen > 0;
    var fqnLength = pckLen + sourceName.length;
    if (hasPackage) {
      fqnLength++;
    }
    var fqn = new char[fqnLength];
    var nameInsertPos = 0;

    // package name
    if (hasPackage) {
      System.arraycopy(pck, 0, fqn, 0, pckLen);
      fqn[pckLen] = JavaTypes.C_DOT;
      nameInsertPos = pckLen + 1;
    }

    // class names (e.g. MyClass.Inner.Inner2)
    System.arraycopy(sourceName, 0, fqn, nameInsertPos, sourceName.length);

    // replace . to $ for nested classes
    for (var i = nameInsertPos; i < fqn.length; i++) {
      if (fqn[i] == JavaTypes.C_DOT) {
        fqn[i] = JavaTypes.C_DOLLAR;
      }
    }
    return new String(fqn);
  }

  static TypeBinding resolveTypeOfArgument(AbstractVariableDeclaration argument, BlockScope scope, AbstractJavaEnvironment env) {
    var type = argument.type;
    var result = type.resolvedType;
    if (result != null) {
      return result;
    }

    synchronized (env.lock()) {
      type.resolveType(scope);
    }
    return type.resolvedType;
  }

  static TypeSpi bindingToType(JavaEnvironmentWithEcj env, TypeBinding b, TypeSpi declaringType, WildcardKind wildcardKind, Supplier<TypeSpi> newElementLookupStrategy) {
    //noinspection IfCanBeSwitch
    if (b == null) {
      return null;
    }
    b = resolveBinding(env, b);
    if (b instanceof VoidTypeBinding) {
      return env.createVoidType();
    }
    if (b instanceof WildcardBinding wb) {
      var allBounds = wb.allBounds();
      if (allBounds == null) {
        // wildcard only binding: <?>
        return env.createWildcardOnlyType();
      }
      return bindingToType(env, allBounds, declaringType, WildcardKind.of(wb), newElementLookupStrategy);
    }
    if (b instanceof ReferenceBinding rb) {
      // reference to complex type
      return env.createBindingType(rb, declaringType, wildcardKind, newElementLookupStrategy);
    }
    if (b instanceof BaseTypeBinding btb) {
      return env.createBindingBaseType(btb);
    }
    if (b instanceof ArrayBinding ab) {
      return env.createBindingArrayType(ab, wildcardKind, newElementLookupStrategy);
    }
    throw new IllegalStateException("Unsupported binding type: " + b.getClass().getName());
  }

  @SuppressWarnings("squid:AssignmentInSubExpressionCheck")
  static int getTypeFlags(int modifiers, AllocationExpression allocation, boolean hasDeprecatedAnnotation) {
    var currentModifiers = modifiers;
    var isEnumInit = allocation != null && allocation.enumConstant != null;
    if (isEnumInit) {
      currentModifiers |= ClassFileConstants.AccEnum;
    }

    var sealedFlags = (currentModifiers & ClassFileConstants.AccEnum) != 0 ? 0 : currentModifiers & (Flags.AccSealed | Flags.AccNonSealed);
    var deprecated = hasDeprecatedAnnotation || (currentModifiers & ClassFileConstants.AccDeprecated) != 0;
    currentModifiers &= ExtraCompilerModifiers.AccJustFlag;
    currentModifiers |= sealedFlags;

    if (deprecated) {
      currentModifiers |= ClassFileConstants.AccDeprecated;
    }
    return currentModifiers & ~Flags.AccSuper;
  }

  static int getFieldFlags(int modifiers, boolean hasDeprecatedAnnotation) {
    // the bits of the sealed modifiers have a different meaning for fields
    return getTypeFlags(modifiers & ~(Flags.AccSealed | Flags.AccNonSealed), null, hasDeprecatedAnnotation);
  }

  static int getMethodFlags(int modifiers, boolean isVarargs, boolean isDeprecated) {
    var currentModifiers = modifiers & (ExtraCompilerModifiers.AccJustFlag | ClassFileConstants.AccDeprecated | ExtraCompilerModifiers.AccDefaultMethod);
    if (isVarargs) {
      currentModifiers |= ClassFileConstants.AccVarargs;
    }
    if (isDeprecated) {
      currentModifiers |= ClassFileConstants.AccDeprecated;
    }
    return currentModifiers;
  }

  /**
   * @param owner
   *     The owner whose declaring type should be returned.
   * @return the declaring type for this element. For {@link TypeSpi} this is the {@link TypeSpi} itself and NOT the
   * enclosing type {@link TypeSpi#getDeclaringType()}
   */
  static TypeSpi declaringTypeOf(JavaElementSpi owner) {
    if (owner instanceof TypeSpi type) {
      return type;
    }
    if (owner instanceof MemberSpi member) {
      return member.getDeclaringType();
    }
    if (owner instanceof TypeParameterSpi typeParameter) {
      return declaringTypeOf(typeParameter.getDeclaringMember());
    }
    if (owner instanceof MethodParameterSpi methodParameter) {
      return methodParameter.getDeclaringMethod().getDeclaringType();
    }
    if (owner instanceof AnnotationSpi annotation) {
      return declaringTypeOf(annotation.getOwner());
    }
    if (owner instanceof AnnotationElementSpi annotationElement) {
      return declaringTypeOf(annotationElement.getDeclaringAnnotation());
    }
    throw new SdkException("Unknown owner type: {}", owner.getClass().getName());
  }

  static Scope memberScopeOf(JavaElementSpi owner) {
    if (owner instanceof TypeSpi) {
      return classScopeOf(owner);
    }
    if (owner instanceof MethodSpi) {
      return methodScopeOf(owner);
    }
    if (owner instanceof TypeParameterSpi typeParameter) {
      return memberScopeOf(typeParameter.getDeclaringMember());
    }
    if (owner instanceof MethodParameterSpi methodParameter) {
      return methodScopeOf(methodParameter.getDeclaringMethod());
    }
    if (owner instanceof AnnotationSpi annotation) {
      return memberScopeOf(annotation.getOwner());
    }
    throw new SdkException("Unknown owner type: {}", owner.getClass().getName());
  }

  static ClassScope classScopeOf(JavaElementSpi owner) {
    var t = declaringTypeOf(owner);

    if (t instanceof DeclarationTypeWithEcj declarationType) {
      return declarationType.getInternalTypeDeclaration().scope;
    }
    if (t instanceof BindingTypeWithEcj bindingType) {
      return bindingType.getInternalClassScope();
    }
    return null;
  }

  static MethodScope methodScopeOf(JavaElementSpi owner) {
    if (owner instanceof BindingMethodWithEcj bindingMethod) {
      var d = sourceMethodOf(bindingMethod);
      if (d != null) {
        return d.scope;
      }
    }
    else if (owner instanceof DeclarationMethodWithEcj declarationMethod) {
      return declarationMethod.getInternalMethodDeclaration().scope;
    }
    else if (owner instanceof TypeParameterSpi typeParameter) {
      return methodScopeOf(typeParameter.getDeclaringMember());
    }
    else if (owner instanceof MethodParameterSpi methodParameter) {
      return methodScopeOf(methodParameter.getDeclaringMethod());
    }
    else if (owner instanceof AnnotationSpi annotation) {
      return methodScopeOf(annotation.getOwner());
    }
    return null;
  }

  static AbstractMethodDeclaration sourceMethodOf(BindingMethodWithEcj b) {
    return sourceMethodOf(b.getInternalBinding());
  }

  static AbstractMethodDeclaration sourceMethodOf(MethodBinding b) {
    return nvl(b.original(), b).sourceMethod();
  }

  static <T> T firstOf(List<T> list) {
    return list.isEmpty() ? null : list.getFirst();
  }

  static <T> T nvl(T a, T b) {
    if (a == null) {
      return b;
    }
    return a;
  }

  @SuppressWarnings("squid:S1168")
  private static Annotation[] declaredAnnotationsOf(AnnotatableSpi owner) {
    return switch (owner) {
      case BindingTypeWithEcj type -> {
        var scope = type.getInternalClassScope();
        yield scope == null ? null : scope.referenceContext.annotations;
      }
      case BindingMethodWithEcj method -> {
        var declaration = sourceMethodOf(method);
        yield declaration == null ? null : declaration.annotations;
      }
      case BindingFieldWithEcj field -> annotationsOf(field.sourceField());
      case BindingMethodParameterWithEcj parameter -> annotationsOf(parameter.parameterDeclaration());
      case DeclarationTypeWithEcj type -> type.getInternalTypeDeclaration().annotations;
      case DeclarationMethodWithEcj method -> method.getInternalMethodDeclaration().annotations;
      case DeclarationFieldWithEcj field -> field.getInternalFieldDeclaration().annotations;
      case DeclarationMethodParameterWithEcj parameter -> parameter.getInternalArgument().annotations;
      default -> null;
    };
  }

  @SuppressWarnings("squid:S1168")
  private static Annotation[] annotationsOf(AbstractVariableDeclaration declaration) {
    return declaration == null ? null : declaration.annotations;
  }

  static Annotation findAnnotationDeclaration(AnnotationSpi annotationSpi) {
    var declaredAnnotations = declaredAnnotationsOf(annotationSpi.getOwner());
    if (declaredAnnotations != null && annotationSpi instanceof BindingAnnotationWithEcj bindingAnnotation) {
      var binding = bindingAnnotation.getInternalBinding();

      //fast visit
      for (var decl : declaredAnnotations) {
        if (decl.getCompilerAnnotation() == binding) {
          return decl;
        }
      }

      //full visit
      var v = new FindAnnotationVisitor(binding);
      for (var decl : declaredAnnotations) {
        decl.traverse(v, (BlockScope) null);
        if (v.getResult() != null) {
          break;
        }
      }
      return v.getResult();
    }
    return null;
  }

  static MemberValuePair findAnnotationValueDeclaration(BindingAnnotationElementWithEcj a) {
    var declaringAnnotation = a.getDeclaringAnnotation();
    Annotation annotationDeclaration;
    if (declaringAnnotation instanceof DeclarationAnnotationWithEcj declarationAnnotation) {
      annotationDeclaration = declarationAnnotation.annotationDeclaration();
    }
    else {
      annotationDeclaration = ((BindingAnnotationWithEcj) declaringAnnotation).annotationDeclaration();
    }
    if (annotationDeclaration == null) {
      return null;
    }
    return Arrays.stream(annotationDeclaration.memberValuePairs())
        .filter(pair -> pair.compilerElementPair == a.getInternalBinding())
        .findFirst()
        .orElse(null);
  }

  static List<BindingAnnotationWithEcj> createBindingAnnotations(AnnotatableSpi owner, Binding binding) {
    var lock = ((AbstractJavaEnvironment) owner.getJavaEnvironment()).lock();

    AnnotationBinding[] annotations;
    synchronized (lock) {
      annotations = binding.getAnnotations();
    }
    return createBindingAnnotations(owner, annotations);
  }

  static List<BindingAnnotationWithEcj> createBindingAnnotations(AnnotatableSpi owner, AnnotationBinding[] annotationBindings) {
    if (annotationBindings == null || annotationBindings.length < 1) {
      return emptyList();
    }
    var env = (JavaEnvironmentWithEcj) owner.getJavaEnvironment();
    return Arrays.stream(annotationBindings)
        .filter(Objects::nonNull)
        .map(annotation -> env.createBindingAnnotation(owner, annotation))
        .toList();
  }

  static List<DeclarationAnnotationWithEcj> createDeclarationAnnotations(JavaEnvironmentWithEcj env, AnnotatableSpi owner, Annotation[] annotations) {
    if (annotations == null || annotations.length < 1) {
      return emptyList();
    }
    return Arrays.stream(annotations)
        .map(annotation -> env.createDeclarationAnnotation(owner, annotation))
        .toList();
  }

  /**
   * transform this {@link Expression} to a compiled binding value of type {@link Constant}, {@link TypeBinding},
   * {@link FieldBinding}, {@link AnnotationBinding}
   */
  static Object compileExpression(Expression expression, ClassScope scopeForTypeLookup, JavaEnvironmentWithEcj env) {
    synchronized (env.lock()) {
      return compileExpressionLocked(expression, scopeForTypeLookup, env);
    }
  }

  @SuppressWarnings("pmd:NPathComplexity")
  private static Object compileExpressionLocked(Expression expression, ClassScope scopeForTypeLookup, JavaEnvironmentWithEcj env) {
    //noinspection IfCanBeSwitch
    if (expression == null) {
      return null;
    }
    if (expression instanceof NullLiteral) {
      return expression;
    }
    if (expression instanceof Literal literal) {
      if (expression.constant == null) {
        literal.computeConstant();
      }
      return expression.constant;
    }
    if (expression instanceof ArrayInitializer arrayInitializer) {
      var array = arrayInitializer.expressions;
      if (array != null) {
        return Arrays.stream(array)
            .map(item -> compileExpression(item, scopeForTypeLookup, env))
            .toArray();
      }
      return DefaultProblem.EMPTY_VALUES;
    }
    if (expression instanceof UnaryExpression ue) {
      var inner = ue.expression;
      if (inner instanceof Literal innerLiteral) {
        var id = getTypeIdForLiteral(innerLiteral);
        if (id > 0) {
          var candidate = compileExpression(inner, scopeForTypeLookup, env);
          if (candidate instanceof Constant constant) {
            return Constant.computeConstantOperation(constant, id, ((expression.bits & ASTNode.OperatorMASK) >> ASTNode.OperatorSHIFT));
          }
        }
      }
    }
    else if (expression instanceof ClassLiteralAccess classLiteral) {
      var val = classLiteral.targetType;
      if (val == null) {
        var type = classLiteral.type;
        if (type != null) {
          if (type.resolvedType == null && scopeForTypeLookup != null) {
            type.resolveType(scopeForTypeLookup);
          }
          val = type.resolvedType;
        }
      }
      return val;
    }
    if (expression instanceof Annotation annotation) {
      var compilerAnnotation = annotation.getCompilerAnnotation();
      if (compilerAnnotation == null) {
        annotation.resolveType(scopeForTypeLookup.referenceContext.staticInitializerScope);
      }
      return annotation.getCompilerAnnotation();
    }
    if (expression instanceof Reference reference) {
      FieldBinding fieldBinding = null;
      if (expression instanceof NameReference nameReference) {
        var binding = nameReference.binding;
        if (binding != null && binding.kind() == Binding.FIELD) {
          fieldBinding = expression instanceof QualifiedNameReference qualifiedReference ? qualifiedReference.lastFieldBinding() : (FieldBinding) binding;
        }
        else if (expression instanceof QualifiedNameReference qualifiedReference) {
          var tokens = qualifiedReference.tokens;
          var baseType = scopeForTypeLookup.getType(tokens, tokens.length - 1);
          if (baseType instanceof ReferenceBinding ref) {
            var field = ref.getField(tokens[tokens.length - 1], true);
            if (field != null) {
              return valueOf(field, env);
            }
          }
          var str = CharOperation.toString(tokens);
          return StringConstant.fromValue(str);
        }
      }
      else {
        fieldBinding = reference.fieldBinding();
      }
      if (fieldBinding != null) {
        return valueOf(fieldBinding, env);
      }
    }
    return ElementValuePair.getValue(expression);
  }

  /**
   * @return The {@link Constant} of the field, the field itself if it is an enum constant or {@code null} otherwise.
   */
  private static Object valueOf(FieldBinding field, JavaEnvironmentWithEcj env) {
    var constant = constantOf(field, env);
    if (constant != null) {
      return constant;
    }
    return (field.modifiers & ClassFileConstants.AccEnum) != 0 ? field : null;
  }

  /**
   * transform a raw annotation value from {@link ElementValuePair#getValue(Expression)} or compiled expression value
   * from {@link #compileExpression(Expression, ClassScope, JavaEnvironmentWithEcj)} to a {@link IMetaValue} that can be
   * wrapped inside a {@link AnnotationElementSpi}
   *
   * @param newValueLookupStrategy
   *          Provides the value at the same place after a reload.
   */
  @SuppressWarnings("pmd:NPathComplexity")
  static IMetaValue resolveCompiledValue(JavaEnvironmentWithEcj env, AnnotatableSpi owner, Object compiledValue, Supplier<IMetaValue> newValueLookupStrategy) {
    if (compiledValue == null || Constant.NotAConstant.equals(compiledValue)) {
      return null;
    }
    // an array may be replaced by a single value and vice versa
    Supplier<IMetaValue> newSingleValue = () -> elementOf(newValueLookupStrategy.get(), 0);
    //noinspection IfCanBeSwitch
    if (compiledValue instanceof NullLiteral) {
      return MetaValueFactory.createNull();
    }
    if (compiledValue instanceof Constant constant) {
      // primitives and string
      return MetaValueFactory.createFromConstant(constant);
    }
    if (compiledValue instanceof TypeBinding tb) {
      // type
      return MetaValueFactory.createFromType(bindingToType(env, tb, () -> valueAs(newSingleValue.get(), MetaValueType.Type, TypeSpi.class)));
    }
    if (compiledValue instanceof FieldBinding fb) {
      // enum constants
      var type = bindingToType(env, fb.declaringClass, () -> {
        var newConstant = valueAs(newSingleValue.get(), MetaValueType.Enum, FieldSpi.class);
        return newConstant == null ? null : newConstant.getDeclaringType();
      });
      var name = new String(fb.name);
      if (type != null) {
        for (var f : type.getFields()) {
          if (f.getElementName().equals(name)) {
            return MetaValueFactory.createFromEnum(f);
          }
        }
      }
      return MetaValueFactory.createUnknown("ENUM " + fb.declaringClass.debugName() + '#' + name);
    }
    if (compiledValue instanceof AnnotationBinding a) {
      // annotation binding
      return MetaValueFactory.createFromAnnotation(env.createBindingAnnotation(owner, a, () -> valueAs(newSingleValue.get(), MetaValueType.Annotation, AnnotationSpi.class)));
    }
    if (compiledValue.getClass().isArray()) {
      // arrays
      var n = Array.getLength(compiledValue);
      var metaArray = new IMetaValue[n];
      if (n > 0) {
        metaArray = IntStream.range(0, n)
            .mapToObj(i -> resolveCompiledValue(env, owner, Array.get(compiledValue, i), () -> elementOf(newValueLookupStrategy.get(), i)))
            .toArray(IMetaValue[]::new);
      }
      return MetaValueFactory.createArray(metaArray);
    }
    return MetaValueFactory.createUnknown(compiledValue);
  }

  /**
   * Resolves types of binary classes which have not been loaded by the compiler yet. This is the case for class literals
   * within arrays and the component type of array class literals in annotation values.
   */
  static TypeBinding resolveBinding(JavaEnvironmentWithEcj env, TypeBinding binding) {
    if (!(binding.leafComponentType() instanceof UnresolvedReferenceBinding unresolved)) {
      return binding;
    }
    synchronized (env.lock()) {
      var lookupEnvironment = unresolved.getPackage().environment;
      var mayTolerateMissingType = lookupEnvironment.mayTolerateMissingType;
      lookupEnvironment.mayTolerateMissingType = true;
      try {
        var resolved = BinaryTypeBinding.resolveType(binding, lookupEnvironment, false);
        return resolved instanceof MissingTypeBinding ? binding : resolved;
      }
      finally {
        lookupEnvironment.mayTolerateMissingType = mayTolerateMissingType;
      }
    }
  }

  private static <T> T valueAs(IMetaValue value, MetaValueType valueType, Class<T> spiType) {
    return value == null || value.type() != valueType ? null : value.as(spiType);
  }

  /**
   * @return The element at the given index or {@code null} if there is no such element. A value that is not an array is
   *         handled like an array with one element.
   */
  private static IMetaValue elementOf(IMetaValue value, int index) {
    if (value instanceof IArrayMetaValue array) {
      var elements = array.metaValueArray();
      return index < elements.length ? elements[index] : null;
    }
    return index == 0 ? value : null;
  }

  static int getTypeIdForLiteral(Literal l) {
    if (l instanceof StringLiteral) {
      return TypeIds.T_JavaLangString;
    }
    if (l instanceof NullLiteral) {
      return TypeIds.T_null;
    }
    if (l instanceof FalseLiteral || l instanceof TrueLiteral) {
      return TypeIds.T_boolean;
    }
    if (l instanceof IntLiteral) {
      return TypeIds.T_int;
    }
    if (l instanceof FloatLiteral) {
      return TypeIds.T_float;
    }
    if (l instanceof LongLiteral) {
      return TypeIds.T_long;
    }
    if (l instanceof DoubleLiteral) {
      return TypeIds.T_double;
    }
    if (l instanceof CharLiteral) {
      return TypeIds.T_char;
    }
    return -1;
  }

  static boolean hasDeprecatedAnnotation(Collection<? extends AnnotationSpi> annotations) {
    if (annotations == null || annotations.isEmpty()) {
      return false;
    }
    return annotations.stream()
        .filter(Objects::nonNull)
        .anyMatch(annotation -> DEPRECATED_ANNOTATION_FQN.equals(annotationTypeNameOf(annotation)));
  }

  /**
   * Identifies a type within the types of an owner.
   */
  private record TypeKey(String name, WildcardKind wildcardKind) {

    static TypeKey of(TypeBinding binding) {
      if (binding instanceof WildcardBinding wildcard && wildcard.allBounds() != null) {
        return new TypeKey(new String(wildcard.allBounds().signableName()), WildcardKind.of(wildcard));
      }
      return new TypeKey(new String(binding.signableName()), WildcardKind.NONE);
    }

    static TypeKey of(TypeSpi type) {
      if (!(type instanceof AbstractTypeWithEcj typeWithEcj) || typeWithEcj.getInternalBinding() == null) {
        return null;
      }
      var wildcardKind = WildcardKind.NONE;
      if (type.isWildcardType()) {
        wildcardKind = type.isSuperWildcardType() ? WildcardKind.SUPER : WildcardKind.EXTENDS;
      }
      return new TypeKey(new String(typeWithEcj.getInternalBinding().signableName()), wildcardKind);
    }
  }

  private static final class FindAnnotationVisitor extends ASTVisitor {
    private final AnnotationBinding m_binding;
    private Annotation m_result;

    private FindAnnotationVisitor(AnnotationBinding binding) {
      m_binding = binding;
    }

    public Annotation getResult() {
      return m_result;
    }

    @Override
    public boolean visit(MarkerAnnotation annotation, BlockScope scope) {
      return internalVisit(annotation);
    }

    @Override
    public boolean visit(NormalAnnotation annotation, BlockScope scope) {
      return internalVisit(annotation);
    }

    @Override
    public boolean visit(SingleMemberAnnotation annotation, BlockScope scope) {
      return internalVisit(annotation);
    }

    private boolean internalVisit(Annotation annotation) {
      if (annotation.getCompilerAnnotation() == m_binding) {
        m_result = annotation;
      }
      return m_result == null;
    }
  }
}
