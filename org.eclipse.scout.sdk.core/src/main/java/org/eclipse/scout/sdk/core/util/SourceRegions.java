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

import java.util.Arrays;

/**
 * Knows for each position of a source if it is code, a comment or a literal. The source is parsed once on creation.
 * Instances are immutable and do not keep a reference to the source.
 */
public final class SourceRegions {

  /**
   * Delimiters belong to the comment or literal they delimit. The line terminator after a {@link #LINE_COMMENT} is {@link #CODE}.
   */
  public enum RegionType {
    CODE,
    /**
     * Ends at the end of the line.
     */
    LINE_COMMENT,
    BLOCK_COMMENT,
    /**
     * String, char and template literals. Expressions within templates are {@link #CODE}.
     */
    STRING,
    REGEX;

    boolean isComment() {
      return this == LINE_COMMENT || this == BLOCK_COMMENT;
    }
  }

  private final int[] m_starts;
  private final RegionType[] m_types;
  private final int m_length;

  SourceRegions(int[] starts, RegionType[] types, int length) {
    m_starts = starts;
    m_types = types;
    m_length = length;
  }

  /**
   * @param src
   *          The source to parse. Must not be {@code null}.
   * @param syntax
   *          The {@link SourceSyntax} of the source. Must not be {@code null}.
   */
  public static SourceRegions parse(CharSequence src, SourceSyntax syntax) {
    return new SourceRegionParser(Ensure.notNull(src).toString(), Ensure.notNull(syntax)).parse();
  }

  /**
   * @return The {@link RegionType} at the given position. Positions outside the source belong to the nearest region.
   */
  public RegionType typeAt(int pos) {
    return m_types[indexAt(pos)];
  }

  /**
   * @return The position after the last character of the region at the given position.
   */
  public int endAt(int pos) {
    var next = indexAt(pos) + 1;
    return next < m_starts.length ? m_starts[next] : m_length;
  }

  private int indexAt(int pos) {
    var index = Arrays.binarySearch(m_starts, pos);
    if (index >= 0) {
      return index;
    }
    // no region starts at pos: binarySearch returns (-insertionPoint - 1), where insertionPoint is the index of the first region starting after pos
    var insertionPoint = -index - 1;
    return Math.max(0, insertionPoint - 1); // the region before contains pos
  }

  public boolean isInCode(int pos) {
    return typeAt(pos) == RegionType.CODE;
  }

  public boolean isInString(int pos) {
    return typeAt(pos) == RegionType.STRING;
  }

  /**
   * @return {@code true} if the position is in a line or block comment.
   */
  public boolean isInComment(int pos) {
    return typeAt(pos).isComment();
  }
}
