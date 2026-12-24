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
package org.eclipse.scout.sdk.core.typescript.testing.spi;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.eclipse.scout.sdk.core.typescript.model.api.IConstantValue;
import org.eclipse.scout.sdk.core.typescript.model.api.IDataType;
import org.eclipse.scout.sdk.core.typescript.model.api.IDataType.DataTypeFlavor;
import org.eclipse.scout.sdk.core.typescript.model.api.IES6Class;
import org.eclipse.scout.sdk.core.typescript.model.api.INodeElement.ExportType;
import org.eclipse.scout.sdk.core.typescript.model.api.INodeModule;
import org.eclipse.scout.sdk.core.typescript.model.api.IPackageJson;
import org.eclipse.scout.sdk.core.typescript.model.api.JsonPointer;
import org.eclipse.scout.sdk.core.typescript.testing.ExtendWithNodeModules;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class TestingNodeModulesProviderSpiTest {

  @Test
  @ExtendWithNodeModules("TestingNodeModulesProviderSpiTest")
  public void testConstantValues(INodeModule module) {
    var string = constant(module, "string");
    assertEquals(Optional.of("text"), string.value());
    assertEquals(Optional.of("text"), string.asString());
    assertEquals(Optional.empty(), string.asBigDecimal());
    assertEquals("string", string.dataType().orElseThrow().name());
    assertEquals(Optional.of(BigDecimal.TEN), constant(module, "number").value());
    assertEquals(Optional.of(true), constant(module, "boolean").value());
    assertSame(es6Class(module, "A"), constant(module, "class").value().orElseThrow());
    assertEquals(2, constant(module, "array").convertTo(IConstantValue[].class).orElseThrow().length);
  }

  @Test
  @ExtendWithNodeModules("TestingNodeModulesProviderSpiTest")
  public void testObjectLiteral(INodeModule module) {
    var constant = constant(module, "literal");
    var literal = constant.asObjectLiteral().orElseThrow();
    assertEquals("nested", literal.find(JsonPointer.compile("/list/0/name")).flatMap(IConstantValue::asString).orElseThrow());

    assertSame(literal, constant.asObjectLiteral().orElseThrow());
    assertSame(literal, constant.dataType().flatMap(IDataType::objectLiteral).orElseThrow());
    assertSame(constant.dataType().orElseThrow(), constant.dataType().orElseThrow());
    var list = literal.property("list").orElseThrow();
    assertSame(list.asArray().orElseThrow()[0], list.asArray().orElseThrow()[0]);
  }

  @Test
  @ExtendWithNodeModules("TestingNodeModulesProviderSpiTest")
  public void testTypeAlias(INodeModule module) {
    var base = es6Class(module, "Base");
    var alias = es6Class(module, "AliasOfA");
    assertEquals(List.of(es6Class(module, "A")), alias.childTypes().toList());
    assertTrue(base.isAssignableFrom(alias));
    assertFalse(es6Class(module, "Constants").isAssignableFrom(alias));
    assertEquals(0, base.childTypes().count());
  }

  @Test
  @ExtendWithNodeModules("TestingNodeModulesProviderSpiTest")
  public void testDataTypes(INodeModule module) {
    assertEquals("string", fieldType(module, "primitive").name());
    assertTrue(fieldType(module, "primitive").isPrimitive());

    var generic = (IES6Class) fieldType(module, "generic");
    assertSame(generic, fieldType(module, "generic"));
    assertSame(generic, fieldType(module, "sameGeneric"));
    assertSame(fieldType(module, "primitive"), generic.typeArguments().findFirst().orElseThrow());
  }

  @Test
  @ExtendWithNodeModules("TestingNodeModulesProviderSpiTest")
  public void testTypeOf(INodeModule module) {
    var typeOf = fieldType(module, "typeOf");
    assertSame(typeOf, fieldType(module, "typeOf"));
    assertEquals("typeof Types.a", typeOf.name());
    assertEquals(DataTypeFlavor.Single, typeOf.flavor());
    assertEquals(List.of(es6Class(module, "A")), typeOf.childTypes().toList());
    assertTrue(es6Class(module, "Base").isAssignableFrom(typeOf));
    assertFalse(es6Class(module, "Constants").isAssignableFrom(typeOf));
  }

  @Test
  @ExtendWithNodeModules("TestingNodeModulesProviderSpiTest")
  public void testExportType(INodeModule module) {
    assertEquals(ExportType.NAMED, es6Class(module, "A").exportType());
    assertEquals(ExportType.NONE, es6Class(module, "Types").field("a").orElseThrow().exportType());
    assertEquals(ExportType.NONE, fieldType(module, "typeOf").exportType());
  }

  @Test
  @ExtendWithNodeModules("TestingNodeModulesProviderSpiTest")
  public void testPackageJsonContent(INodeModule module) throws IOException {
    var packageJson = module.packageJson();
    var content = readContent(packageJson);
    assertTrue(content.length > 0);
    assertArrayEquals(content, readContent(packageJson));
    assertEquals(content.length, packageJson.source().orElseThrow().length());
  }

  private static byte[] readContent(IPackageJson packageJson) throws IOException {
    try (var in = packageJson.spi().content()) {
      return in.readAllBytes();
    }
  }

  @Test
  public void testGenericDataTypes() {
    var factory = new TestingNodeElementFactorySpi();
    var a = factory.getOrCreateDataType("A");
    var b = factory.getOrCreateDataType("B");
    var mapOfA = (IES6Class) factory.getOrCreateDataType("Map", a);
    var mapOfB = (IES6Class) factory.getOrCreateDataType("Map", b);
    assertEquals("Map", mapOfA.name());
    assertEquals(List.of(a), mapOfA.typeArguments().toList());
    assertEquals(List.of(b), mapOfB.typeArguments().toList());
    assertSame(mapOfA, factory.getOrCreateDataType("Map", a));
    assertNotSame(mapOfA, mapOfB);
    assertSame(mapOfA.withoutTypeArguments(), mapOfB.withoutTypeArguments());
    assertSame(factory.containingModule(), mapOfA.containingModule().spi());
  }

  @Test
  public void testRemove(@TempDir Path dir) throws IOException {
    var provider = new TestingNodeModulesProviderSpi();
    var file = Files.writeString(dir.resolve("a.xml"), "<module name='a'><module name='b'/></module>");
    var otherFile = Files.writeString(dir.resolve("c.xml"), "<module name='c'/>");
    var a = provider.create(file).orElseThrow();
    var b = provider.getOrCreateModule("b", "1").orElseThrow();
    var c = provider.create(otherFile).orElseThrow();
    assertSame(a, provider.create(file).orElseThrow());

    assertEquals(Set.of(), provider.remove(dir.resolve("other.xml")));
    assertEquals(Set.of(a, b), provider.remove(file));
    assertEquals(Set.of(), provider.remove(file));
    assertNotSame(a, provider.create(file).orElseThrow());
    assertSame(c, provider.create(otherFile).orElseThrow());
  }

  @Test
  public void testInvalidFixtures(@TempDir Path dir) throws IOException {
    assertInvalidDataType("Module 'm' has no export 'Missing'.", "<ref module='m' name='Missing'/>", dir);
    assertInvalidDataType("Module 'other' is no dependency of module 'm'.", "<ref module='other' name='C'/>", dir);
    assertInvalidDataType("Class 'C' of module 'm' has no field 'x'.", "<ref module='m' name='C'><field name='x'/></ref>", dir);
    assertInvalidDataType("Reference to 'C' of module 'm' is no DataTypeSpi.", "<ref module='m' name='C'><field name='f'/></ref>", dir);
    assertInvalidDataType("Element 'typeOf' requires a child element 'ref'.", "<typeOf/>", dir);
    assertInvalidDataType("Element 'dataType' requires a data type.", "", dir);
  }

  private static void assertInvalidDataType(String expectedMessage, String dataType, Path dir) throws IOException {
    var file = Files.writeString(dir.resolve("m.xml"), "<module name='m'><export name='C'><class name='C'><field name='f'><dataType>" + dataType + "</dataType></field></class></export></module>");
    var module = new TestingNodeModulesProviderSpi().create(file).orElseThrow().api();
    var field = es6Class(module, "C").field("f").orElseThrow();
    assertEquals(expectedMessage, assertThrows(IllegalArgumentException.class, field::dataType).getMessage());
  }

  private static IES6Class es6Class(INodeModule module, String name) {
    return (IES6Class) module.export(name).orElseThrow();
  }

  private static IConstantValue constant(INodeModule module, String fieldName) {
    return es6Class(module, "Constants").field(fieldName).orElseThrow().constantValue();
  }

  private static IDataType fieldType(INodeModule module, String fieldName) {
    return es6Class(module, "Types").field(fieldName).orElseThrow().dataType().orElseThrow();
  }
}
