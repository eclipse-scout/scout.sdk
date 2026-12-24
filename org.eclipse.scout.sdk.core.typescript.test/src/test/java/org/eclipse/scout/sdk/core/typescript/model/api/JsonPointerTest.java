/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * AI Disclosure: This file was partially AI-generated.
 * The AI-generated portions are made available under CC0-1.0
 * and not subject to the project's licence.
 *
 * SPDX-License-Identifier: EPL-2.0 and CC0-1.0
 */
package org.eclipse.scout.sdk.core.typescript.model.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;

import org.eclipse.scout.sdk.core.typescript.model.api.JsonPointer.IJsonPointerElement;
import org.eclipse.scout.sdk.core.util.SdkException;
import org.junit.jupiter.api.Test;

public class JsonPointerTest {

  private static final P_Element ROOT = new P_Element(Map.of("arr", List.of(Map.of("a", "x"), "y")));

  @Test
  public void testFind() {
    assertEquals("x", find("/arr/0/a"));
    assertEquals("y", find("/arr/1"));
    assertEquals("y", find("/arr/1/"));
  }

  @Test
  public void testRoot() {
    assertSame(ROOT, JsonPointer.compile(null).find(ROOT));
    assertSame(ROOT, JsonPointer.compile("").find(ROOT));
    assertSame(ROOT, JsonPointer.compile("/").find(ROOT));
    assertSame(ROOT, JsonPointer.compile("//").find(ROOT));
  }

  @Test
  public void testNotExisting() {
    assertNull(find("/other/a"));
    assertNull(find("/arr/2"));
    assertNull(find("/arr/2/a"));
    assertNull(find("/arr/3/a"));
    assertNull(find("/arr/1/a"));
  }

  @Test
  public void testInvalidArrayIndex() {
    assertNull(find("/arr/foo"));
    assertNull(find("/arr/-"));
    assertNull(find("/arr/-1"));
    assertNull(find("/arr/+1"));
    assertNull(find("/arr/01"));
    assertNull(find("/arr//a"));
    assertNull(find("/arr/99999999999"));
  }

  @Test
  public void testWithoutLeadingSlash() {
    assertThrows(SdkException.class, () -> JsonPointer.compile("arr/0"));
  }

  private static Object find(String pointer) {
    var result = (P_Element) JsonPointer.compile(pointer).find(ROOT);
    return result == null ? null : result.value();
  }

  private record P_Element(Object value) implements IJsonPointerElement {
    @Override
    public int arrayLength() {
      return value instanceof List<?> list ? list.size() : 0;
    }

    @Override
    public boolean isObject() {
      return value instanceof Map<?, ?>;
    }

    @Override
    public IJsonPointerElement element(String name) {
      return create(((Map<?, ?>) value).get(name));
    }

    @Override
    public IJsonPointerElement element(int index) {
      var list = (List<?>) value;
      return index < list.size() ? create(list.get(index)) : null;
    }

    private static IJsonPointerElement create(Object o) {
      return o == null ? null : new P_Element(o);
    }
  }
}
