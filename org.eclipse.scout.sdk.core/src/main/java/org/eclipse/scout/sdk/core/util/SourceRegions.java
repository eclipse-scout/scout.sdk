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
   * Delimiters belong to the comment or literal they delimit. Line terminators after a line comment are {@link #CODE}.
   */
  public enum RegionType {
    CODE,
    COMMENT,
    /**
     * String, char and template literals. Expressions within templates are {@link #CODE}.
     */
    STRING,
    REGEX
  }

  private final int[] m_starts;
  private final RegionType[] m_types;

  SourceRegions(int[] starts, RegionType[] types) {
    m_starts = starts;
    m_types = types;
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
    var index = Arrays.binarySearch(m_starts, pos);
    if (index < 0) {
      // no region starts at pos: binarySearch returns (-insertionPoint - 1), where insertionPoint is the index of the first region starting after pos
      var insertionPoint = -index - 1;
      index = Math.max(0, insertionPoint - 1); // the region before contains pos
    }
    return m_types[index];
  }

  public boolean isInCode(int pos) {
    return typeAt(pos) == RegionType.CODE;
  }

  public boolean isInString(int pos) {
    return typeAt(pos) == RegionType.STRING;
  }

  public boolean isInComment(int pos) {
    return typeAt(pos) == RegionType.COMMENT;
  }
}
