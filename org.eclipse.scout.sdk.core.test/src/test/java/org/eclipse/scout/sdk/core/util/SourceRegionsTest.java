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
package org.eclipse.scout.sdk.core.util;

import static java.util.stream.Collectors.joining;
import static org.eclipse.scout.sdk.core.util.SourceSyntax.JAVA;
import static org.eclipse.scout.sdk.core.util.SourceSyntax.JAVASCRIPT;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Random;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.eclipse.scout.sdk.core.util.SourceRegions.RegionType;
import org.junit.jupiter.api.Test;

public class SourceRegionsTest {

  @Test
  public void testComments() {
    Stream.of(JAVA, JAVASCRIPT).forEach(syntax -> {
      assertRegions(syntax,
          "a // 'b' /*\nc",
          "..KKKKKKKKK..");
      assertRegions(syntax,
          "a //b\r\nc //d\re",
          "..KKKK...KKK..");
      assertRegions(syntax,
          "a/** 'b' // **/c/**/d/*/e*/f",
          ".KKKKKKKKKKKKKK.KKKK.KKKKKK.");
      assertRegions(syntax,
          "a / b /* c",
          "......KKKK");
      assertRegions(syntax,
          "// /*\n1/2\n// */\n",
          "KKKKK.....KKKKK.");
    });
  }

  @Test
  public void testCommentTypes() {
    var src = "/* a */// b */\n/* // c\n*/";
    var lineCommentStart = src.indexOf("// b");
    var lineCommentEnd = src.indexOf('\n');
    Stream.of(JAVA, JAVASCRIPT)
        .map(syntax -> SourceRegions.parse(src, syntax))
        .forEach(regions -> {
          for (var i = 0; i < src.length(); i++) {
            assertEquals(i >= lineCommentStart && i < lineCommentEnd, regions.typeAt(i) == RegionType.LINE_COMMENT, "position " + i);
            assertEquals(i != lineCommentEnd, regions.isInComment(i), "position " + i);
          }
        });
  }

  @Test
  public void testStrings() {
    Stream.of(JAVA, JAVASCRIPT).forEach(syntax -> {
      assertRegions(syntax,
          "a = \"b//\" + 'c/*' + d",
          "....SSSSS...SSSSS....");
      assertRegions(syntax,
          "'a\"b' + \"a'b\" + '\\'' + '\\\\' + a",
          "SSSSS...SSSSS...SSSS...SSSS....");
      assertRegions(syntax,
          "a/\"b\"/c",
          "..SSS..");
    });
  }

  @Test
  public void testUnterminatedStringEndsAtLineEnd() {
    assertRegions(JAVA,
        "a = 'don\nb = \"c\"",
        "....SSSS.....SSS");
    assertRegions(JAVA,
        "'a\r\nb",
        "SSS..");
    assertRegions(JAVASCRIPT,
        "'a\\\r\nb' + c",
        "SSSSSSS....");
    assertRegions(JAVA,
        "a'\\",
        ".SS");
  }

  @Test
  public void testJavaTextBlock() {
    assertRegions(JAVA,
        "a(\"\"\"\n it's \"b\" \\\"\"\" // c\"\"\", d) // e",
        "..SSSSSSSSSSSSSSSSSSSSSSSSSS.....KKKK");
    assertRegions(JAVA,
        "\"\" + a + `",
        "SS........");
  }

  @Test
  public void testTemplateLiterals() {
    assertRegions(JAVASCRIPT,
        "`a\n'b' // c\\` ${d + 'e}'} f` + g",
        "SSSSSSSSSSSSSSSS....SSSSSSSS....");
    assertRegions(JAVASCRIPT,
        "`a${b({c: `x${d}`})}e` + f",
        "SSSS......SSSS.SS..SSS....");
    assertRegions(JAVASCRIPT,
        "`${}$a${/*b*/c}`d",
        "SSSSSSSSKKKKK.SS.");
    assertRegions(JAVASCRIPT,
        "{`a`}",
        ".SSS.");
  }

