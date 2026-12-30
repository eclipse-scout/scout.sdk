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

import static java.util.Comparator.comparingInt;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.eclipse.scout.sdk.core.util.SourceRegions.RegionType;

/**
 * Describes the comments and literals of a language. New languages are described using the {@link #builder()}.
 *
 * @see SourceRegions
 */
public final class SourceSyntax {

  /**
   * Quotes and backslashes written as Unicode escapes are not recognized as such.
   */
  public static final SourceSyntax JAVA = builder()
      .lineComment("//")
      .blockComment("/*", "*/")
      .string("\"")
      .string("'")
      .multiLineString("\"\"\"")
      .build();

  /**
   * JavaScript and TypeScript. JSX is not supported.
   */
  public static final SourceSyntax JAVASCRIPT = builder()
      .lineComment("//")
      .lineComment("#!")
      .blockComment("/*", "*/")
      .string("\"")
      .string("'")
      .template("`", "${", '{', '}')
      .regexLiterals("return", "typeof", "case", "do", "else", "in", "of", "instanceof", "new", "delete", "void", "throw", "yield", "await", "default", "extends")
      .keywordsBeforeParentheses("if", "while", "for", "with")
      .build();

  /**
   * Starts and ends a regular expression literal.
   */
  static final char REGEX_DELIMITER = '/';

  record Block(RegionType type, String start, String end, char escape, boolean multiLine, Interpolation interpolation) {
  }

  record Interpolation(String start, char open, char close) {
  }

  private final Block[][] m_blocksByFirstChar;
  private final boolean m_regexLiterals;
  private final Set<String> m_keywordsBeforeExpression;
  private final Set<String> m_keywordsBeforeParentheses;

  private SourceSyntax(Collection<Block> blocks, boolean regexLiterals, Set<String> keywordsBeforeExpression, Set<String> keywordsBeforeParentheses) {
    var maxChar = blocks.stream().mapToInt(b -> b.start().charAt(0)).max().orElse(0);
    m_regexLiterals = regexLiterals;
    m_keywordsBeforeExpression = keywordsBeforeExpression;
    m_keywordsBeforeParentheses = keywordsBeforeParentheses;
    m_blocksByFirstChar = new Block[Math.max(maxChar, REGEX_DELIMITER) + 1][];
    for (var i = 0; i < m_blocksByFirstChar.length; i++) {
      var first = i;
      var candidates = blocks.stream()
          .filter(b -> b.start().charAt(0) == first)
          .sorted(comparingInt((Block b) -> b.start().length()).reversed())
          .toArray(Block[]::new);
      m_blocksByFirstChar[i] = candidates.length > 0 ? candidates : null;
    }
    if (regexLiterals && m_blocksByFirstChar[REGEX_DELIMITER] == null) {
      m_blocksByFirstChar[REGEX_DELIMITER] = new Block[0]; // no block, but the parser must check for a regular expression
    }
  }

  public static Builder builder() {
    return new Builder();
  }

  /**
   * @return {@code true} if a comment or literal might start with the character given.
   */
  boolean isBlockStart(char c) {
    return c < m_blocksByFirstChar.length && m_blocksByFirstChar[c] != null;
  }

  /**
   * @return The block starting at the given position or {@code null}. If several match, the one with the longest start.
   */
  Block blockAt(String src, int pos) {
    //noinspection Convert2streamapi
    for (var block : m_blocksByFirstChar[src.charAt(pos)]) {
      if (src.startsWith(block.start(), pos)) {
        return block;
      }
    }
    return null;
  }

  boolean hasRegexLiterals() {
    return m_regexLiterals;
  }

  /**
   * @return {@code true} if the word given is a keyword that is followed by an expression.
   */
  boolean isKeywordBeforeExpression(String word) {
    return m_keywordsBeforeExpression.contains(word);
  }

  /**
   * @return {@code true} if the word given is a keyword that is followed by parentheses and a statement.
   */
  boolean isKeywordBeforeParentheses(String word) {
    return m_keywordsBeforeParentheses.contains(word);
  }

  public static final class Builder {
    private final Collection<Block> m_blocks = new ArrayList<>();
    private boolean m_regexLiterals;
    private Set<String> m_keywordsBeforeExpression = Set.of();
    private Set<String> m_keywordsBeforeParentheses = Set.of();

    /**
     * A comment that ends at the end of the line.
     */
    public Builder lineComment(String start) {
      return add(new Block(RegionType.LINE_COMMENT, start, null, '\0', false, null));
    }

    public Builder blockComment(String start, String end) {
      return add(new Block(RegionType.BLOCK_COMMENT, start, end, '\0', true, null));
    }

    /**
     * A string with backslash escapes that ends at the end of the line at the latest.
     */
    public Builder string(String delimiter) {
      return add(new Block(RegionType.STRING, delimiter, delimiter, '\\', false, null));
    }

    /**
     * A string with backslash escapes that may span several lines.
     */
    public Builder multiLineString(String delimiter) {
      return add(new Block(RegionType.STRING, delimiter, delimiter, '\\', true, null));
    }

    /**
     * A multi line string that may contain code. The code ends at the first unbalanced close character.
     */
    public Builder template(String delimiter, String codeStart, char open, char close) {
      return add(new Block(RegionType.STRING, delimiter, delimiter, '\\', true, new Interpolation(codeStart, open, close)));
    }

    /**
     * Enables regular expression literals delimited by slashes. A slash following a closing parenthesis is a
     * division unless a keyword precedes the parentheses (see {@link #keywordsBeforeParentheses(String...)}).
     *
     * @param keywordsBeforeExpression
     *          Keywords that are followed by an expression. A slash after any other word is a division.
     */
    public Builder regexLiterals(String... keywordsBeforeExpression) {
      m_regexLiterals = true;
      m_keywordsBeforeExpression = Set.of(keywordsBeforeExpression);
      return this;
    }

    /**
     * @param keywords
     *     Keywords that are followed by parentheses and a statement (e.g. {@code if (...)}). A slash after these
     *     parentheses starts a regular expression.
     */
    public Builder keywordsBeforeParentheses(String... keywords) {
      m_keywordsBeforeParentheses = Set.of(keywords);
      return this;
    }

    private Builder add(Block block) {
      Ensure.notBlank(block.start());
      m_blocks.add(block);
      return this;
    }

    public SourceSyntax build() {
      return new SourceSyntax(List.copyOf(m_blocks), m_regexLiterals, m_keywordsBeforeExpression, m_keywordsBeforeParentheses);
    }
  }
}
