/*
 * Copyright (c) 2010, 2023 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

/**
 * <h3>{@link SdkExceptionTest}</h3>
 *
 * @since 7.0.0
 */
public class SdkExceptionTest {

  @Test
  public void testMessageOnly() {
    assertEquals("msg", new SdkException("msg").getMessage());
  }

  @Test
  public void testMessageWithArgs() {
    assertEquals("msg12", new SdkException("msg{}{}", "1", 2).getMessage());

    var inner = new Exception("inner");
    var exception = new SdkException("msg{}{}", null, 22, inner);
    assertEquals("msgnull22", exception.getMessage());
    assertSame(inner, exception.getCause());
  }

  @Test
  public void testExceptionOnly() {
    var inner = new Exception("inner");
    var exception = new SdkException(inner);
    assertEquals("java.lang.Exception: inner", exception.getMessage());
    assertSame(inner, exception.getCause());
  }
}
