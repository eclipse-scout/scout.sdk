/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.testing;

import java.lang.annotation.Annotation;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.extension.ExtensionConfigurationException;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ExtensionContext.Namespace;
import org.junit.platform.commons.support.AnnotationSupport;

/**
 * Helpers for JUnit {@link ExtensionContext ExtensionContexts}.
 */
public final class ExtensionContextUtils {

  /**
   * JUnit configuration parameter that controls whether {@link AutoCloseable} values in an
   * {@link ExtensionContext.Store} are closed together with their {@link ExtensionContext}.
   */
  public static final String STORE_CLOSE_AUTOCLOSEABLE_ENABLED = "junit.jupiter.extensions.store.close.autocloseable.enabled";

  private ExtensionContextUtils() {
  }

  /**
   * Searches the given {@link ExtensionContext} and its parents for the first element annotated with the given
   * {@link Annotation} type.
   *
   * @param extensionContext
   *     The {@link ExtensionContext} to start the search. May be {@code null}.
   * @param annotationType
   *     The {@link Annotation} type to search.
   * @return The {@link Annotation} found together with the {@link ExtensionContext} of the annotated element.
   */
  public static <A extends Annotation> Optional<Entry<A, ExtensionContext>> findAnnotationContext(ExtensionContext extensionContext, Class<A> annotationType) {
    return Stream.iterate(extensionContext, Objects::nonNull, c -> c.getParent().orElse(null))
        .flatMap(c -> AnnotationSupport.findAnnotation(c.getElement(), annotationType)
            .map(a -> Map.entry(a, c))
            .stream())
        .findFirst();
  }

  /**
   * Registers an action that is executed as soon as the given {@link ExtensionContext} is closed. Actions are executed
   * in the reverse order of their registration.
   *
   * @param context
   *     The {@link ExtensionContext} whose end triggers the action.
   * @param key
   *     The key of the action. Must be unique within the given {@link ExtensionContext}.
   * @param action
   *     The action to execute.
   * @throws ExtensionConfigurationException
   *     if an action with the same key is already registered for the given {@link ExtensionContext} or if JUnit is
   *     configured not to close {@link AutoCloseable} values (see {@link #STORE_CLOSE_AUTOCLOSEABLE_ENABLED}).
   */
  public static void registerCloseAction(ExtensionContext context, Object key, AutoCloseable action) {
    ensureStoreClosesAutoCloseables(context);
    var store = context.getStore(Namespace.create(ExtensionContextUtils.class, context));
    if (store.get(key) != null) {
      throw new ExtensionConfigurationException("A close action with key '" + key + "' is already registered for '" + context.getUniqueId() + "'.");
    }
    store.put(key, action);
  }

  /**
   * Ensures JUnit closes {@link AutoCloseable} values of an {@link ExtensionContext.Store} together with their
   * {@link ExtensionContext}. Extensions that rely on this for their cleanup must call this method.
   *
   * @throws ExtensionConfigurationException
   *     if {@link #STORE_CLOSE_AUTOCLOSEABLE_ENABLED} is set to {@code false}.
   */
  public static void ensureStoreClosesAutoCloseables(ExtensionContext context) {
    var enabled = context.getConfigurationParameter(STORE_CLOSE_AUTOCLOSEABLE_ENABLED, Boolean::parseBoolean).orElse(Boolean.TRUE);
    if (Boolean.FALSE.equals(enabled)) {
      throw new ExtensionConfigurationException("The extensions require JUnit to close the AutoCloseable values of an ExtensionContext.Store. Remove the configuration parameter '"
          + STORE_CLOSE_AUTOCLOSEABLE_ENABLED + "=false'.");
    }
  }
}
