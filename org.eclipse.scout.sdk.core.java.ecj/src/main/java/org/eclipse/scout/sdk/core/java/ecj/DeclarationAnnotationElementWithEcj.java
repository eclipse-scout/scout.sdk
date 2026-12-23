/*
 * Copyright (c) 2010, 2023 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.java.ecj;

import static org.eclipse.scout.sdk.core.java.ecj.SpiWithEcjUtils.classScopeOf;
import static org.eclipse.scout.sdk.core.java.ecj.SpiWithEcjUtils.compileExpression;
import static org.eclipse.scout.sdk.core.java.ecj.SpiWithEcjUtils.findNewAnnotationElementIn;
import static org.eclipse.scout.sdk.core.java.ecj.SpiWithEcjUtils.resolveAnnotations;
import static org.eclipse.scout.sdk.core.java.ecj.SpiWithEcjUtils.resolveCompiledValue;
import static org.eclipse.scout.sdk.core.java.ecj.SpiWithEcjUtils.sourceOfAnnotationElement;
import static org.eclipse.scout.sdk.core.java.ecj.SpiWithEcjUtils.sourceOfAnnotationExpression;

import org.eclipse.jdt.internal.compiler.ast.MemberValuePair;
import org.eclipse.scout.sdk.core.java.ecj.metavalue.MetaValueFactory;
import org.eclipse.scout.sdk.core.java.model.api.IAnnotationElement;
import org.eclipse.scout.sdk.core.java.model.api.IMetaValue;
import org.eclipse.scout.sdk.core.java.model.api.internal.AnnotationElementImplementor;
import org.eclipse.scout.sdk.core.java.model.spi.AbstractJavaEnvironment;
import org.eclipse.scout.sdk.core.java.model.spi.AnnotationElementSpi;
import org.eclipse.scout.sdk.core.java.model.spi.AnnotationSpi;
import org.eclipse.scout.sdk.core.util.FinalValue;
import org.eclipse.scout.sdk.core.util.SourceRange;

public class DeclarationAnnotationElementWithEcj extends AbstractJavaElementWithEcj<IAnnotationElement> implements AnnotationElementSpi {
  private final AnnotationSpi m_declaringAnnotation;
  private final MemberValuePair m_astNode;
  private final String m_name;
  private final FinalValue<IMetaValue> m_value;
  private final FinalValue<SourceRange> m_source;
  private final FinalValue<SourceRange> m_expressionSource;

  protected DeclarationAnnotationElementWithEcj(AbstractJavaEnvironment env, AnnotationSpi declaringAnnotation, MemberValuePair astNode) {
    super(env);
    m_declaringAnnotation = declaringAnnotation;
    m_astNode = astNode;
    m_name = new String(astNode.name);
    m_value = new FinalValue<>();
    m_source = new FinalValue<>();
    m_expressionSource = new FinalValue<>();
  }

  @Override
  public AnnotationElementSpi internalFindNewElement() {
    return findNewAnnotationElementIn(getDeclaringAnnotation(), getElementName());
  }

  @Override
  protected IAnnotationElement internalCreateApi() {
    return new AnnotationElementImplementor(this);
  }

  @Override
  public String getElementName() {
    return m_name;
  }

  @Override
  public IMetaValue getMetaValue() {
    return m_value.computeIfAbsentAndGet(() -> {
      var compiledValue = resolveExpressionOf(this);
      var value = resolveCompiledValue(javaEnvWithEcj(), m_declaringAnnotation.getOwner(), compiledValue, () -> withNewElement(DeclarationAnnotationElementWithEcj::resolveExpressionOf));
      if (value != null) {
        return value;
      }
      // value cannot be determined. use unknown because annotation values cannot be null.
      return MetaValueFactory.createUnknown(compiledValue);
    });
  }

  protected static Object resolveExpressionOf(DeclarationAnnotationElementWithEcj element) {
    var owner = element.getDeclaringAnnotation().getOwner();
    resolveAnnotations(owner, element.javaEnvWithEcj());
    var scope = classScopeOf(owner);
    return compileExpression(element.m_astNode.value, scope, element.javaEnvWithEcj());
  }

  @Override
  public AnnotationSpi getDeclaringAnnotation() {
    return m_declaringAnnotation;
  }

  @Override
  public boolean isDefaultValue() {
    return false;
  }

  @Override
  public SourceRange getSource() {
    return m_source.computeIfAbsentAndGet(() -> sourceOfAnnotationElement(this, m_astNode, javaEnvWithEcj()));
  }

  @Override
  public SourceRange getSourceOfExpression() {
    return m_expressionSource.computeIfAbsentAndGet(() -> sourceOfAnnotationExpression(this, m_astNode, javaEnvWithEcj()));
  }
}
