/*
 * Copyright (c) 2010, 2025 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2e.ui.internal.template.ast;

import static java.util.Comparator.comparing;
import static java.util.stream.Collectors.toSet;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.eclipse.jdt.core.dom.ASTNode;
import org.eclipse.jdt.core.dom.Block;
import org.eclipse.jdt.core.dom.BodyDeclaration;
import org.eclipse.jdt.core.dom.Expression;
import org.eclipse.jdt.core.dom.MethodDeclaration;
import org.eclipse.jdt.core.dom.Modifier.ModifierKeyword;
import org.eclipse.jdt.core.dom.QualifiedType;
import org.eclipse.jdt.core.dom.SimpleName;
import org.eclipse.jdt.core.dom.TypeDeclaration;
import org.eclipse.jdt.core.dom.rewrite.ITrackedNodePosition;
import org.eclipse.scout.sdk.core.java.JavaTypes;
import org.eclipse.scout.sdk.core.java.model.api.PropertyBean;
import org.eclipse.scout.sdk.core.s.ISdkConstants;
import org.eclipse.scout.sdk.core.util.Ensure;
import org.eclipse.scout.sdk.s2e.util.ast.AstUtils;

/**
 * <h3>{@link AstInnerTypeGetterBuilder}</h3>
 *
 * @since 5.2.0
 */
@SuppressWarnings("unchecked")
public class AstInnerTypeGetterBuilder extends AstMethodBuilder<AstInnerTypeGetterBuilder> {

  private static final List<String> PROPERTY_METHOD_PREFIXES = List.of("get", "is", "set", "add", "remove", "clear", "delete");
  private static final Pattern PROPERTY_METHOD_REGEX = Pattern.compile('(' + String.join("|", PROPERTY_METHOD_PREFIXES) + ")(.*)");

  private String m_innerTypeFindMethodName;
  private Expression m_leftHandSideExpression;
  private String m_readOnlyPrefix;
  private String m_readOnlySuffix;
  private SimpleName m_typeLiteralName;

  protected AstInnerTypeGetterBuilder(AstNodeFactory owner) {
    super(owner);
  }

  public AstInnerTypeGetterBuilder withMethodNameToFindInnerType(String innerTypeFindMethodName) {
    m_innerTypeFindMethodName = innerTypeFindMethodName;
    return this;
  }

  public AstInnerTypeGetterBuilder withReadOnlySuffix(String suffix) {
    m_readOnlySuffix = suffix;
    return this;
  }

  public AstInnerTypeGetterBuilder withReadOnlyPrefix(String prefix) {
    m_readOnlyPrefix = prefix;
    return this;
  }

  public AstInnerTypeGetterBuilder withMethodToFindInnerTypeExpression(Expression methodToFindInnerTypeExp) {
    m_leftHandSideExpression = methodToFindInnerTypeExp;
    return this;
  }

  public String getReadOnlyPrefix() {
    return m_readOnlyPrefix;
  }

  public String getReadOnlySuffix() {
    return m_readOnlySuffix;
  }

  public String getMethodNameToFinderInnerType() {
    return m_innerTypeFindMethodName;
  }

  public Expression getMethodToFindInnerTypeExpression() {
    return m_leftHandSideExpression;
  }

  @Override
  public String getMethodName() {
    return getReadOnlyPrefix() + super.getMethodName() + getReadOnlySuffix();
  }

  protected Block getInnerTypeGetterBody() {
    var ast = getFactory().getAst();
    var fieldClass = ast.newTypeLiteral();
    m_typeLiteralName = ast.newSimpleName(super.getMethodName() + getReadOnlySuffix());
    fieldClass.setType(ast.newSimpleType(m_typeLiteralName));

    var get = ast.newMethodInvocation();
    get.setName(ast.newSimpleName(m_innerTypeFindMethodName));
    get.arguments().add(fieldClass);
    if (m_leftHandSideExpression != null) {
      get.setExpression(m_leftHandSideExpression);
    }

    var returnStatement = ast.newReturnStatement();
    returnStatement.setExpression(get);

    var body = ast.newBlock();
    body.statements().add(returnStatement);

    return body;
  }

  @Override
  public AstInnerTypeGetterBuilder insert() {
    // init defaults
    if (getModifiers().isEmpty()) {
      withModifiers(ModifierKeyword.PUBLIC_KEYWORD);
    }
    if (getReadOnlyPrefix() == null) {
      withReadOnlyPrefix(PropertyBean.GETTER_PREFIX);
    }
    if (getReadOnlySuffix() == null) {
      withReadOnlySuffix("");
    }
    if (getBody() == null) {
      withBody(getInnerTypeGetterBody());
    }
    Ensure.notNull(getMethodNameToFinderInnerType());
    super.insert();

    // linked positions
    var links = getFactory().getLinkedPositionHolder();
    if (links != null && isCreateLinks()) {
      ITrackedNodePosition methodPos = new WrappedTrackedNodePosition(getFactory().getRewrite().track(get().getName()), getReadOnlyPrefix().length(), -getReadOnlyPrefix().length() - getReadOnlySuffix().length());
      ASTNode returnTypeNode = getReturnType();
      if (returnTypeNode instanceof QualifiedType t) {
        returnTypeNode = t.getName();
      }
      ITrackedNodePosition returnNamePos = new WrappedTrackedNodePosition(getFactory().getRewrite().track(returnTypeNode), 0, -getReadOnlySuffix().length());
      ITrackedNodePosition typeLiteralPos = new WrappedTrackedNodePosition(getFactory().getRewrite().track(m_typeLiteralName), 0, -getReadOnlySuffix().length());

      links.addLinkedPosition(returnNamePos, false, AstNodeFactory.TYPE_NAME_GROUP);
      links.addLinkedPosition(methodPos, false, AstNodeFactory.TYPE_NAME_GROUP);
      links.addLinkedPosition(typeLiteralPos, false, AstNodeFactory.TYPE_NAME_GROUP);
    }

    return this;
  }

