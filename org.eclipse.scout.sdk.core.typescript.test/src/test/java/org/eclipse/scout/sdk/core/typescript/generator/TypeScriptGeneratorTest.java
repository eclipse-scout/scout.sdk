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
package org.eclipse.scout.sdk.core.typescript.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.stream.Stream;

import org.eclipse.scout.sdk.core.typescript.builder.TypeScriptBuilderContext;
import org.eclipse.scout.sdk.core.typescript.generator.field.FieldGenerator;
import org.eclipse.scout.sdk.core.typescript.generator.field.IFieldGenerator;
import org.eclipse.scout.sdk.core.typescript.generator.type.CompositeTypeGenerator;
import org.eclipse.scout.sdk.core.typescript.generator.type.ICompositeTypeGenerator;
import org.eclipse.scout.sdk.core.typescript.generator.type.SortedNodeElementEntry;
import org.eclipse.scout.sdk.core.typescript.generator.type.TypeAliasGenerator;
import org.eclipse.scout.sdk.core.typescript.generator.type.TypeGenerator;
import org.eclipse.scout.sdk.core.typescript.model.api.IDataType.DataTypeFlavor;
import org.eclipse.scout.sdk.core.typescript.model.api.Modifier;
import org.eclipse.scout.sdk.core.typescript.testing.spi.TestingNodeElementFactorySpi;
import org.junit.jupiter.api.Test;

public class TypeScriptGeneratorTest {

  @Test
  public void testModifierOrder() {
    assertModifiers("export declare abstract", Modifier.ABSTRACT, Modifier.DECLARE, Modifier.EXPORT);
    assertModifiers("declare static readonly", Modifier.READONLY, Modifier.STATIC, Modifier.DECLARE);
    assertModifiers("static override async", Modifier.ASYNC, Modifier.OVERRIDE, Modifier.STATIC);
    assertEquals(List.of(Modifier.EXPORT, Modifier.DECLARE, Modifier.ABSTRACT, Modifier.STATIC, Modifier.OVERRIDE, Modifier.READONLY),
        Stream.of(Modifier.READONLY, Modifier.OVERRIDE, Modifier.STATIC, Modifier.ABSTRACT, Modifier.DECLARE, Modifier.EXPORT).sorted().toList());
  }

  private static void assertModifiers(String expected, Modifier... modifiers) {
    var source = newField("x").withModifiers(List.of(modifiers)).toTypeScriptSource().toString();
    assertEquals(expected + " x;", source);
  }

  @Test
  public void testNestedComposites() {
    assertEquals("(A | B)[]", composite(DataTypeFlavor.Array, union("A", "B")).toTypeScriptSource().toString());
    assertEquals("(A | B) & C", composite(DataTypeFlavor.Intersection, union("A", "B")).withType(b -> b.append("C")).toTypeScriptSource().toString());
    assertEquals("A | B | C", composite(DataTypeFlavor.Union, union("A", "B")).withType(b -> b.append("C")).toTypeScriptSource().toString());
    assertEquals("(A | B)[]", composite(DataTypeFlavor.Array, composite(DataTypeFlavor.Union, union("A", "B"))).toTypeScriptSource().toString());
    assertEquals("A[] & C", composite(DataTypeFlavor.Intersection, composite(DataTypeFlavor.Array, union("A"))).withType(b -> b.append("C")).toTypeScriptSource().toString());
    assertEquals("A[]", composite(DataTypeFlavor.Array, union("A")).toTypeScriptSource().toString());
  }

  @Test
  public void testEmptyComposite() {
    var alias = TypeAliasGenerator.create()
        .withElementName("T")
        .withAliasedType(CompositeTypeGenerator.create().withFlavor(DataTypeFlavor.Intersection));
    assertThrows(IllegalArgumentException.class, alias::toTypeScriptSource);
  }

  @Test
  public void testMultipleTypesWithoutDelimiter() {
    assertThrows(IllegalArgumentException.class, composite(DataTypeFlavor.Single, union("A")).withType(union("B"))::toTypeScriptSource);
    assertThrows(IllegalArgumentException.class, composite(DataTypeFlavor.Array, union("A")).withType(union("B"))::toTypeScriptSource);
    assertEquals("A", composite(DataTypeFlavor.Single, union("A")).toTypeScriptSource().toString());
  }

  private static ICompositeTypeGenerator<?> composite(DataTypeFlavor flavor, ICompositeTypeGenerator<?> type) {
    return CompositeTypeGenerator.create().withFlavor(flavor).withType(type);
  }

  private static ICompositeTypeGenerator<?> union(String... types) {
    var result = CompositeTypeGenerator.create().withFlavor(DataTypeFlavor.Union);
    for (var type : types) {
      result.withType(b -> b.append(type));
    }
    return result;
  }

  @Test
  public void testDefaultAndCustomFieldOrder() {
    var source = TypeGenerator.create()
        .asClass()
        .withElementName("T")
        .withField(newField("c"))
        .withField(newField("b").withModifier(Modifier.DECLARE))
        .withField(newField("a"), SortedNodeElementEntry.DEFAULT_ORDER, SortedNodeElementEntry.FIELD_ORDER, 1000, -1)
        .toTypeScriptSource().toString();
    assertEquals("class T {\na;\ndeclare b;\nc;\n}", source.replace("\r", ""));
  }

  @Test
  public void testFieldNamedLikeItsType() {
    var context = new TypeScriptBuilderContext(null);
    var dataType = new TestingNodeElementFactorySpi().getOrCreateDataType("Foo");
    assertEquals("Foo: Foo;", newField("Foo").withDataType(dataType).toTypeScriptSource(context).toString());
    assertEquals(1, context.importValidator().importCollector().imports().size());
  }

  private static IFieldGenerator<?> newField(String name) {
    return FieldGenerator.create().withElementName(name);
  }
}
