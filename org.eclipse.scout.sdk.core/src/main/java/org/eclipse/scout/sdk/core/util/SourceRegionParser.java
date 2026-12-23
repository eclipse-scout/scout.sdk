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

import static org.eclipse.scout.sdk.core.util.SourceSyntax.REGEX_DELIMITER;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;

import org.eclipse.scout.sdk.core.util.SourceRegions.RegionType;
import org.eclipse.scout.sdk.core.util.SourceSyntax.Block;

/**
 * Splits a source into its {@link SourceRegions}.
 * <p>
 * The source is read from start to end. {@link #parse()} walks through the code until a comment or literal (a
 * {@link Block}) starts. {@link #parseBlockContent(Block, int)} then searches its end, where the code continues:
 *
 * <pre>
 * a = 'b'; // c
 * |   |  | |
 * |   |  | COMMENT
 * |   |  CODE
 * |   STRING
 * CODE
 * </pre>
 *
 * Only the start of each region is stored. It ends where the next one starts.
 * <p>
 * Templates may contain code, which may contain templates again. The templates whose code is currently parsed are
 * therefore kept on a stack:
 *
 * <pre>
 * `a ${b + `c ${d} e`} f`
 *      |        |
 *      |        two templates on the stack
 *      one template on the stack
 * </pre>
 */
@SuppressWarnings("HardcodedLineSeparator")
final class SourceRegionParser {

  private final String m_src;
  private final SourceSyntax m_syntax;
  private final Deque<Template> m_templates = new ArrayDeque<>();

  /**
   * Start position and type of the regions found so far. Only the first {@link #m_size} elements are used.
   */
  private int[] m_starts = new int[64];
  private RegionType[] m_types = new RegionType[64];
  private int m_size;
  /**
   * Slashes before this position do not start a regular expression because no closing slash follows.
   */
  private int m_noRegexBefore;
  /**
   * Position after the last closing parenthesis known to have no opening parenthesis.
   */
  private int m_unmatchedParenthesisEnd;

  /**
   * A template whose embedded code is currently parsed.
   */
  private static final class Template {
    private final Block m_block;
    /**
     * Position after the characters starting the embedded code (e.g. <code>${</code>).
     */
    private final int m_codeStart;
    /**
     * Number of brackets opened within the embedded code that are not closed yet.
     */
    private int m_depth;

    private Template(Block block, int codeStart) {
      m_block = block;
      m_codeStart = codeStart;
    }
  }

  SourceRegionParser(String src, SourceSyntax syntax) {
    m_src = src;
    m_syntax = syntax;
  }

  SourceRegions parse() {
    startRegion(0, RegionType.CODE);
    var pos = 0;
    while (pos < m_src.length()) {
      var c = m_src.charAt(pos);
      if (m_syntax.isBlockStart(c)) {
        pos = parseBlock(pos);
      }
      else if (!m_templates.isEmpty()) {
        pos = parseTemplateCode(c, pos);
      }
      else {
        pos++;
      }
    }
    return new SourceRegions(Arrays.copyOf(m_starts, m_size), Arrays.copyOf(m_types, m_size));
  }

  /**
   * Parses the comment or literal starting at the given position. If there is none (e.g. a division), only the character
   * at this position is skipped.
   *
   * @return The position at which parsing continues.
   */
  private int parseBlock(int pos) {
    var block = m_syntax.blockAt(m_src, pos);
    if (block != null) {
      startRegion(pos, block.type());
      return parseBlockContent(block, pos + block.start().length());
    }
    if (m_syntax.hasRegexLiterals() && m_src.charAt(pos) == REGEX_DELIMITER && pos >= m_noRegexBefore && isExpressionStart(pos)) {
      var end = regexEnd(pos + 1);
      if (end > 0) {
        startRegion(pos, RegionType.REGEX);
        startRegion(end, RegionType.CODE);
        return end;
      }
    }
    return pos + 1;
  }

