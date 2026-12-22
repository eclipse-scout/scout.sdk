/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.util;

import static org.eclipse.scout.sdk.core.util.CoreUtils.extensionOf;
import static org.eclipse.scout.sdk.core.util.CoreUtils.getRootCause;
import static org.eclipse.scout.sdk.core.util.CoreUtils.isDoubleDifferent;
import static org.eclipse.scout.sdk.core.util.CoreUtils.toStringIfOverwritten;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.function.BiConsumer;

import org.junit.jupiter.api.Test;

public class CoreUtilsTest {

  @Test
  public void testGetRootCause() {
    assertNull(getRootCause(null));

    var singleException = new RuntimeException("some exception");
    assertSame(singleException, getRootCause(singleException));

    var root = new SdkException("root");
    var nestedException = new RuntimeException("nested some exception", new IOException("second level", root));
    assertSame(root, getRootCause(nestedException));

    /** @noinspection SerializableInnerClassWithNonSerializableOuterClass SerializableNonStaticInnerClassWithoutSerialVersionUID */
    class LoopException extends RuntimeException {
      LoopException() {
        super("loop");
      }

      @Override
      public synchronized Throwable getCause() {
        //noinspection ReturnOfInnerClass
        return this;
      }
    }
    var loop = new LoopException();
    assertSame(loop, getRootCause(loop));

    var nestedLoopException = new RuntimeException("nested some exception", new IOException("second level", loop));
    assertSame(loop, getRootCause(nestedLoopException));
  }

  @Test
  public void testExtensionOf() {
    assertEquals("", extensionOf((String) null));
    assertEquals("", extensionOf((String) null));
    assertEquals("", extensionOf(""));
    assertEquals("gitignore", extensionOf(".gitignore"));
    assertEquals("txt", extensionOf("test.txt"));
    assertEquals("js", extensionOf("a/asdf/ddd/test.js"));
    assertEquals("", extensionOf("test"));
    assertEquals("jpg", extensionOf("test.JPG"));
    assertEquals("", extensionOf("endsWithDot."));

    assertEquals("", extensionOf((Path) null));
    assertEquals("", extensionOf((Path) null));
    assertEquals("", extensionOf(Paths.get("")));
    assertEquals("gitignore", extensionOf(Paths.get(".gitignore")));
    assertEquals("txt", extensionOf(Paths.get("test.txt")));
    assertEquals("js", extensionOf(Paths.get("a/asdf/ddd/test.js")));
    assertEquals("", extensionOf(Paths.get("test")));
  }

  @Test
  public void testToStringIfOverwritten() {
    BiConsumer<?, ?> op = (a, b) -> {
    };
    assertFalse(toStringIfOverwritten(op).isPresent());
    assertFalse(toStringIfOverwritten(new Object()).isPresent());
    assertFalse(toStringIfOverwritten(null).isPresent());
    assertFalse(toStringIfOverwritten("").isPresent());
    assertTrue(toStringIfOverwritten("test obj").isPresent());
  }

  @Test
  public void testIsDoubleDifferent() {
    assertTrue(isDoubleDifferent(1.1113d, 1.1115d, 0.0001d));
    assertTrue(isDoubleDifferent(1.0d, 2.0d, 0.9d));
    assertFalse(isDoubleDifferent(1.111d, 1.112d, 0.01d));
    assertFalse(isDoubleDifferent(-0.0d, 0.0d, 0.000000001d));
    assertFalse(isDoubleDifferent(-0.0d, 0.0d, 1.0d));
    assertFalse(isDoubleDifferent(-0.0d, 0.0d, 0.0d));

    // min/max values
    assertTrue(isDoubleDifferent(-Double.MAX_VALUE, Double.MAX_VALUE, 10000.0d));
    assertTrue(isDoubleDifferent(Double.MAX_VALUE, Double.MIN_VALUE, 10000.0d));
    assertTrue(isDoubleDifferent(Double.MIN_VALUE, Double.MAX_VALUE, 10000.0d));
    assertTrue(isDoubleDifferent(Double.MAX_VALUE, -Double.MAX_VALUE, 10000.0d));
    assertTrue(isDoubleDifferent(Double.MIN_VALUE, -Double.MIN_VALUE, 0.0d));
    assertFalse(isDoubleDifferent(Double.MAX_VALUE, Double.MAX_VALUE, 10000.0d));
    assertFalse(isDoubleDifferent(Double.MIN_VALUE, Double.MIN_VALUE, 10000.0d));
    assertFalse(isDoubleDifferent(-Double.MAX_VALUE, -Double.MAX_VALUE, 10000.0d));
    assertFalse(isDoubleDifferent(-Double.MIN_VALUE, -Double.MIN_VALUE, 10000.0d));

    // infinity comparisons
    assertFalse(isDoubleDifferent(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, 10000.0d));
    assertFalse(isDoubleDifferent(Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, 10000.0d));
    assertTrue(isDoubleDifferent(Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 10000.0d));
    assertTrue(isDoubleDifferent(Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, 10000.0d));
    assertTrue(isDoubleDifferent(Double.NEGATIVE_INFINITY, 100.0d, 10000.0d));
    assertTrue(isDoubleDifferent(Double.POSITIVE_INFINITY, 100.0d, 10000.0d));

    // NaN comparisons
    assertTrue(isDoubleDifferent(1.0d, Double.NaN, 1.0d));
    assertTrue(isDoubleDifferent(Double.NaN, 1.0d, 1.0d));
    assertFalse(isDoubleDifferent(Double.NaN, Double.NaN, 1.0d));
    assertFalse(isDoubleDifferent(Float.NaN, Float.NaN, Float.POSITIVE_INFINITY));
    assertFalse(isDoubleDifferent(Double.NaN, Double.NaN, Double.POSITIVE_INFINITY));
    assertFalse(isDoubleDifferent(Double.NaN, Double.NaN, Double.NEGATIVE_INFINITY));
  }
}
