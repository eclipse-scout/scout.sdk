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

import java.util.HexFormat;
import java.util.Objects;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.eclipse.scout.sdk.core.typescript.model.api.IDataType.DataTypeFlavor;
import org.eclipse.scout.sdk.core.util.Strings;

public final class TypeScriptTypes {

  public static final String _string = "string";
  public static final String _number = "number";
  public static final String _bigint = "bigint";
  public static final String _boolean = "boolean";
  public static final String _undefined = "undefined";
  public static final String _symbol = "symbol";
  public static final String _null = "null";
  public static final String _object = "object";
  public static final String _any = "any";
  public static final String _unknown = "unknown";

  private static final Pattern STRING_ESCAPE_PATTERN = Pattern.compile("\\\\(?:u\\{([0-9a-fA-F]{1,6})}|u([0-9a-fA-F]{4})|x([0-9a-fA-F]{2})|(\\r\\n|[\\s\\S]))");

  private TypeScriptTypes() {
  }

  /**
   * Checks if the given type name is a JavaScript primitive type.
   * 
   * @param type
   *          The type to check or {@code null}.
   * @return {@code true} if type is string, number, bigint, boolean, undefined, symbol or "null". {@code false} if the
   *         type is {@code null} or none of the mentioned primitives.
   */
  public static boolean isPrimitive(CharSequence type) {
    if (type == null) {
      return false;
    }
    return switch (type.toString()) {
      case _string, _number, _bigint, _boolean, _undefined, _symbol, _null -> true;
      default -> false;
    };
  }

  /**
   * @return {@code true} if a component with given flavor must be surrounded with parentheses when it is part of a type
   * with the given parent flavor.
   */
  public static boolean requiresParentheses(DataTypeFlavor parentFlavor, DataTypeFlavor componentFlavor) {
    return switch (parentFlavor) {
      case Array -> componentFlavor == DataTypeFlavor.Union || componentFlavor == DataTypeFlavor.Intersection;
      case Union -> componentFlavor == DataTypeFlavor.Intersection;
      case Intersection -> componentFlavor == DataTypeFlavor.Union;
      case Single -> false;
    };
  }

  /**
   * Converts the given JavaScript or TypeScript string literal to the string it represents. Surrounding quotes are
   * removed and escape sequences are resolved. Invalid escape sequences are kept.<br>
   * This is the inverse function of {@link #toStringLiteral(CharSequence)}.
   * <p>
   * Example: {@code 'it\'s'} is converted to {@code it's}.
   *
   * @param literal
   *     The literal with optional leading and ending quotes (single, double or backtick) or {@code null}.
   * @return the un-escaped string or {@code null} if the input is {@code null}.
   */
  public static CharSequence fromStringLiteral(CharSequence literal) {
    if (literal == null) {
      return null;
    }
    return STRING_ESCAPE_PATTERN.matcher(Strings.withoutQuotes(literal))
        .replaceAll(match -> Matcher.quoteReplacement(unescape(match)));
  }

  @SuppressWarnings("HardcodedLineSeparator")
  private static String unescape(MatchResult match) {
    var character = match.group(4);
    if (character == null) {
      return unescapeCodePoint(match);
    }
    return switch (character) {
      case "b" -> "\b";
      case "t" -> "\t";
      case "n" -> "\n";
      case "f" -> "\f";
      case "r" -> "\r";
      case "v" -> Character.toString(0x0B);
      case "0" -> "\0";
      case "u", "x" -> match.group(); // invalid escape sequence
      case "\r\n", "\n", "\r" -> ""; // line continuation
      default -> character;
    };
  }

  private static String unescapeCodePoint(MatchResult match) {
    var codePoint = Stream.of(match.group(1), match.group(2), match.group(3)) // only the group of the matching notation is set
        .filter(Objects::nonNull)
        .mapToInt(HexFormat::fromHexDigits)
        .findFirst()
        .orElseThrow();
    return Character.isValidCodePoint(codePoint) ? Character.toString(codePoint) : match.group();
  }

  /**
   * Converts the given {@link CharSequence} into a string literal with leading and ending single quotes including
   * escaping of the given string content.<br>
   * This is the inverse function of {@link #fromStringLiteral(CharSequence)}.
   * <p>
   * Example: {@code it's} is converted to {@code 'it\'s'}.
   *
   * @param s
   *     the string to convert or {@code null}.
   * @return the literal string ready to be directly inserted into JavaScript or TypeScript source or {@code null} if the
   * input string is {@code null}.
   */
  @SuppressWarnings("HardcodedLineSeparator")
  public static CharSequence toStringLiteral(CharSequence s) {
    if (s == null) {
      return null;
    }
    var result = new StringBuilder(s.length() + 2).append('\'');
    for (var i = 0; i < s.length(); i++) {
      var ch = s.charAt(i);
      switch (ch) {
        case '\b' -> result.append("\\b");
        case '\t' -> result.append("\\t");
        case '\n' -> result.append("\\n");
        case '\f' -> result.append("\\f");
        case '\r' -> result.append("\\r");
        case '\\', '\'' -> result.append('\\').append(ch);
        default -> {
          if (isPrintable(ch)) {
            result.append(ch);
          }
          else {
            result.append("\\u").append(HexFormat.of().withUpperCase().toHexDigits(ch));
          }
        }
      }
    }
    return result.append('\'');
  }

  private static boolean isPrintable(char c) {
    return switch (Character.getType(c)) {
      case Character.UNASSIGNED, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR,
           Character.CONTROL, Character.FORMAT, Character.PRIVATE_USE, Character.SURROGATE -> false;
      default -> true;
    };
  }
}
