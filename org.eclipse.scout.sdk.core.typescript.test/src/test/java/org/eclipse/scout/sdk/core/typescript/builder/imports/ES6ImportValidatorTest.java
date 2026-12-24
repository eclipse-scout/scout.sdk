/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.typescript.builder.imports;

import static java.util.Arrays.asList;
import static org.eclipse.scout.sdk.core.typescript.testing.spi.TestingNodeElementFactorySpi.newDataType;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.eclipse.scout.sdk.core.typescript.builder.imports.IES6ImportCollector.ES6ImportDescriptor;
import org.eclipse.scout.sdk.core.typescript.model.api.IConstantValue;
import org.eclipse.scout.sdk.core.typescript.model.api.IDataType;
import org.eclipse.scout.sdk.core.typescript.model.api.IDataType.DataTypeFlavor;
import org.eclipse.scout.sdk.core.typescript.model.api.internal.ES6ClassImplementor;
import org.eclipse.scout.sdk.core.typescript.model.api.internal.TypeOfImplementor;
import org.eclipse.scout.sdk.core.typescript.model.spi.ES6ClassSpi;
import org.eclipse.scout.sdk.core.typescript.model.spi.TypeOfSpi;
import org.eclipse.scout.sdk.core.typescript.testing.spi.TestingNodeElementFactorySpi;
import org.junit.jupiter.api.Test;

public class ES6ImportValidatorTest {

  @Test
  public void testDuplicate() {
    var validator = new ES6ImportValidator();
    var first = newDataType("First");
    assertEquals("First", validator.use(first));
    assertEquals("Second", validator.use(newDataType("Second")));
    assertEquals("First0", validator.use(newDataType("First")));
    assertEquals("First1", validator.use(newDataType("First")));
    assertEquals("First", validator.use(first));

    assertCollectorContent(validator, "First", "Second", "First as First0", "First as First1");
  }

  @Test
  public void testWithReserved() {
    var validator = new ES6ImportValidator();
    validator.importCollector().registerReservedName("First");

    var first = newDataType("First");
    assertEquals("First0", validator.use(first));
    assertEquals("Second", validator.use(newDataType("Second")));
    assertEquals("First1", validator.use(newDataType("First")));
    assertEquals("First2", validator.use(newDataType("First")));
    assertEquals("First0", validator.use(first));

    assertCollectorContent(validator, "First as First0", "Second", "First as First1", "First as First2");
  }

  @Test
  public void testComposite() {
    var validator = new ES6ImportValidator();
    var factory = new TestingNodeElementFactorySpi();
    var string = newDataType("string");
    var object = newDataType("object").spi();
    var clazz = newDataType("MyClass").spi();
    var clazz0 = newDataType("MyClass");
    var clazz1 = newDataType("MyClass").spi();
    var any = newDataType("any").spi();
    var record = newDataType("Record", string, clazz0).spi();
    var arr = factory.createArrayDataType(clazz, 2);
    var intersection = factory.createIntersectionDataType(List.of(object, record));
    var composite = factory.createUnionDataType(List.of(arr, intersection, clazz1, any));

    assertEquals("MyClass[][] | (object & Record<string, MyClass0>) | MyClass1 | any", validator.use(composite.api()));
    assertCollectorContent(validator, "MyClass", "MyClass as MyClass0", "MyClass as MyClass1");
  }

  @Test
  public void testReserveNameOfImport() {
    var validator = new ES6ImportValidator();
    var collector = validator.importCollector();

    // data types without file: no import required anymore as soon as the name is reserved
    var local = newDataType("Local");
    assertEquals("Local", validator.use(local));
    collector.registerReservedName("Local");
    assertEquals("Local", validator.use(local));
    assertCollectorContent(validator);

    // data types of a file
    assertEquals("Imported", validator.use(newClassInFile("Imported")));
    assertThrows(IllegalArgumentException.class, () -> collector.registerReservedName("Imported"));
    assertCollectorContent(validator, "Imported");
  }

  @Test
  public void testClassNamedLikeBuiltInType() {
    var validator = new ES6ImportValidator();
    assertEquals("Record", validator.use(newDataType("Record")));
    assertCollectorContent(validator);
    assertEquals("Record", validator.use(newClassInFile("Record")));
    assertCollectorContent(validator, "Record");
  }

