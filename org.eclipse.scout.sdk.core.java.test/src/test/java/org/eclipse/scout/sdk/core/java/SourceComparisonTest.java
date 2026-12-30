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
package org.eclipse.scout.sdk.core.java;

import static org.eclipse.scout.sdk.core.java.SourceComparison.contentHash;
import static org.eclipse.scout.sdk.core.java.SourceComparison.hasSameContent;
import static org.eclipse.scout.sdk.core.java.SourceComparison.hasSameJavaCode;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

public class SourceComparisonTest {

  @Test
  public void testWhitespaceAndImportOrderIsIgnored() {
    assertTrue(hasSameJavaCode("import a.B;\nimport c.D;\n\nclass X { int a; }", "import c.D;\r\n  import a.B;\r\nclass X {\r\n  int a;\r\n}\r\n"));
  }

  @Test
  public void testDuplicateImportsAreIgnored() {
    assertTrue(hasSameJavaCode("import a.B;\nimport a.B;\nclass X {}", "import a.B;\nclass X {}"));
  }

  @Test
  public void testCodeChanges() {
    assertFalse(hasSameJavaCode("class X { int a; int b; }", "class X { int b; int a; }"));
    assertFalse(hasSameJavaCode("// a\nclass X {}", "// b\nclass X {}"));
    assertFalse(hasSameJavaCode("class X { int a; }", "class X { int b; }"));
    assertFalse(hasSameJavaCode("import a.B;\nclass X {}", "import a.C;\nclass X {}"));
    assertFalse(hasSameJavaCode("import a.B;\nclass X {}", "class X {}"));
  }

  @Test
  public void testWhitespaceInLiteralsIsRelevant() {
    assertFalse(hasSameJavaCode("String s = \"a b\";", "String s = \"ab\";"));
    assertFalse(hasSameJavaCode("String s = \"\\\"a b\";", "String s = \"\\\"ab\";"));
    assertFalse(hasSameJavaCode("char c = ' ';", "char c = '';"));
    assertFalse(hasSameJavaCode("String s = \"\"\"\n  a\n  \"b c\"\"\"\";", "String s = \"\"\"\n  a\n  \"bc\"\"\"\";"));
  }

  @Test
  public void testWhitespaceSeparatingWordsIsRelevant() {
    assertTrue(hasSameJavaCode("foo  bar;", "foo\nbar ;"));
    assertFalse(hasSameJavaCode("Foo bar;", "Foob ar;"));
    assertFalse(hasSameJavaCode("x = a++ + b;", "x = a + ++b;"));
    assertFalse(hasSameJavaCode("// can not", "// cannot"));
    assertFalse(hasSameJavaCode("/* can not */", "/* cannot */"));
  }

  @Test
  public void testCodeOnSameLineAsImport() {
    assertTrue(hasSameJavaCode("import  a.B ; class X { int  a; }", "import a.B;\nclass X { int a; }"));
    assertTrue(hasSameJavaCode("import a.B; import static c.D.*;", "import static c.D.*;\nimport\ta.B;"));
    assertFalse(hasSameJavaCode("import a.B; int x;\nint y;", "int y;\nimport a.B; int x;"));
    assertFalse(hasSameJavaCode("import a.B; // b", "import a.B; // c"));
  }

  @Test
  public void testImportNotTerminated() {
    assertFalse(hasSameJavaCode("import a.B\nclass X { int a; }", "import a.B\nclass X { int b; }"));
    assertFalse(hasSameJavaCode("import a", "import b"));
  }

  @Test
  public void testLineSeparatorsInTextBlocksAreIgnored() {
    var source = "String s = \"\"\"\n  a\n  b\"\"\";";
    assertTrue(hasSameJavaCode(source, source.replace("\n", "\r\n")));
  }

  @Test
  public void testImportsInTextBlocksAreNoImports() {
    assertFalse(hasSameJavaCode("String s = \"\"\"\nimport a;\nimport b;\n\"\"\";", "String s = \"\"\"\nimport b;\nimport a;\n\"\"\";"));
  }

  @Test
  public void testQuotesInCommentsAreNoLiterals() {
    assertTrue(hasSameJavaCode("// don't change\nint  a;", "// don't change\n\nint a;"));
    assertTrue(hasSameJavaCode("// 3\" wide\nint  a;", "// 3\" wide\nint a;"));
    assertTrue(hasSameJavaCode("/* \"a  b\" */ int a;", "/* \"a b\" */ int a;"));
    assertFalse(hasSameJavaCode("/* don't */ String s = \"it's a  b\";", "/* don't */ String s = \"it's a b\";"));
    assertFalse(hasSameJavaCode("// uses \"\"\"\nString s = \"\"\"\n  a  b\"\"\";", "// uses \"\"\"\nString s = \"\"\"\n  a b\"\"\";"));
  }

  @Test
  public void testLineCommentEnd() {
    assertFalse(hasSameJavaCode("// a\nint b;", "// a int b;"));
    assertFalse(hasSameJavaCode("// a */\nint b;", "// a */ int b;"));
    assertFalse(hasSameJavaCode("/* a */// b\nint c;", "/* a */// b int c;"));
    assertTrue(hasSameJavaCode("int a; // b  \r\n\r\n  int c;", "int a; // b\nint c;"));
    assertTrue(hasSameJavaCode("int a; // b", "int a; // b\n"));
    assertTrue(hasSameJavaCode("/** a */\nint b;", "/** a */ int b;"));
    assertTrue(hasSameJavaCode("/**\n * a\n */\nint b;", "/** * a */ int b;"));
  }

  @Test
  public void testWhitespaceIsOnlyIgnoredInJavaFiles() {
    var java = Path.of("X.java");
    assertTrue(hasSameContent(java, "int  a;", "int a;"));
    assertEquals(contentHash(java, "int  a;"), contentHash(java, "int a;"));

    var yaml = Path.of("x.yaml");
    assertFalse(hasSameContent(yaml, "a:\n  b: 1", "a:\nb: 1"));
    assertTrue(hasSameContent(yaml, "a:\r\n  b: 1", "a:\n  b: 1"));
    assertEquals(contentHash(yaml, "a:\r\n  b: 1"), contentHash(yaml, "a:\n  b: 1"));
  }

  @Test
  public void testUnterminatedLiteral() {
    assertTrue(hasSameJavaCode("int  a; \"", "int a; \""));
    assertFalse(hasSameJavaCode("\"\\", "'\\"));
  }
}
