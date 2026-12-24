/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.typescript;

import static org.eclipse.scout.sdk.core.typescript.TypeScriptTypes.fromStringLiteral;
import static org.eclipse.scout.sdk.core.typescript.TypeScriptTypes.isPrimitive;
import static org.eclipse.scout.sdk.core.typescript.TypeScriptTypes.requiresParentheses;
import static org.eclipse.scout.sdk.core.typescript.TypeScriptTypes.toStringLiteral;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.eclipse.scout.sdk.core.typescript.model.api.IDataType.DataTypeFlavor;
import org.junit.jupiter.api.Test;

@SuppressWarnings("UnnecessaryUnicodeEscape")
public class TypeScriptTypesTest {

  @Test
  public void testIsPrimitive() {
    assertFalse(isPrimitive(null));
    assertTrue(isPrimitive(TypeScriptTypes._string));
    assertTrue(isPrimitive(TypeScriptTypes._number));
    assertTrue(isPrimitive(TypeScriptTypes._bigint));
    assertTrue(isPrimitive(TypeScriptTypes._boolean));
    assertTrue(isPrimitive(TypeScriptTypes._symbol));
    assertTrue(isPrimitive(TypeScriptTypes._undefined));
    assertTrue(isPrimitive(TypeScriptTypes._null));
    assertFalse(isPrimitive(TypeScriptTypes._object));
    assertFalse(isPrimitive(TypeScriptTypes._any));
    assertFalse(isPrimitive("FancyType"));
  }

  @Test
  public void testRequiresParentheses() {
    assertTrue(requiresParentheses(DataTypeFlavor.Array, DataTypeFlavor.Union));
    assertTrue(requiresParentheses(DataTypeFlavor.Array, DataTypeFlavor.Intersection));
    assertTrue(requiresParentheses(DataTypeFlavor.Union, DataTypeFlavor.Intersection));
    assertTrue(requiresParentheses(DataTypeFlavor.Intersection, DataTypeFlavor.Union));
    assertFalse(requiresParentheses(DataTypeFlavor.Array, DataTypeFlavor.Array));
    assertFalse(requiresParentheses(DataTypeFlavor.Union, DataTypeFlavor.Union));
    assertFalse(requiresParentheses(DataTypeFlavor.Union, DataTypeFlavor.Single));
    assertFalse(requiresParentheses(DataTypeFlavor.Single, DataTypeFlavor.Union));
  }

  @Test
  public void testFromStringLiteral() {
    assertNull(fromStringLiteral(null));
    assertEquals("", fromStringLiteral("''").toString());
    assertEquals("top", fromStringLiteral("top").toString());
    assertEquals("top", fromStringLiteral("'top'").toString());
    assertEquals("top", fromStringLiteral("\"top\"").toString());
    assertEquals("${textKey:a}", fromStringLiteral("`${textKey:a}`").toString());
    assertEquals("it's", fromStringLiteral("'it\\'s'").toString());
    assertEquals("a\\n", fromStringLiteral("'a\\\\n'").toString());
    assertEquals("\b\t\n\f\r\0" + (char) 0x0B, fromStringLiteral("'\\b\\t\\n\\f\\r\\0\\v'").toString());
    assertEquals("AAA", fromStringLiteral("'\\x41\\u0041\\u{41}'").toString());
    assertEquals(Character.toString(0x1F600), fromStringLiteral("'\\u{1F600}'").toString());
    assertEquals("as$", fromStringLiteral("'\\a\\s\\$'").toString());
    assertEquals("ab", fromStringLiteral("'a\\\nb'").toString());
    assertEquals("ab", fromStringLiteral("'a\\\r\nb'").toString());
    assertEquals("\\xZ \\u12 \\u{110000} \\", fromStringLiteral("'\\xZ \\u12 \\u{110000} \\'").toString());

    var in = "it's \"a\" \\ \n \0 $1 " + Character.toString(0x1F600);
    assertEquals(in, fromStringLiteral(toStringLiteral(in)).toString());
  }

  @Test
  public void testToStringLiteral() {
    assertNull(toStringLiteral(null));
    assertEquals("''", toStringLiteral("").toString());
    assertEquals("'top'", toStringLiteral("top").toString());
    assertEquals("'it\\'s'", toStringLiteral("it's").toString());
    assertEquals("'a\"b'", toStringLiteral("a\"b").toString());
    assertEquals("'a\\\\b'", toStringLiteral("a\\b").toString());
    assertEquals("'\\b\\t\\n\\f\\r'", toStringLiteral("\b\t\n\f\r").toString());
    assertEquals("'a\\u0000b\\u2028c'", toStringLiteral("a\0b" + (char) 0x2028 + 'c').toString());
    assertEquals("'\u00E4'", toStringLiteral("\u00E4").toString());
  }
}