  /**
   * Searches the end of a block and starts a new code region there. The block ends after its end delimiter, before the
   * line end (single line blocks only) or at the start of embedded code (templates only).
   *
   * @param start
   *          The position after the start delimiter or, for templates, after the embedded code.
   * @return The position at which parsing continues.
   */
  @SuppressWarnings("java:S135")
  private int parseBlockContent(Block block, int start) {
    var pos = start;
    while (pos < m_src.length()) {
      var c = m_src.charAt(pos);
      if (block.escape() != 0 && c == block.escape()) {
        pos += m_src.startsWith("\r\n", pos + 1) ? 3 : 2; // skip the escape and the escaped character or line break
      }
      else if (!block.multiLine() && isLineEnd(pos)) {
        break;
      }
      else if (block.end() != null && m_src.startsWith(block.end(), pos)) {
        pos += block.end().length();
        break;
      }
      else if (block.interpolation() != null && m_src.startsWith(block.interpolation().start(), pos)) {
        pos += block.interpolation().start().length();
        m_templates.push(new Template(block, pos));
        break;
      }
      else {
        pos++;
      }
    }
    startRegion(Math.min(pos, m_src.length()), RegionType.CODE); // pos is after the end if the source ends with an escape
    return pos;
  }

  /**
   * Handles a character of the code embedded in a template. If it closes the embedded code, the rest of the template is
   * parsed.
   *
   * @return The position at which parsing continues.
   */
  private int parseTemplateCode(char c, int pos) {
    var template = m_templates.element();
    var interpolation = template.m_block.interpolation();
    if (c == interpolation.open()) {
      template.m_depth++;
    }
    else if (c == interpolation.close() && template.m_depth-- == 0) {
      m_templates.pop();
      startRegion(pos, template.m_block.type());
      return parseBlockContent(template.m_block, pos + 1);
    }
    return pos + 1;
  }

  /**
   * @return {@code true} for \n and for \r without a following \n. The \r of a Windows line break is no line end.
   */
  private boolean isLineEnd(int pos) {
    var c = m_src.charAt(pos);
    return c == '\n' || c == '\r' && !m_src.startsWith("\n", pos + 1);
  }

  /**
   * @param start
   *          The position after the opening slash.
   * @return The position after the regular expression including its flags or -1 if it does not end on the same line.
   */
  @SuppressWarnings("java:S6916")
  private int regexEnd(int start) {
    var inCharacterClass = false; // slashes within [...] do not end the regular expression
    var pos = start;
    while (pos < m_src.length() && !isLineEnd(pos)) {
      switch (m_src.charAt(pos)) {
        case '\\' -> pos++;
        case '[' -> inCharacterClass = true;
        case ']' -> inCharacterClass = false;
        case REGEX_DELIMITER -> {
          if (!inCharacterClass) {
            // skip the closing slash and the flags
            do {
              pos++;
            } while (pos < m_src.length() && Character.isJavaIdentifierPart(m_src.charAt(pos)));
            return pos;
          }
        }
        default -> {
          // nop
        }
      }
      pos++;
    }
    m_noRegexBefore = pos;
    return -1;
  }

  /**
   * Decides if a slash starts a regular expression or is a division. For this the source is searched backwards for the
   * last character that is neither whitespace nor part of a comment:
   *
   * <pre>
   * a = /b/      expression expected: regular expression
   * a /b/ c      operator expected: division
   * 'a' /b/ c    operator expected: division
   * </pre>
   *
   * @return {@code true} if an expression may start at the given position, {@code false} if an operator is expected.
   */
  private boolean isExpressionStart(int position) {
    var codeStart = m_templates.isEmpty() ? 0 : m_templates.element().m_codeStart;
    var pos = position;
    var region = m_size - 1;
    while (pos > codeStart) {
      var regionStart = m_starts[region];
      if (regionStart >= pos) {
        region--; // region is completely processed
      }
      else if (m_types[region] == RegionType.COMMENT) {
        pos = regionStart;
      }
      else if (m_types[region] != RegionType.CODE) {
        return false; // a literal is a value
      }
      else if (Character.isWhitespace(m_src.charAt(pos - 1))) {
        pos--;
      }
      else {
        return isExpressionExpectedAfter(pos);
      }
    }
    return true; // nothing before in the source or in the code embedded in the template
  }