  @Override
  protected void insertMethod() {
    var methodSibling = getSiblingForGetter(get().getName().getIdentifier(), getDeclaringType());
    var rewrite = getFactory().getRewrite().getListRewrite(getDeclaringType(), getDeclaringType().getBodyDeclarationsProperty());
    if (methodSibling == null) {
      List<?> originalList = rewrite.getOriginalList();
      if (originalList.isEmpty()) {
        rewrite.insertFirst(get(), null);
      }
      else {
        rewrite.insertAfter(get(), (ASTNode) originalList.getLast(), null);
      }
    }
    else {
      rewrite.insertBefore(get(), methodSibling, null);
    }
  }

  /**
   * @return The member before which the getter with given name should be inserted or {@code null} if there is no such
   *         member.
   */
  static BodyDeclaration getSiblingForGetter(String getterName, TypeDeclaration declaringType) {
    var innerTypeNames = recursiveInnerTypes(declaringType)
        .map(innerType -> innerType.getName().getIdentifier())
        .collect(toSet());
    var innerTypeGetters = Arrays.stream(declaringType.getMethods())
        .filter(method -> hasPrefix(method, PropertyBean.GETTER_PREFIX) && innerTypeNames.contains(nameOf(method).substring(PropertyBean.GETTER_PREFIX.length())))
        .sorted(comparing(AstInnerTypeGetterBuilder::nameOf).thenComparingInt(method -> method.parameters().size()))
        .toList();
    if (!innerTypeGetters.isEmpty()) {
      return innerTypeGetters.stream()
          .filter(method -> nameOf(method).compareTo(getterName) > 0)
          .findFirst()
          .orElseGet(innerTypeGetters::getLast);
    }

    var otherMethods = Arrays.stream(declaringType.getMethods())
        .filter(method -> isInsertPositionCandidate(method, innerTypeNames))
        .toList();
    return otherMethods.stream()
        .filter(method -> propertyMethodMatcher(method).matches())
        .min(comparing(AstInnerTypeGetterBuilder::propertyNameOf)
            .thenComparingInt(AstInnerTypeGetterBuilder::propertyPrefixOrderOf)
            .thenComparingInt(method -> method.parameters().size()))
        .or(() -> otherMethods.stream().findFirst())
        .map(BodyDeclaration.class::cast)
        .or(() -> Arrays.stream(declaringType.getTypes()).findFirst())
        .orElse(null);
  }

  private static Stream<TypeDeclaration> recursiveInnerTypes(TypeDeclaration type) {
    return Arrays.stream(type.getTypes())
        .flatMap(innerType -> Stream.concat(Stream.of(innerType), recursiveInnerTypes(innerType)));
  }

  /**
   * Constructors, Scout config methods, form start methods, overridden methods and FormData properties are no candidates.
   */
  private static boolean isInsertPositionCandidate(MethodDeclaration method, Collection<String> innerTypeNames) {
    if (method.isConstructor() || hasPrefix(method, "getConfigured") || hasPrefix(method, "exec")) {
      return false;
    }
    if (hasPrefix(method, "start") && innerTypeNames.contains(nameOf(method).substring("start".length()) + ISdkConstants.SUFFIX_FORM_HANDLER)) {
      return false;
    }
    return AstUtils.getAnnotations(method).stream()
        .map(annotation -> JavaTypes.simpleName(annotation.getTypeName().getFullyQualifiedName()))
        .noneMatch(name -> "Override".equals(name) || "FormData".equals(name));
  }

  private static boolean hasPrefix(MethodDeclaration method, String prefix) {
    var name = nameOf(method);
    return name.length() > prefix.length() && name.startsWith(prefix);
  }

  private static String nameOf(MethodDeclaration method) {
    return method.getName().getIdentifier();
  }

  private static Matcher propertyMethodMatcher(MethodDeclaration method) {
    return PROPERTY_METHOD_REGEX.matcher(nameOf(method));
  }

  private static String propertyNameOf(MethodDeclaration method) {
    return propertyMethodMatcher(method).replaceFirst("$2");
  }

  private static int propertyPrefixOrderOf(MethodDeclaration method) {
    return PROPERTY_METHOD_PREFIXES.indexOf(propertyMethodMatcher(method).replaceFirst("$1"));
  }
}
