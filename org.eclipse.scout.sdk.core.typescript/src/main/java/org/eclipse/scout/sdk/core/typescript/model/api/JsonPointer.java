/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.typescript.model.api;

import java.util.Arrays;
import java.util.regex.Pattern;

import org.eclipse.scout.sdk.core.util.CoreUtils;
import org.eclipse.scout.sdk.core.util.SdkException;
import org.eclipse.scout.sdk.core.util.Strings;

/**
 * Implementation for <a href="https://www.rfc-editor.org/rfc/rfc6901">JavaScript Object Notation (JSON)
 * Pointer</a>.<br>
 * See {@link #compile(CharSequence)} for examples on how to use it.
 */
public final class JsonPointer {

  private static final Pattern ARRAY_INDEX_PATTERN = Pattern.compile("0|[1-9][0-9]*");

  private final String[] m_tokens; // may be null
  private final CharSequence m_raw;

  private JsonPointer(String[] tokens, CharSequence pointer) {
    m_tokens = tokens;
    m_raw = pointer;
  }

  /**
   * Creates a new pointer based on the given path.<br>
   * <br>
   * Examples:
   * <ul>
   * <li>/objectAttrib/subObjectAttrib/attribute</li>
   * <li>/arrayAttribute/1/subArray/0/subSubArray/2</li>
   * <li>/obj/m~0n (tilde needs to be escaped: ~0 = ~, so the attributes name is "m~n")</li>
   * <li>/obj/m~1n (slash needs to be escaped: ~1 = /, so the attributes name is "m/n")</li>
   * <li>null (points to the root)</li>
   * </ul>
   * Trailing slashes are ignored.
   * 
   * @param pointer
   *          The pointer path. It points to the root element of the JSON structure if {@code null}.
   * @return The compiled {@link JsonPointer}
   */
  public static JsonPointer compile(CharSequence pointer) {
    if (Strings.isEmpty(pointer)) {
      return new JsonPointer(null, pointer);
    }

    var tokens = CoreUtils.PATH_SEGMENT_SPLIT_PATTERN.splitAsStream(pointer)
        .map(JsonPointer::decode)
        .toArray(String[]::new);
    if (tokens.length < 1) {
      return new JsonPointer(null, pointer); // only slashes
    }
    if (!Strings.isEmpty(tokens[0])) {
      throw new SdkException("A non-empty JSON Pointer must begin with a slash ('/').");
    }
    return new JsonPointer(tokens, pointer);
  }

  /**
   * Adapter for generic json-structure like elements.
   */
  public interface IJsonPointerElement {
    int arrayLength();

    boolean isObject();

    IJsonPointerElement element(String name);

    IJsonPointerElement element(int index);
  }

  /**
   * Resolves this pointer starting at the given element.
   *
   * @param start
   *     The root element. Must not be {@code null}.
   * @return The element this pointer refers to or {@code null} if there is no such element.
   */
  public IJsonPointerElement find(IJsonPointerElement start) {
    var result = start;
    if (m_tokens == null || m_tokens.length < 2) {
      return result;
    }

    var numSegments = m_tokens.length;
    for (var i = 1; i < numSegments; i++) { // Start with index 1, skipping the root token
      if (result.isObject()) {
        result = result.element(m_tokens[i]);
      }
      else {
        var index = getIndex(m_tokens[i]);
        if (index < 0 || index >= result.arrayLength()) {
          return null; // path not found
        }
        result = result.element(index);
      }
      if (result == null) {
        return null; // path not found
      }
    }
    return result;
  }

  /**
   * @return The array index the given token represents or -1 if it is no valid array index.
   */
  static int getIndex(String token) {
    if (!ARRAY_INDEX_PATTERN.matcher(token).matches()) {
      return -1;
    }
    try {
      return Integer.parseInt(token);
    }
    catch (@SuppressWarnings("unused") NumberFormatException ex) {
      return -1; // exceeds the integer range
    }
  }

  static String decode(String escapedToken) {
    return escapedToken.replace("~1", "/").replace("~0", "~"); // the order is relevant: ~01 is decoded to ~1
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    return Arrays.equals(m_tokens, ((JsonPointer) o).m_tokens);
  }

  @Override
  public int hashCode() {
    return Arrays.hashCode(m_tokens);
  }

  @Override
  public String toString() {
    if (m_raw == null) {
      return "null";
    }
    return m_raw.toString();
  }
}
