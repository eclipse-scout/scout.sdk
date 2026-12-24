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
package org.eclipse.scout.sdk.core.typescript.model.api;

import static org.eclipse.scout.sdk.core.typescript.testing.spi.TestingNodeElementFactorySpi.newDataType;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.eclipse.scout.sdk.core.typescript.model.api.IDataType.DataTypeFlavor;
import org.eclipse.scout.sdk.core.typescript.model.api.internal.ES6ClassImplementor;
import org.eclipse.scout.sdk.core.typescript.model.api.internal.TypeOfImplementor;
import org.eclipse.scout.sdk.core.typescript.model.spi.DataTypeSpi;
import org.eclipse.scout.sdk.core.typescript.model.spi.ES6ClassSpi;
import org.eclipse.scout.sdk.core.typescript.model.spi.TypeOfSpi;
import org.eclipse.scout.sdk.core.typescript.testing.spi.TestingNodeElementFactorySpi;
import org.eclipse.scout.sdk.core.util.visitor.TreeVisitResult;
import org.junit.jupiter.api.Test;

public class DataTypeAssignableEvaluatorTest {

  private final TestingNodeElementFactorySpi m_factory = new TestingNodeElementFactorySpi();
  private final ES6ClassSpi m_base = newClass("Base", null);
  private final ES6ClassSpi m_a = newClass("A", m_base);
  private final ES6ClassSpi m_b = newClass("B", m_base);
  private final ES6ClassSpi m_other = newClass("Other", null);
  private final DataTypeSpi m_number = newDataType("number").spi();

  @Test
  public void testClass() {
    assertAssignable(m_base, m_a);
    assertNotAssignable(m_a, m_base);
    assertNotAssignable(m_base, m_other);
  }

  @Test
  public void testUnion() {
    assertAssignable(m_base, union(m_a, m_b));
    assertNotAssignable(m_base, union(m_a, m_other));
    assertAssignable(union(m_base, m_number), union(m_number, m_a));
    assertNotAssignable(union(m_a, m_number), union(m_a, m_b));
  }

  @Test
  public void testIntersection() {
    assertAssignable(m_base, intersection(m_a, m_other));
    assertAssignable(intersection(m_base, m_other), intersection(m_other, m_b));
    assertNotAssignable(intersection(m_base, m_other), intersection(m_a, m_b));
    assertNotAssignable(m_number, intersection(m_a, m_other));
  }

  @Test
  public void testTypeAlias() {
    assertAssignable(m_base, newAlias("AliasA", m_a));
    assertAssignable(m_base, newAlias("AliasAB", union(m_a, m_b)));
    assertAssignable(newAlias("Alias1", m_base), newAlias("Alias2", m_a));
    assertNotAssignable(m_base, newAlias("AliasOther", m_other));
    assertNotAssignable(m_base, newAlias("Unresolved"));
  }

  @Test
  public void testArray() {
    assertAssignable(array(m_base), array(union(m_a, m_b)));
    assertNotAssignable(array(m_base), m_a);
    assertNotAssignable(m_base, array(m_a));
  }

  @Test
  public void testArrayWithAliasAsComponent() {
    var row = newAlias("Row", array(m_a));
    var baseRow = newAlias("BaseRow", array(m_base));
    assertAssignable(array(array(m_base)), array(row));
    assertAssignable(array(baseRow), array(array(m_a)));
    assertAssignable(array(baseRow), array(row));
    assertNotAssignable(array(row), array(baseRow));
    assertNotAssignable(array(m_base), array(row));
    assertNotAssignable(array(array(m_other)), array(row));
    assertNotAssignable(array(m_base), array(array(m_a)));
  }

  @Test
  public void testTypeOf() {
    var typeOf = mock(TypeOfSpi.class);
    var api = new TypeOfImplementor(typeOf);
    when(typeOf.api()).thenReturn(api);
    when(typeOf.name()).thenReturn("typeof a");
    when(typeOf.flavor()).thenReturn(DataTypeFlavor.Single);
    when(typeOf.childTypes()).thenReturn(List.of(m_a));
    assertAssignable(m_base, typeOf);
    assertAssignable(typeOf, m_a);
    assertNotAssignable(m_other, typeOf);
  }

