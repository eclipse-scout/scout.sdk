/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.java.testing.context;

import static org.eclipse.scout.sdk.core.testing.ExtensionContextUtils.ensureStoreClosesAutoCloseables;
import static org.eclipse.scout.sdk.core.testing.ExtensionContextUtils.findAnnotationContext;

import java.lang.annotation.Annotation;
import java.util.Optional;

import org.eclipse.scout.sdk.core.util.Ensure;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ExtensionContext.Namespace;
import org.junit.jupiter.api.extension.ExtensionContext.Store;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolver;

/**
 * <h3>{@link AbstractContextExtension}</h3>
 * <p>
 * {@link ParameterResolver} extension helper that provides a context value. The value is configured using an
 * {@link Annotation}.
 * <p>
 * The value is stored in the {@link ExtensionContext} of the annotated element and closed using
 * {@link #close(Object)} as soon as this {@link ExtensionContext} is closed. This requires JUnit to close the
 * {@link AutoCloseable} values of a {@link Store} (see
 * {@link org.eclipse.scout.sdk.core.testing.ExtensionContextUtils#STORE_CLOSE_AUTOCLOSEABLE_ENABLED}).
 *
 * @since 7.1.0
 */
public abstract class AbstractContextExtension<T, C extends Annotation> implements ParameterResolver {

  private final String m_contextKey;
  private final Class<T> m_contextType;
  private final Class<C> m_annotationType;

  protected AbstractContextExtension(String contextKey, Class<T> contextType, Class<C> annotationType) {
    m_contextKey = Ensure.notBlank(contextKey);
    m_contextType = Ensure.notNull(contextType);
    m_annotationType = Ensure.notNull(annotationType);
  }

  @Override
  public boolean supportsParameter(ParameterContext parameterContext, ExtensionContext extensionContext) {
    return contextType().equals(parameterContext.getParameter().getType())
        && findAnnotationContext(extensionContext, annotationType()).isPresent();
  }

  @Override
  public Object resolveParameter(ParameterContext parameterContext, ExtensionContext extensionContext) {
    return getOrCreateContextFor(extensionContext).orElseThrow();
  }

  /**
   * Gets the context value for the nearest element annotated with the {@link #annotationType()} (starting at the given
   * {@link ExtensionContext}). The value is created if it does not exist yet.
   *
   * @param extensionContext
   *     The {@link ExtensionContext} to start the search.
   * @return The context value or an empty {@link Optional} if no element is annotated with the
   * {@link #annotationType()}.
   */
  public Optional<T> getOrCreateContextFor(ExtensionContext extensionContext) {
    return findAnnotationContext(extensionContext, annotationType())
        .map(ac -> getOrCreateContext(ac.getKey(), ac.getValue()));
  }

  /**
   * Called if a new context must be created.
   *
   * @param annotation
   *          The {@link Annotation} that configures the context instance.
   * @return The created instance. Must not be {@code null}.
   */
  protected abstract T annotationToContext(C annotation);

  /**
   * Called if a context is no longer needed. Clients may do any cleanup that is required.
   *
   * @param element
   *          The context. Is never {@code null}.
   * @throws Exception
   *           if the cleanup fails. The exception is reported as test failure.
   */
  protected abstract void close(T element) throws Exception;

  protected Store getStore(ExtensionContext context) {
    return context.getStore(Namespace.create(getClass(), context));
  }

  protected T getOrCreateContext(C annotation, ExtensionContext extensionContext) {
    ensureStoreClosesAutoCloseables(extensionContext);
    ContextHolder<?> holder = getStore(extensionContext)
        .computeIfAbsent(contextKey(), k -> new ContextHolder<>(annotationToContext(annotation), this), ContextHolder.class);
    return contextType().cast(holder.value());
  }

  protected String contextKey() {
    return m_contextKey;
  }

  protected Class<T> contextType() {
    return m_contextType;
  }

  protected Class<C> annotationType() {
    return m_annotationType;
  }

  /**
   * {@link Store} value that closes the context as soon as the owning {@link ExtensionContext} is closed.
   */
  private record ContextHolder<T>(T value, AbstractContextExtension<T, ?> owner) implements AutoCloseable {

    private ContextHolder {
      Ensure.notNull(value);
    }

    @Override
    public void close() throws Exception {
      owner.close(value);
    }
  }
}