  @Test
  public void testRegex() {
    assertRegions(JAVASCRIPT,
        "a.replace(/[/'\"]\\//gi, '')",
        "..........RRRRRRRRRRR..SS.");
    assertRegions(JAVASCRIPT,
        "return /'/; a = /* b */ /'/",
        ".......RRR......KKKKKKK.RRR");
    assertRegions(JAVASCRIPT,
        "/'/.test(a) && !/'/.test(b)",
        "RRR.............RRR........");
    assertRegions(JAVASCRIPT,
        "/* a */ /'/",
        "KKKKKKK.RRR");
    assertRegions(JAVASCRIPT,
        "`${/'/.test(a)}${/*b*/ /'/}`",
        "SSSRRR........SSSKKKKK.RRRSS");
  }

  @Test
  public void testRegexAfterCustomKeyword() {
    var syntax = SourceSyntax.builder()
        .string("'")
        .regexLiterals("when")
        .build();
    assertRegions(syntax,
        "when /'/",
        ".....RRR");
    assertRegions(syntax,
        "return /'/",
        "........SS");
  }

  @Test
  public void testDivisionIsNoRegex() {
    Stream.of("a", "a.return", "1", "(a)", "a[0]", "a++", "a--", "a /* b */").forEach(operand -> {
      var regions = SourceRegions.parse(operand + " / 'b' / c", JAVASCRIPT);
      assertTrue(regions.isInCode(operand.length() + 1), operand);
      assertTrue(regions.isInString(operand.length() + 3), operand);
    });
    assertRegions(JAVASCRIPT,
        "'a' / 'b' / c",
        "SSS...SSS....");
    assertRegions(JAVASCRIPT,
        "a = / b\n'c'",
        "........SSS");
  }

  @Test
  public void testNonNullAssertion() {
    assertRegions(JAVASCRIPT,
        "a! / 2; // 'b'",
        "........KKKKKK");
    assertRegions(JAVASCRIPT,
        "a.b! / c(d)! / e[0]! / '/' + f",
        ".......................SSS....");
    assertRegions(JAVASCRIPT,
        "!/'/.test(a) && !/'/.test(b)",
        ".RRR.............RRR........");
    assertRegions(JAVASCRIPT,
        "return!/'/.test(a)",
        ".......RRR........");
    assertRegions(JAVASCRIPT,
        "`${!/'/.test(a)}`",
        "SSS.RRR........SS");
  }

  @Test
  public void testRegexAfterParentheses() {
    assertRegions(JAVASCRIPT,
        "if (a) /'/.test(b);\nc",
        ".......RRR...........");
    assertRegions(JAVASCRIPT,
        "while(a)/`/.test(b);\nc",
        "........RRR...........");
    assertRegions(JAVASCRIPT,
        "if ((a) && b(')') /*)*/) /'/.test(c)",
        ".............SSS..KKKKK..RRR........");
    assertRegions(JAVASCRIPT,
        "if (a) !/'/.test(b)",
        "........RRR........");
    assertRegions(JAVASCRIPT,
        "if(a)!/'/.test(b)",
        "......RRR........");
    assertRegions(JAVASCRIPT,
        "`${(a) / 'b' / c}`",
        "SSS......SSS....SS");
  }

  @Test
  public void testDivisionAfterParentheses() {
    Stream.of("(a)", "b(a)", "a.if(b)", "xif(a)", "if (a) (b)", "a)").forEach(operand -> {
      var regions = SourceRegions.parse(operand + " / 'b' / c", JAVASCRIPT);
      assertTrue(regions.isInCode(operand.length() + 1), operand);
      assertTrue(regions.isInString(operand.length() + 3), operand);
    });
  }

  @Test
  public void testShebang() {
    assertRegions(JAVASCRIPT,
        "#!/bin/it's\na",
        "KKKKKKKKKKK..");
  }