  @Test
  public void testPrimitive() {
    assertAssignable(m_number, newDataType("number").spi());
    assertNotAssignable(m_number, newDataType("string").spi());
    assertNotAssignable(newDataType("Class").spi(), newDataType("Class").spi());

    var constantValue = Optional.of(mock(IConstantValue.class));
    var constant = newDataType("number").spi();
    when(constant.constantValue()).thenReturn(constantValue);
    assertNotAssignable(m_number, constant); // type of the constant 'number'
  }

  @Test
  public void testRecursiveTypes() {
    // type R = R[] | A
    var first = newRecursiveAlias("R1", m_a);
    var second = newRecursiveAlias("R2", m_base);
    assertAssignable(second, first);
    assertNotAssignable(first, second);
  }

  @Test
  public void testSelfReferencingAlias() {
    // type S = S | A
    var alias = newAlias("S");
    var children = List.of(union(alias, m_a));
    when(alias.childTypes()).thenReturn(children);
    assertAssignable(alias, m_a);
    assertNotAssignable(alias, m_other);
    assertAssignable(m_base, alias);
    assertNotAssignable(m_other, alias);
  }

  @Test
  public void testVisitRecursiveType() {
    var recursive = newRecursiveAlias("R", m_a);
    var visited = new ArrayList<String>();
    var result = recursive.api().visit((type, level, index) -> {
      visited.add(type.name());
      return visited.size() > 100 ? TreeVisitResult.TERMINATE : TreeVisitResult.CONTINUE;
    });
    assertEquals(TreeVisitResult.CONTINUE, result);
    assertEquals(List.of("R", "R[] | A", "R[]", "A", "R"), visited);
  }

  @Test
  public void testSuperClassWithTypeArguments() {
    var child = newClass("Child", m_factory.createClassWithTypeArgumentsDataType(m_base, List.of(m_other)));
    assertTrue(child.api().isInstanceOf(m_base.api()));
    assertFalse(child.api().isInstanceOf(m_other.api()));
    assertAssignable(m_base, child);

    var nested = m_factory.createClassWithTypeArgumentsDataType(m_factory.createClassWithTypeArgumentsDataType(m_base, List.of(m_a)), List.of(m_other));
    assertSame(m_base, nested.withoutTypeArguments());
    assertTrue(nested.api().isInstanceOf(m_base.api()));
  }

  private DataTypeSpi newRecursiveAlias(String name, DataTypeSpi leaf) {
    var alias = newAlias(name);
    var children = List.of(union(array(alias), leaf));
    when(alias.childTypes()).thenReturn(children);
    return alias;
  }

  private DataTypeSpi union(DataTypeSpi... types) {
    return m_factory.createUnionDataType(List.of(types));
  }

  private DataTypeSpi intersection(DataTypeSpi... types) {
    return m_factory.createIntersectionDataType(List.of(types));
  }

  private DataTypeSpi array(DataTypeSpi type) {
    return m_factory.createArrayDataType(type, 1);
  }

  private ES6ClassSpi newAlias(String name, DataTypeSpi... aliased) {
    var alias = newClass(name, null);
    when(alias.isTypeAlias()).thenReturn(true);
    when(alias.childTypes()).thenReturn(List.of(aliased));
    return alias;
  }

  private ES6ClassSpi newClass(String name, ES6ClassSpi superClass) {
    var spi = mock(ES6ClassSpi.class);
    var api = new ES6ClassImplementor(spi);
    var module = m_factory.containingModule();
    when(spi.api()).thenReturn(api);
    when(spi.name()).thenReturn(name);
    when(spi.flavor()).thenReturn(DataTypeFlavor.Single);
    when(spi.withoutTypeArguments()).thenReturn(spi);
    when(spi.containingModule()).thenReturn(module);
    when(spi.superClass()).thenReturn(Optional.ofNullable(superClass));
    when(spi.superInterfaces()).thenAnswer(invocation -> Stream.empty());
    return spi;
  }

  private static void assertAssignable(DataTypeSpi base, DataTypeSpi child) {
    assertTrue(base.api().isAssignableFrom(child.api()), () -> child.name() + " must be assignable to " + base.name());
  }

  private static void assertNotAssignable(DataTypeSpi base, DataTypeSpi child) {
    assertFalse(base.api().isAssignableFrom(child.api()), () -> child.name() + " must not be assignable to " + base.name());
  }
}
