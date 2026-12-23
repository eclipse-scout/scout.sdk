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

import static java.util.Collections.emptyMap;
import static org.eclipse.scout.sdk.core.java.ecj.SpiWithEcjUtils.bindingToType;
import static org.eclipse.scout.sdk.core.java.ecj.SpiWithEcjUtils.declaringTypeOf;
import static org.eclipse.scout.sdk.core.java.ecj.SpiWithEcjUtils.findAnnotationDeclaration;
import static org.eclipse.scout.sdk.core.java.ecj.SpiWithEcjUtils.findNewAnnotation;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

import org.eclipse.jdt.core.compiler.CharOperation;
import org.eclipse.jdt.internal.compiler.ast.Annotation;
import org.eclipse.jdt.internal.compiler.ast.MemberValuePair;
import org.eclipse.jdt.internal.compiler.lookup.AnnotationBinding;
import org.eclipse.jdt.internal.compiler.lookup.ElementValuePair;
import org.eclipse.jdt.internal.compiler.lookup.ReferenceBinding;
import org.eclipse.jdt.internal.compiler.lookup.TypeBinding;
import org.eclipse.scout.sdk.core.java.model.api.IAnnotation;
import org.eclipse.scout.sdk.core.java.model.api.internal.AnnotationImplementor;
import org.eclipse.scout.sdk.core.java.model.spi.AbstractJavaEnvironment;
import org.eclipse.scout.sdk.core.java.model.spi.AbstractSpiElement;
import org.eclipse.scout.sdk.core.java.model.spi.AnnotatableSpi;
import org.eclipse.scout.sdk.core.java.model.spi.AnnotationElementSpi;
import org.eclipse.scout.sdk.core.java.model.spi.AnnotationSpi;
import org.eclipse.scout.sdk.core.java.model.spi.TypeSpi;
import org.eclipse.scout.sdk.core.util.Ensure;
import org.eclipse.scout.sdk.core.util.FinalValue;
import org.eclipse.scout.sdk.core.util.SourceRange;

public class BindingAnnotationWithEcj extends AbstractJavaElementWithEcj<IAnnotation> implements AnnotationSpi {
  private final AnnotatableSpi m_owner;
  private final AnnotationBinding m_binding;
  private final Supplier<?> m_newElementLookupStrategy; // null if the annotation is directly on the owner
  private final FinalValue<Map<String, AnnotationElementSpi>> m_values; //sorted
  private final FinalValue<TypeSpi> m_type;
  private final FinalValue<SourceRange> m_source;
  private final FinalValue<Annotation> m_annotationDeclaration;

  protected BindingAnnotationWithEcj(AbstractJavaEnvironment env, AnnotatableSpi owner, AnnotationBinding binding, Supplier<?> newElementLookupStrategy) {
    super(env);
    m_newElementLookupStrategy = newElementLookupStrategy;
    m_binding = Ensure.notNull(binding);
    m_owner = Ensure.notNull(owner);
    m_values = new FinalValue<>();
    m_type = new FinalValue<>();
    m_source = new FinalValue<>();
    m_annotationDeclaration = new FinalValue<>();
  }

  @Override
  public AnnotationSpi internalFindNewElement() {
    if (m_newElementLookupStrategy == null) {
      return findNewAnnotation(this);
    }

    var newOwner = (AnnotatableSpi) ((AbstractSpiElement<?>) getOwner()).internalFindNewElement();
    if (newOwner == null
        || !(m_newElementLookupStrategy.get() instanceof AnnotationBinding newBinding)
        || !CharOperation.equals(newBinding.getAnnotationType().readableName(), m_binding.getAnnotationType().readableName())) {
      return null;
    }
    return javaEnvWithEcj().createBindingAnnotation(newOwner, newBinding, m_newElementLookupStrategy);
  }

  @Override
  protected IAnnotation internalCreateApi() {
    return new AnnotationImplementor(this);
  }

  public AnnotationBinding getInternalBinding() {
    return m_binding;
  }

  protected static ReferenceBinding getBindingAnnotationType(BindingAnnotationWithEcj a) {
    synchronized (a.javaEnvWithEcj().lock()) {
      return a.m_binding.getAnnotationType();
    }
  }

  @Override
  public TypeSpi getType() {
    return m_type.computeIfAbsentAndGet(() -> bindingToType(javaEnvWithEcj(), getBindingAnnotationType(this), () -> withNewElement(BindingAnnotationWithEcj::getBindingAnnotationType)));
  }