  @Test
  public void testCustomSyntax() {
    var python = SourceSyntax.builder()
        .lineComment("#")
        .string("'")
        .multiLineString("'''")
        .build();
    assertRegions(python,
        "'#a' # it's\n'''don't\n''' + b",
        "SSSS.KKKKKK.SSSSSSSSSSSS....");

    var html = SourceSyntax.builder()
        .blockComment("<!--", "-->")
        .build();
    assertRegions(html,
        "<p>it's<!-- a -->/</p>",
        ".......KKKKKKKKKK.....");

    assertRegions(SourceSyntax.builder().build(), "'a' // b", "........");
    assertThrows(IllegalArgumentException.class, () -> SourceSyntax.builder().string(""));
  }

  @Test
  public void testPositionsOutsideSource() {
    var regions = SourceRegions.parse("'a' /*", JAVA);
    assertEquals(RegionType.STRING, regions.typeAt(-1));
    assertEquals(RegionType.BLOCK_COMMENT, regions.typeAt(5));
    assertTrue(regions.isInCode(3));
    assertFalse(regions.isInCode(4));
    assertTrue(regions.isInComment(4));
    assertTrue(SourceRegions.parse("", JAVA).isInCode(0));
    assertTrue(SourceRegions.parse("a", JAVA).isInCode(100));
  }

  @Test
  public void testEndAt() {
    var regions = SourceRegions.parse("a 'b' // c\nd", JAVA);
    assertEquals(2, regions.endAt(-1));
    assertEquals(2, regions.endAt(0));
    assertEquals(5, regions.endAt(2));
    assertEquals(5, regions.endAt(4));
    assertEquals(6, regions.endAt(5));
    assertEquals(10, regions.endAt(6));
    assertEquals(12, regions.endAt(10));
    assertEquals(12, regions.endAt(100));
    assertEquals(0, SourceRegions.parse("", JAVA).endAt(0));
  }

  /**
   * Checks that sources without a valid syntax can be parsed as well.
   */
  @Test
  @SuppressWarnings("UnsecureRandomNumberGeneration")
  public void testInvalidSources() {
    var alphabet = "/*'\"`${}\\\r\n[]()a<+ #!";
    var random = new Random(1);
    for (var i = 0; i < 50_000; i++) {
      var src = random.ints(random.nextInt(16), 0, alphabet.length())
          .mapToObj(index -> String.valueOf(alphabet.charAt(index)))
          .collect(joining());
      Stream.of(JAVA, JAVASCRIPT).forEach(syntax -> assertDoesNotThrow(() -> SourceRegions.parse(src, syntax), src));
    }
  }

  @Test
  public void testManyUnterminatedRegexOnSameLine() {
    var src = "=[/".repeat(100_000);
    assertTimeoutPreemptively(Duration.ofSeconds(5), () -> SourceRegions.parse(src, JAVASCRIPT));
  }

  @Test
  public void testManyUnmatchedParentheses() {
    var src = "a)/b\n".repeat(100_000);
    assertTimeoutPreemptively(Duration.ofSeconds(5), () -> SourceRegions.parse(src, JAVASCRIPT));
  }

  @Test
  public void testManyNestedParentheses() {
    var src = "(".repeat(100_000) + 'a' + ")/b".repeat(100_000);
    assertTimeoutPreemptively(Duration.ofSeconds(5), () -> SourceRegions.parse(src, JAVASCRIPT));
  }

  /**
   * @param expected
   *     One character per source character: '.' for code, 'K' for comments, 'S' for strings and 'R' for regular
   *     expressions.
   */
  private static void assertRegions(SourceSyntax syntax, String src, String expected) {
    var regions = SourceRegions.parse(src, syntax);
    var actual = IntStream.range(0, src.length())
        .mapToObj(regions::typeAt)
        .map(SourceRegionsTest::toSymbol)
        .collect(joining());
    assertEquals(expected, actual, src);
  }

  private static String toSymbol(RegionType type) {
    return switch (type) {
      case CODE -> ".";
      case LINE_COMMENT, BLOCK_COMMENT -> "K";
      case STRING -> "S";
      case REGEX -> "R";
    };
  }
}
