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
package org.eclipse.scout.sdk.core.typescript.model.spi;

import static java.util.Arrays.asList;
import static org.eclipse.scout.sdk.core.typescript.testing.spi.TestingNodeElementFactorySpi.newDataType;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.eclipse.scout.sdk.core.typescript.model.api.IConstantValue;
import org.eclipse.scout.sdk.core.typescript.model.api.IDataType.DataTypeFlavor;
import org.eclipse.scout.sdk.core.typescript.testing.spi.TestingNodeElementFactorySpi;
import org.junit.jupiter.api.Test;

public class AbstractNodeElementFactorySpiTest {

  private final TestingNodeElementFactorySpi m_factory = new TestingNodeElementFactorySpi();
  private final DataTypeSpi m_number = newDataType("number").spi();
  private final DataTypeSpi m_string = newDataType("string").spi();

  @Test
  public void testUnionAndIntersectionWithNull() {
    assertEquals("number | string", m_factory.createUnionDataType(asList(m_number, null, m_string)).name());
    assertEquals("number & string", m_factory.createIntersectionDataType(asList(m_number, null, m_string)).name());
    assertSame(m_number, m_factory.createUnionDataType(asList(null, m_number)));
    assertNull(m_factory.createUnionDataType(asList(null, null)));
    assertNull(m_factory.createUnionDataType(List.of()));
    assertNull(m_factory.createUnionDataType(null));
  }

  @Test
  public void testUnionWithDuplicates() {
    assertSame(m_number, m_factory.createUnionDataType(List.of(m_number, m_number)));

    var array = m_factory.createArrayDataType(m_factory.createUnionDataType(List.of(m_number, m_number)), 1);
    assertEquals("number[]", array.name());
    assertSame(m_factory.createArrayDataType(m_number, 1), array);
  }

  @Test
  public void testNestedUnion() {
    var union = m_factory.createUnionDataType(List.of(m_number, m_string));
    assertSame(union, m_factory.createUnionDataType(List.of(union, m_number)));
    assertEquals(DataTypeFlavor.Union, union.flavor());
  }

  @Test
  public void testSyntheticFieldsWithDifferentDataType() {
    var declaringClass = mock(ES6ClassSpi.class);
    var numberField = m_factory.createSyntheticField("name", m_number, declaringClass);
    var stringField = m_factory.createSyntheticField("name", m_string, declaringClass);
    assertSame(m_number, numberField.dataType());
    assertSame(m_string, stringField.dataType());
    assertSame(numberField, m_factory.createSyntheticField("name", m_number, declaringClass));
  }

  @Test
  public void testApiWithNullInput() {
    assertNull(m_factory.api().createConstantValueDataType(null));
    assertNull(m_factory.api().createArrayDataType(null, 0));
    assertNull(m_factory.api().createUnionDataType(null));
    assertNull(m_factory.api().createIntersectionDataType(asList(null, null)));
  }

  @Test
  public void testNameOfArrayConstant() {
    var one = newConstantValue(BigDecimal.ONE);
    var text = newConstantValue("a");
    var unknown = newConstantValue(null);
    assertEquals("[1, a, ]", m_factory.createConstantValueDataType(newConstantValue(new IConstantValue[]{one, text, unknown})).name());
  }

  private static IConstantValue newConstantValue(Object value) {
    var result = mock(IConstantValue.class);
    when(result.value()).thenAnswer(invocation -> Optional.ofNullable(value));
    return result;
  }
}