  private static <T> Map<T, Integer> buildPositionsMap(Collection<T> collection) {
    Map<T, Integer> elementPositionMap = HashMap.newHashMap(collection.size());
    var pos = 0;
    for (var name : collection) {
      elementPositionMap.put(name, pos);
      pos++;
    }
    return elementPositionMap;
  }

  private static Map<String, AnnotationElementSpi> buildAnnotationElementMap(Map<String, ElementValuePair> defaultsMap, Object[] declaredPairs, AnnotationSpi owner, JavaEnvironmentWithEcj env) {
    // remember the position of each element by name
    var elementPositionMap = buildPositionsMap(defaultsMap.keySet());

    // fill declared values
    var resultArr = new AnnotationElementSpi[defaultsMap.size()];
    if (declaredPairs != null) {
      for (var declaredPair : declaredPairs) {
        var v = createAnnotationElementSpi(declaredPair, owner, env);
        var idx = elementPositionMap.get(v.getElementName());
        if (idx != null) {
          resultArr[idx] = v;
        }
      }
    }

    var pos = 0;
    Map<String, AnnotationElementSpi> result = LinkedHashMap.newLinkedHashMap(defaultsMap.size());
    for (var e : defaultsMap.entrySet()) {
      var declaredElement = resultArr[pos];
      if (declaredElement == null) {
        // add default value
        var defaultValue = e.getValue();
        var name = e.getKey();
        if (defaultValue == null) {
          // the annotation has no default value for this element and the element is not defined. this is a compile error but still might be possible in the source.
          result.put(name, env.createNullAnnotationValue(owner, name, true));
        }
        else {
          result.put(name, env.createBindingAnnotationValue(owner, defaultValue, true));
        }
      }
      else {
        result.put(declaredElement.getElementName(), declaredElement);
      }
      pos++;
    }
    return result;
  }

  private static AnnotationElementSpi createAnnotationElementSpi(Object nameValuePair, AnnotationSpi owner, JavaEnvironmentWithEcj env) {
    if (nameValuePair instanceof MemberValuePair mvp) {
      return env.createDeclarationAnnotationValue(owner, mvp);
    }
    if (nameValuePair instanceof ElementValuePair evp) {
      return env.createBindingAnnotationValue(owner, evp, false);
    }
    throw Ensure.newFail("Unsupported annotation element type: '{}'.", nameValuePair);
  }

  private static Map<String, ElementValuePair> getAnnotationDefaultValues(TypeBinding annotationType, JavaEnvironmentWithEcj env) {
    if (annotationType instanceof ReferenceBinding at) {
      return env.getBindingAnnotationSyntheticDefaultValues(at);
    }
    return emptyMap();
  }

  /**
   * @param annotationType
   *     The resolved type of the annotation. May be {@code null} if it cannot be resolved.
   * @param explicitValues
   *     The element values declared on the annotation ({@link MemberValuePair} or {@link ElementValuePair}).
   * @param owner
   *     The owner {@link AnnotationSpi} that holds the elements
   * @param env
   *     The {@link JavaEnvironmentWithEcj} to use to create the element instances.
   * @return The {@link Map} with all elements (explicit and inherited (synthetic) ones)
   */
  static Map<String, AnnotationElementSpi> buildAnnotationElementMap(TypeBinding annotationType, Object[] explicitValues, AnnotationSpi owner, JavaEnvironmentWithEcj env) {
    return buildAnnotationElementMap(getAnnotationDefaultValues(annotationType, env), explicitValues, owner, env);
  }

  @Override
  public Map<String, AnnotationElementSpi> getValues() {
    return m_values.computeIfAbsentAndGet(() -> buildAnnotationElementMap(getBindingAnnotationType(this), getElementValuePairs(), this, javaEnvWithEcj()));
  }

  private ElementValuePair[] getElementValuePairs() {
    synchronized (javaEnvWithEcj().lock()) {
      return m_binding.getElementValuePairs();
    }
  }

  @Override
  public AnnotatableSpi getOwner() {
    return m_owner;
  }

  @Override
  public String getElementName() {
    return getType().getElementName();
  }

  Annotation annotationDeclaration() {
    return m_annotationDeclaration.computeIfAbsentAndGet(() -> findAnnotationDeclaration(this));
  }

  @Override
  public SourceRange getSource() {
    return m_source.computeIfAbsentAndGet(() -> {
      var decl = annotationDeclaration();
      if (decl == null) {
        return null;
      }
      var cu = declaringTypeOf(this).getCompilationUnit();
      //noinspection resource
      return javaEnvWithEcj().getSource(cu, decl.sourceStart, decl.declarationSourceEnd);
    });
  }
}
