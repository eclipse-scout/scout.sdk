/*
 * Copyright (c) 2010, 2023 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.log;

import java.util.List;
import java.util.Optional;

/**
 * <h3>{@link FormattingTuple}</h3> Use {@link MessageFormatter#arrayFormat(CharSequence, Object...)} to obtain a
 * {@link FormattingTuple} instance.
 *
 * @param message
 *          The message with all formatting anchors replaced.
 * @param throwables
 *          An unmodifiable {@link List} with all {@link Throwable}s of the arguments.
 * @since 6.1.0
 */
public record FormattingTuple(String message, List<Throwable> throwables) {

  public FormattingTuple {
    throwables = List.copyOf(throwables);
  }

  /**
   * @return The first {@link Throwable} of the arguments.
   */
  public Optional<Throwable> firstThrowable() {
    return throwables().stream().findFirst();
  }
}
