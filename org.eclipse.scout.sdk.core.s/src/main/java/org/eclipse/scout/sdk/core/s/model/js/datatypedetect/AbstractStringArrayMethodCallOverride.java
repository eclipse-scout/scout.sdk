/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.s.model.js.datatypedetect;

import static java.util.function.Function.identity;
import static java.util.stream.Collectors.toMap;
import static java.util.stream.Collectors.toUnmodifiableMap;

import java.util.Map;
import java.util.Map.Entry;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.eclipse.scout.sdk.core.s.model.js.prop.ScoutJsProperty;
import org.eclipse.scout.sdk.core.s.model.js.prop.ScoutJsPropertySubType;
import org.eclipse.scout.sdk.core.s.model.js.prop.ScoutJsPropertyType;
import org.eclipse.scout.sdk.core.typescript.TypeScriptTypes;
import org.eclipse.scout.sdk.core.typescript.model.api.IDataType;
import org.eclipse.scout.sdk.core.typescript.model.api.INodeElement;
import org.eclipse.scout.sdk.core.util.SourceRange;
import org.eclipse.scout.sdk.core.util.Strings;

/**
 * Data type override base class for detection using string array arguments to a function call.<br>
 * Example declaring three boolean properties using a string array method call (the string array holds the properties):
 * 
 * <pre>
 *   this._addBooleanProperties(['isFirst', 'isSecond', 'isThird']);
 * </pre>
 */
public abstract class AbstractStringArrayMethodCallOverride implements IPropertyDataTypeOverride {

  protected static final String PROPERTY_TYPE_METHOD_REGEX_PREFIX = "this\\.";
  protected static final String PROPERTY_TYPE_METHOD_REGEX_SUFFIX = "\\(\\[?([^])]+)";
  protected static final Pattern REGEX_COMMA = Pattern.compile(",");

  private final Map<String /* propertyName */, Boolean /* used */> m_overrides;
  private final ScoutJsPropertySubType m_subType;

  protected AbstractStringArrayMethodCallOverride(Stream<String> names) {
    this(names, ScoutJsPropertySubType.NOTHING);
  }

  protected AbstractStringArrayMethodCallOverride(Stream<String> names, ScoutJsPropertySubType subType) {
    m_overrides = names.collect(toMap(identity(), s -> Boolean.FALSE, (a, b) -> Boolean.FALSE));
    m_subType = subType;
  }

  @Override
  public Optional<ScoutJsPropertyType> getOverrideFor(ScoutJsProperty property) {
    var field = property.field();
    var fieldName = field.name();
    if (m_overrides.containsKey(fieldName)) {
      markUsed(fieldName);
      return Optional.ofNullable(createPropertyType(field.dataType().map(IDataType::arrayDimension).orElse(0), property));
    }
    return Optional.empty();
  }

  @Override
  public void markUsed(String propertyName) {
    m_overrides.computeIfPresent(propertyName, (k, v) -> Boolean.TRUE);
  }

  protected ScoutJsPropertyType createPropertyType(int arrayDimension, ScoutJsProperty property) {
    var detectedOverride = getOverrideType();
    var dataType = detectedOverride.createArrayType(arrayDimension);
    return new ScoutJsPropertyType(dataType, m_subType, property);
  }

  protected abstract IDataType getOverrideType();

  @Override
  public Map<String, IDataType> unused() {
    return m_overrides.entrySet().stream()
        .filter(e -> !e.getValue())
        .collect(toUnmodifiableMap(Entry::getKey, e -> getOverrideType()));
  }

  protected static Stream<String> parseMethodCallWithStringArguments(INodeElement function, Pattern propertyTypePattern) {
    return function.source()
        .map(SourceRange::asCharSequence)
        .map(source -> parseMethodCallWithStringArguments(source, propertyTypePattern))
        .orElse(Stream.empty());
  }

  protected static Stream<String> parseMethodCallWithStringArguments(CharSequence source, Pattern propertyTypePattern) {
    return propertyTypePattern.matcher(source).results()
        .map(result -> result.group(1))
        .flatMap(AbstractStringArrayMethodCallOverride::splitPropertyNames);
  }

  protected static Stream<String> splitPropertyNames(CharSequence propertyNames) {
    return REGEX_COMMA.splitAsStream(propertyNames)
        .map(Strings::trim)
        .map(TypeScriptTypes::fromStringLiteral)
        .map(Strings::trim)
        .filter(s -> !s.isEmpty())
        .map(Object::toString);
  }
}
