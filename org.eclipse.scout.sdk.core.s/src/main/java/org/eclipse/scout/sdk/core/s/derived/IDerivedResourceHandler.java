/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.s.derived;

import java.util.Collection;
import java.util.Optional;

import org.eclipse.scout.sdk.core.s.environment.IEnvironment;
import org.eclipse.scout.sdk.core.s.environment.IFuture;
import org.eclipse.scout.sdk.core.s.environment.IProgress;

public interface IDerivedResourceHandler {

  /**
   * Creates all derived resources of this handler.
   * 
   * @param env
   *          The {@link IEnvironment} on which the handler should be executed. Must not be {@code null}.
   * @param progress
   *          The {@link IProgress indicator} to report progress and handle cancellation. Must not be {@code null}.
   * @return A {@link Collection} of all asynchronous write operations that have been scheduled by the handler. The
   *         implementation must ensure that ALL async tasks scheduled by this handler will be returned by this method
   *         call even though there might be an exception inside. Otherwise, the caller cannot ensure to wait for the
   *         already scheduled tasks which might the async task to fail because the underlying transaction and
   *         {@link IEnvironment} have been closed.
   */
  Collection<? extends IFuture<?>> apply(IEnvironment env, IProgress progress);

  /**
   * @return The source from which this handler creates its resources. Its type depends on the environment. The default is
   * an empty {@link Optional}.
   */
  default Optional<Object> source() {
    return Optional.empty();
  }

  /**
   * Gets the handler that completes the work of several handlers, e.g. because they contribute to the same file.
   *
   * @return The handler to execute once after all other handlers have been executed. Several handlers may return the same
   * instance. The default is an empty {@link Optional}.
   */
  default Optional<IDerivedResourceHandler> completionHandler() {
    return Optional.empty();
  }

  /**
   * Called on a {@link #completionHandler()} as soon as the update does not execute it anymore, even if the last
   * execution failed. It is not called if the update is canceled.
   */
  default void updateCompleted() {
  }
}