  /**
   * @param end
   *          The position after the last relevant character.
   * @return {@code true} if the code before the given position must be followed by an expression, {@code false} if it is a
   *         complete value (e.g. a variable, a number or a function call).
   */
  private boolean isExpressionExpectedAfter(int end) {
    var last = m_src.charAt(end - 1);
    if (Character.isJavaIdentifierPart(last)) {
      return m_syntax.isKeywordBeforeExpression(wordBefore(end));
    }
    return switch (last) {
      case ')' -> isStatementExpectedAfter(end);
      case ']', '<' -> false; // '<' followed by a slash is a closing tag
      case '+', '-' -> end < 2 || m_src.charAt(end - 2) != last; // a++ and a-- are values
      case '!' -> !isNonNullAssertion(end - 1);
      default -> true; // operators, opening brackets, separators
    };
  }

  /**
   * @return The word ending at the given position. An empty {@link String} if there is none or if it is the name of a
   * property (e.g. {@code a.return}).
   */
  private String wordBefore(int end) {
    var start = end;
    while (start > 0 && Character.isJavaIdentifierPart(m_src.charAt(start - 1))) {
      start--;
    }
    var isProperty = start > 0 && m_src.charAt(start - 1) == '.';
    return isProperty ? "" : m_src.substring(start, end);
  }

  /**
   * Searches the opening parenthesis and checks the word before it:
   *
   * <pre>
   * if (a) /b/      statement expected
   * (a) / b         operator expected
   * f(a) / b        operator expected
   * </pre>
   *
   * @param end
   *     The position after the closing parenthesis.
   */
  private boolean isStatementExpectedAfter(int end) {
    var pos = openingParenthesis(end);
    while (pos > 0 && Character.isWhitespace(m_src.charAt(pos - 1))) {
      pos--;
    }
    return pos > 0 && m_syntax.isKeywordBeforeParentheses(wordBefore(pos));
  }

  /**
   * Searches backwards through the code. Parentheses in comments and literals are ignored.
   *
   * @param end
   *     The position after the closing parenthesis.
   * @return The position of the corresponding opening parenthesis or -1 if there is none.
   */
  private int openingParenthesis(int end) {
    var depth = 0; // number of closing parentheses whose opening parenthesis is not found yet
    var pos = end;
    for (var region = m_size - 1; region >= 0 && pos > m_unmatchedParenthesisEnd; region--) {
      var regionStart = m_starts[region];
      if (m_types[region] == RegionType.CODE) {
        while (pos > Math.max(regionStart, m_unmatchedParenthesisEnd)) {
          pos--;
          var c = m_src.charAt(pos);
          if (c == ')') {
            depth++;
          }
          else if (c == '(') {
            depth--;
            if (depth == 0) {
              return pos;
            }
          }
        }
      }
      pos = Math.min(pos, regionStart);
    }
    m_unmatchedParenthesisEnd = end;
    return -1;
  }

  /**
   * @return {@code true} if the exclamation mark at the given position directly follows a value (e.g. {@code a!} in
   * TypeScript), {@code false} if it is a negation.
   */
  private boolean isNonNullAssertion(int pos) {
    if (pos < 1) {
      return false;
    }
    var previous = m_src.charAt(pos - 1);
    return (Character.isJavaIdentifierPart(previous) || previous == ')' || previous == ']') && !isExpressionExpectedAfter(pos);
  }

  /**
   * Starts a new region, which implicitly ends the previous one. An empty previous region is replaced and a region of the
   * same type is continued.
   */
  private void startRegion(int pos, RegionType type) {
    if (m_size > 0 && m_starts[m_size - 1] == pos) {
      m_size--;
    }
    if (m_size > 0 && m_types[m_size - 1] == type) {
      return;
    }
    if (m_size == m_starts.length) {
      m_starts = Arrays.copyOf(m_starts, m_size * 2);
      m_types = Arrays.copyOf(m_types, m_size * 2);
    }
    m_starts[m_size] = pos;
    m_types[m_size++] = type;
  }
}
