/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.java.model.spi;

import java.lang.ref.WeakReference;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/**
 * <h3>{@link AbstractSpiElement}</h3>
 *
 * @since 7.0.0
 */
public abstract class AbstractSpiElement<API> {

  private final JavaEnvironmentSpi m_env;
  private final AtomicReference<WeakReference<API>> m_apiRef;

  protected AbstractSpiElement(JavaEnvironmentSpi env) {
    m_env = env;
    m_apiRef = new AtomicReference<>();
  }

  public JavaEnvironmentSpi getJavaEnvironment() {
    return m_env;
  }

  /**
   * @return The api element for this SPI. It is created if it does not exist yet. All threads get the same instance.
   */
  public final API wrap() {
    while (true) {
      var existingRef = m_apiRef.get();
      var existing = resolve(existingRef);
      if (existing != null) {
        return existing;
      }
      var created = internalCreateApi();
      if (m_apiRef.compareAndSet(existingRef, new WeakReference<>(created))) {
        return created;
      }
    }
  }

  /**
   * Sets a new api element for this spi.
   * 
   * @param api
   *          The new api element. May be {@code null}.
   * @return The previous api element or {@code null}.
   */
  public final API internalSetApi(API api) {
    return resolve(m_apiRef.getAndSet(api == null ? null : new WeakReference<>(api)));
  }

  /**
   * Resolves this element new using {@link #internalFindNewElement()} and calls the {@link Function} given if an
   * element was found.
   * 
   * @param function
   *          The function to call. The input to the function is never {@code null}.
   * @return The result of the function call or {@code null} if there is no new element or if it is of another kind than
   *         this element.
   */
  @SuppressWarnings("unchecked")
  protected <T, R> R withNewElement(Function<T, R> function) {
    var newSpi = internalFindNewElement();
    if (!getClass().isInstance(newSpi)) {
      // after a new resolve the item can always be missing or of another kind afterward (e.g. it was deleted in the source)
      return null;
    }
    return function.apply((T) newSpi);
  }

  /**
   * @return The existing api element for this SPI if existing. {@code null} otherwise.
   */
  public final API getExistingApi() {
    return resolve(m_apiRef.get());
  }

  private static <T> T resolve(WeakReference<T> ref) {
    return ref == null ? null : ref.get();
  }

  /**
   * Creates a new api element. May be called concurrently by several threads. Only one of the created elements is used.
   *
   * @return The new api element. Must not be {@code null}.
   */
  protected abstract API internalCreateApi();

  public abstract JavaElementSpi internalFindNewElement();
}
