/*
 * Copyright (c) 2010, 2024 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.java.ecj;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.eclipse.scout.sdk.core.java.model.spi.ClasspathSpi;
import org.junit.jupiter.api.Test;

/**
 * <h3>{@link JavaEnvironmentWithEcjBuilderTest}</h3>
 *
 * @since 7.0.0
 */
public class JavaEnvironmentWithEcjBuilderTest {
  @Test
  public void testBucketOf() {
    assertEquals(0, JavaEnvironmentWithEcjBuilder.bucketOf(createClasspathEntryMock(true), p -> true).intValue());
    assertEquals(1, JavaEnvironmentWithEcjBuilder.bucketOf(createClasspathEntryMock(true), p -> false).intValue());
    assertEquals(2, JavaEnvironmentWithEcjBuilder.bucketOf(createClasspathEntryMock(false), p -> true).intValue());
    assertEquals(3, JavaEnvironmentWithEcjBuilder.bucketOf(createClasspathEntryMock(false), p -> false).intValue());
  }

  @Test
  public void testSourceAttachmentsOfRelativePaths() {
    var builder = JavaEnvironmentWithEcjBuilder.create();
    var entries = new ArrayList<ClasspathEntry>();
    builder.appendSourceAttachments(List.of(Path.of("target/classes"), Path.of("target/test-classes"), Path.of("not-existing.jar")), entries);
    var expected = Stream.of("src/main/java", "src/test/java")
        .map(builder.currentDirectory()::resolve)
        .filter(Files::isDirectory)
        .toList();
    assertFalse(expected.isEmpty());
    assertTrue(entries.stream().map(ClasspathEntry::path).toList().containsAll(expected));
  }

  private static ClasspathEntry createClasspathEntryMock(boolean isSource) {
    var path = mock(Path.class);
    var mock = mock(ClasspathEntry.class);
    when(mock.mode()).thenReturn(isSource ? ClasspathSpi.MODE_SOURCE : ClasspathSpi.MODE_BINARY);
    when(mock.path()).thenReturn(path);
    return mock;
  }
}