  @Test
  public void testStringConstant() {
    var string = newDataType("string");
    var constantValue = mock(IConstantValue.class);
    when(constantValue.value()).thenAnswer(invocation -> Optional.of("it's"));
    when(constantValue.dataType()).thenReturn(Optional.of(string));
    var constant = new TestingNodeElementFactorySpi().api().createConstantValueDataType(constantValue);
    assertEquals("it's", constant.name());
    assertEquals("'it\\'s'", new ES6ImportValidator().use(constant));
  }

  @Test
  public void testConstantWithoutValue() {
    var constantValue = mock(IConstantValue.class);
    when(constantValue.value()).thenAnswer(invocation -> Optional.empty());
    when(constantValue.dataType()).thenReturn(Optional.empty());
    var constant = new TestingNodeElementFactorySpi().api().createConstantValueDataType(constantValue);
    var validator = new ES6ImportValidator();
    assertEquals("unknown", constant.name());
    assertEquals("unknown", validator.use(constant));
    assertCollectorContent(validator);
  }

  @Test
  public void testTypeOf() {
    var spi = mock(TypeOfSpi.class);
    when(spi.name()).thenReturn("typeof foo");
    when(spi.flavor()).thenReturn(DataTypeFlavor.Single);
    var validator = new ES6ImportValidator();
    assertEquals("typeof foo", validator.use(new TypeOfImplementor(spi)));
    assertCollectorContent(validator);
  }

  @Test
  public void testBuildRelativeImportPath() {
    var importer = Path.of("root/src/Importer.ts");
    assertEquals("./Imported", ES6ImportCollector.buildRelativeImportPath(importer, Path.of("root/src/Imported.js")));
    assertEquals("../Imported", ES6ImportCollector.buildRelativeImportPath(importer, Path.of("root/Imported.ts")));
    assertEquals("./.gen/Imported", ES6ImportCollector.buildRelativeImportPath(importer, Path.of("root/src/.gen/Imported.ts")));
  }

  @Test
  public void testExportedWithAlias() {
    var validator = new ES6ImportValidator();
    var exported = newClassInFile("A", "C", "B");
    assertEquals("B", exported.importName());
    assertEquals("B", validator.use(exported));
    assertEquals("B", validator.use(exported));
    assertEquals("B0", validator.use(newClassInFile("Other", "B")));
    assertEquals("D", validator.use(newClassInFile("D", "A", "D")));
    assertCollectorContent(validator, "B", "B as B0", "D");
  }

  @Test
  public void testRegisteredWithAlias() {
    var validator = new ES6ImportValidator();
    var type = newDataType("Type");
    validator.importCollector().add(type, "Alias");
    assertEquals("Alias", validator.use(type));
    assertThrows(IllegalArgumentException.class, () -> validator.importCollector().add(newDataType("Other"), "Alias"));
    assertCollectorContent(validator, "Type as Alias");
  }

  @Test
  public void testComputeImportPath() {
    var type = newClassInFile("Model");
    var module = type.containingModule();
    assertEquals(Optional.empty(), type.computeImportPathFrom(module, Path.of("src/Model.ts")));
    assertEquals(Optional.of("./Model"), type.computeImportPathFrom(module, Path.of("src/Other.ts")));
  }

  private static IDataType newClassInFile(String name, String... exportNames) {
    var module = new TestingNodeElementFactorySpi().containingModule();
    var spi = mock(ES6ClassSpi.class);
    var api = new ES6ClassImplementor(spi);
    when(spi.api()).thenReturn(api);
    when(spi.name()).thenReturn(name);
    when(spi.flavor()).thenReturn(DataTypeFlavor.Single);
    when(spi.withoutTypeArguments()).thenReturn(spi);
    when(spi.containingFile()).thenReturn(Optional.of(Path.of("src", name + ".ts")));
    when(spi.containingModule()).thenReturn(module);
    doReturn(Map.of(spi, Set.of(exportNames))).when(module).elements();
    return api;
  }

  protected static void assertCollectorContent(IES6ImportValidator validator, String... expected) {
    var actualImports = validator.importCollector().imports().stream()
        .map(ES6ImportDescriptor::importSpecifier)
        .toList();
    assertEquals(asList(expected), actualImports);
  }
}
