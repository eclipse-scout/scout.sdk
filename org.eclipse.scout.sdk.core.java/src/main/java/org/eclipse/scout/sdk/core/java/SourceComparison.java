/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.java;

import java.nio.file.Path;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

import org.eclipse.scout.sdk.core.util.SourceRegions;
import org.eclipse.scout.sdk.core.util.SourceSyntax;
import org.eclipse.scout.sdk.core.util.Strings;

/**
 * Compares the contents of files ignoring irrelevant differences. For Java sources these are the ones described in
 * {@link #hasSameJavaCode(CharSequence, CharSequence)}, for all other files only the type of the line separators.
 */
@SuppressWarnings("HardcodedLineSeparator")
public final class SourceComparison {

  private static final Pattern IMPORT_PATTERN = Pattern.compile("(?<![\\w$.])" + JavaTypes.IMPORT + "\\s[^;]*;");

  private SourceComparison() {
  }

  /**
   * Checks if two Java sources have the same code.
   * <p>
   * The following differences are ignored:
   * <ul>
   * <li>Whitespace in code and comments that is not required to separate words or operators, e.g. indentation, blank
   * lines and line breaks ({@code a=1} equals {@code a = 1}).</li>
   * <li>The order and position of the imports and duplicate imports.</li>
   * <li>The type of the line separators, also within text blocks.</li>
   * </ul>
   * All other differences are relevant, in particular:
   * <ul>
   * <li>The text of comments.</li>
   * <li>Whitespace separating two words ({@code foo bar}) or two equal plus or minus signs ({@code a++ + b}).</li>
   * <li>Whitespace in string and character literals and in text blocks, including the indentation of text blocks.</li>
   * <li>The line break at the end of a {@code //} comment because it decides if the following code belongs to the
   * comment.</li>
   * <li>Added or removed imports, even if they are unused.</li>
   * <li>The order of members, modifiers and annotations.</li>
   * </ul>
   *
   * @param a
   *     The first Java source. Must not be {@code null}.
   * @param b
   *     The second Java source. Must not be {@code null}.
   * @return {@code true} if there are no relevant differences.
   */
  public static boolean hasSameJavaCode(CharSequence a, CharSequence b) {
    return Strings.equals(a, b) || normalizeJavaSource(a).equals(normalizeJavaSource(b));
  }

  /**
   * Checks if two contents of a file are the same.
   * Java files are compared as described in {@link #hasSameJavaCode(CharSequence, CharSequence)}.
   * The contents of all other files must be equal except for the type of the line separators.
   *
   * @param file
   *     The file the contents belong to. Only its name is used. Must not be {@code null}.
   * @param a
   *     The first content. Must not be {@code null}.
   * @param b
   *     The second content. Must not be {@code null}.
   * @return {@code true} if there are no relevant differences.
   */
  public static boolean hasSameContent(Path file, CharSequence a, CharSequence b) {
    return Strings.equals(a, b) || normalizeContent(file, a).equals(normalizeContent(file, b));
  }

  /**
   * @return A hash that is the same for all contents of the file for which {@link #hasSameContent(Path, CharSequence, CharSequence)} is {@code true}.
   */
  public static int contentHash(Path file, CharSequence content) {
    return normalizeContent(file, content).hashCode();
  }

  private static Object normalizeContent(Path file, CharSequence content) {
    return file.toString().endsWith(JavaTypes.JAVA_FILE_SUFFIX) ? normalizeJavaSource(content) : Strings.normalizeNewLines(content);
  }

  private static NormalizedSource normalizeJavaSource(CharSequence content) {
    var source = Strings.normalizeNewLines(content);
    var regions = SourceRegions.parse(source, SourceSyntax.JAVA);
    var imports = new HashSet<String>();
    var code = new StringBuilder(source.length());
    var pos = 0;
    while (pos < source.length()) {
      var end = regions.endAt(pos);
      var text = source.substring(pos, end);
      switch (regions.typeAt(pos)) {
        case CODE -> code.append(Strings.removeWhitespaceExceptBetweenWords(removeImports(text, imports)));
        case LINE_COMMENT -> code.append(Strings.removeWhitespaceExceptBetweenWords(text)).append('\n'); // the following code does not belong to the comment
        case BLOCK_COMMENT -> code.append(Strings.removeWhitespaceExceptBetweenWords(text));
        default -> code.append(text);
      }
      pos = end;
    }
    return new NormalizedSource(imports, code.toString());
  }

  /**
   * @param removedImports
   *     The imports removed are added to this {@link Collection}.
   */
  private static String removeImports(CharSequence code, Collection<String> removedImports) {
    return IMPORT_PATTERN.matcher(code).replaceAll(match -> {
      removedImports.add(Strings.removeWhitespaceExceptBetweenWords(match.group()));
      return " ";
    });
  }

  private record NormalizedSource(Set<String> imports, String code) {
  }
}
