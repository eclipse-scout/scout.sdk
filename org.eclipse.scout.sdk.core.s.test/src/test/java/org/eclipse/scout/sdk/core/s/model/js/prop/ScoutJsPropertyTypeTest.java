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
package org.eclipse.scout.sdk.core.s.model.js.prop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.eclipse.scout.sdk.core.s.model.js.ScoutJsModel;
import org.eclipse.scout.sdk.core.s.model.js.objects.IScoutJsObject;
import org.eclipse.scout.sdk.core.s.model.js.objects.ScoutJsObjectQuery;
import org.eclipse.scout.sdk.core.typescript.model.api.IDataType.DataTypeFlavor;
import org.eclipse.scout.sdk.core.typescript.model.api.IES6Class;
import org.eclipse.scout.sdk.core.typescript.model.api.internal.ES6ClassImplementor;
import org.eclipse.scout.sdk.core.typescript.model.spi.DataTypeSpi;
import org.eclipse.scout.sdk.core.typescript.model.spi.ES6ClassSpi;
import org.eclipse.scout.sdk.core.typescript.testing.spi.TestingNodeElementFactorySpi;
import org.junit.jupiter.api.Test;

public class ScoutJsPropertyTypeTest {

  private final TestingNodeElementFactorySpi m_factory = new TestingNodeElementFactorySpi();
  private final Map<IES6Class, IScoutJsObject> m_objects = new HashMap<>();
  private final ES6ClassSpi m_node = newClass("Node", "id", "text");
  private final ES6ClassSpi m_other = newClass("Other", "id", "color");

  @Test
  public void testPossiblePropertiesOfComposites() {
    assertPossibleProperties(m_factory.createUnionDataType(List.of(m_node, m_other)), "id", "text", "color");
    assertPossibleProperties(intersection(m_node, m_other), "id");
    assertPossibleProperties(intersection(m_node, m_factory.getOrCreateDataTypeSpi("string")));
  }

  @Test
  public void testPossiblePropertiesOfRecursiveIntersection() {
    // type Tree = Node & Tree[]
    var tree = newClass("Tree");
    alias(tree, intersection(m_node, array(tree)));
    assertPossibleProperties(tree, "id", "text");

    // type Tree2 = Node & (Other | Tree2[])
    var tree2 = newClass("Tree2");
    alias(tree2, intersection(m_node, m_factory.createUnionDataType(List.of(m_other, array(tree2)))));
    assertPossibleProperties(tree2, "id");
  }

  private void assertPossibleProperties(DataTypeSpi type, String... expectedNames) {
    var model = mock(ScoutJsModel.class);
    when(model.findScoutObjects()).thenAnswer(invocation -> newObjectQuery());
    assertEquals(Set.of(expectedNames), ScoutJsPropertyType.collectPossibleProperties(type.api(), model).keySet());
  }

  private ScoutJsObjectQuery newObjectQuery() {
    var query = mock(ScoutJsObjectQuery.class, RETURNS_SELF);
    when(query.withDeclaringClass(any())).thenAnswer(invocation -> {
      var object = Optional.ofNullable(m_objects.get(invocation.<IES6Class> getArgument(0)));
      when(query.first()).thenReturn(object);
      return query;
    });
    return query;
  }

  private DataTypeSpi intersection(DataTypeSpi... types) {
    return m_factory.createIntersectionDataType(List.of(types));
  }

  private DataTypeSpi array(DataTypeSpi type) {
    return m_factory.createArrayDataType(type, 1);
  }

  private static void alias(ES6ClassSpi alias, DataTypeSpi aliasedType) {
    when(alias.isTypeAlias()).thenReturn(true);
    when(alias.childTypes()).thenReturn(List.of(aliasedType));
  }

  private ES6ClassSpi newClass(String name, String... propertyNames) {
    var spi = mock(ES6ClassSpi.class);
    var api = new ES6ClassImplementor(spi);
    var module = m_factory.containingModule();
    when(spi.api()).thenReturn(api);
    when(spi.name()).thenReturn(name);
    when(spi.flavor()).thenReturn(DataTypeFlavor.Single);
    when(spi.withoutTypeArguments()).thenReturn(spi);
    when(spi.containingModule()).thenReturn(module);
    m_objects.put(api, newObject(propertyNames));
    return spi;
  }

  private static IScoutJsObject newObject(String... propertyNames) {
    var object = mock(IScoutJsObject.class);
    var properties = Arrays.stream(propertyNames).map(name -> newProperty(object, name)).toList();
    var query = mock(ScoutJsPropertyQuery.class, RETURNS_SELF);
    when(query.stream()).thenAnswer(invocation -> properties.stream());
    when(object.findProperties()).thenReturn(query);
    return object;
  }

  private static ScoutJsProperty newProperty(IScoutJsObject object, String name) {
    var property = mock(ScoutJsProperty.class);
    var type = new ScoutJsPropertyType(null, property);
    when(property.name()).thenReturn(name);
    when(property.scoutJsObject()).thenReturn(object);
    when(property.type()).thenReturn(type);
    return property;
  }
}
