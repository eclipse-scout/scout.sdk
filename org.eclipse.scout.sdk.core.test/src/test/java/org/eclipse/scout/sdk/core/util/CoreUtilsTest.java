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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Set;
import java.util.function.BiConsumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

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

  @Test
  public void testDeleteDirectory(@TempDir Path tempDir) throws IOException {
    var toDelete = Files.createDirectories(tempDir.resolve("toDelete"));
    Files.createDirectories(toDelete.resolve("sub/empty"));
    Files.writeString(toDelete.resolve("sub/file.txt"), "content");
    CoreUtils.deleteDirectory(toDelete);
    assertFalse(Files.exists(toDelete));
    CoreUtils.deleteDirectory(toDelete); // not existing: does nothing
  }

  @Test
  @DisabledOnOs(OS.WINDOWS)
  public void testDeleteDirectorySymbolicLinks(@TempDir Path tempDir) throws IOException {
    var dangling = Files.createSymbolicLink(tempDir.resolve("dangling"), tempDir.resolve("not-existing"));
    CoreUtils.deleteDirectory(dangling);
    assertFalse(Files.exists(dangling, LinkOption.NOFOLLOW_LINKS));

    var target = Files.createDirectories(tempDir.resolve("target"));
    var file = Files.writeString(target.resolve("file.txt"), "content");
    var link = Files.createSymbolicLink(tempDir.resolve("link"), target);
    CoreUtils.deleteDirectory(link);
    assertFalse(Files.exists(link, LinkOption.NOFOLLOW_LINKS));
    assertTrue(Files.exists(file)); // link target is not deleted
  }

  @Test
  @DisabledOnOs(OS.WINDOWS)
  public void testDeleteDirectoryNotReadable(@TempDir Path tempDir) throws IOException {
    var parent = Files.createDirectories(tempDir.resolve("parent"));
    var notReadable = Files.createDirectories(parent.resolve("not-readable"));
    Files.setPosixFilePermissions(notReadable, Set.of());
    assumeFalse(Files.isReadable(notReadable)); // e.g. root user
    CoreUtils.deleteDirectory(parent);
    assertFalse(Files.exists(parent));
  }

  @Test
  public void testInvokeDefaultMethod() throws NoSuchMethodException {
    var proxy = Proxy.newProxyInstance(IDefaultMethodFixture.class.getClassLoader(), new Class<?>[]{IDefaultMethodFixture.class}, CoreUtils::invokeDefaultMethod);
    var fixture = (IDefaultMethodFixture) proxy;
    assertEquals("default", fixture.withoutArgs());
    assertEquals(3, fixture.sum(1, 2));
    assertThrows(IllegalStateException.class, fixture::failUnchecked);

    var failChecked = IDefaultMethodFixture.class.getMethod("failChecked");
    var exception = assertThrows(SdkException.class, () -> CoreUtils.invokeDefaultMethod(proxy, failChecked, null));
    assertEquals(IOException.class, exception.getCause().getClass());
  }

  public interface IDefaultMethodFixture {
    default String withoutArgs() {
      return "default";
    }

    default int sum(int a, int b) {
      return a + b;
    }

    default void failUnchecked() {
      throw new IllegalStateException("expected JUnit test exception");
    }

    default void failChecked() throws IOException {
      throw new IOException("expected JUnit test exception");
    }
  }
}
