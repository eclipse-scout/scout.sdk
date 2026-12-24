/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.typescript.model.api.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.Optional;

import org.eclipse.scout.sdk.core.typescript.model.api.IPackageJson;
import org.eclipse.scout.sdk.core.typescript.model.api.JsonPointer;
import org.eclipse.scout.sdk.core.typescript.testing.TestingPackageJsonHelper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class PackageJsonTest {

  @Test
  public void testPackageJsonParser() {
    var packageJsonDirectory = FixtureHelper.SIMPLE_MODULE_DIR;
    var packageJson = TestingPackageJsonHelper.parse(packageJsonDirectory);
    assertEquals("./src/exports-index.ts", packageJson.main().orElseThrow());
    assertEquals("23.1.0-snapshot", packageJson.version());
    assertEquals("@eclipse-scout/sdk-test-module", packageJson.name());
    assertSame(packageJsonDirectory, packageJson.directory());
    assertEquals(packageJsonDirectory.resolve("src/exports-index.ts"), packageJson.mainLocation().orElseThrow());
    assertEquals(packageJsonDirectory.resolve(IPackageJson.FILE_NAME), packageJson.location());
    assertEquals(1880, packageJson.source().orElseThrow().length());

    assertEquals("./dist/d.ts/src/index.d.ts", packageJson.findPropertyAsString(JsonPointer.compile("/publishConfig/types")).orElseThrow());
    assertTrue(packageJson.findPropertyAsObject(JsonPointer.compile("/nonExisting")).isEmpty());
    assertEquals("https://www.eclipse.org/scout", packageJson.propertyAsString("homepage").orElseThrow());
    assertEquals(17, packageJson.findPropertyAsObject(JsonPointer.compile("")).orElseThrow().size());

    assertThrows(IllegalArgumentException.class, () -> TestingPackageJsonHelper.parse(FixtureHelper.BASE).name()); // no package.json
    assertEquals("unknown", TestingPackageJsonHelper.parse(FixtureHelper.EMPTY_MODULE_DIR).name());
    assertEquals("0.0.0", TestingPackageJsonHelper.parse(FixtureHelper.EMPTY_MODULE_DIR).version());
  }

  @Test
  public void testMain() {
    assertEquals("./src/main-index.ts", TestingPackageJsonHelper.parse(FixtureHelper.CLASSIC_MODULE_DIR).main().orElseThrow());
    assertEquals("./src/module-index.ts", TestingPackageJsonHelper.parse(FixtureHelper.ES_MODULE_DIR).main().orElseThrow());
    assertTrue(TestingPackageJsonHelper.parse(FixtureHelper.MINIMAL_MODULE_DIR).main().isEmpty());
    assertEquals("./dist/eclipse-scout-core.esm.js", TestingPackageJsonHelper.parse(FixtureHelper.NESTED_EXPORTS_MODULE_DIR).main().orElseThrow());
    assertEquals("./src/exports-index.ts", TestingPackageJsonHelper.parse(FixtureHelper.SIMPLE_MODULE_DIR).main().orElseThrow());
    assertEquals("src/index.js", TestingPackageJsonHelper.parse(FixtureHelper.SRC_MODULE_DIR).main().orElseThrow());
    assertEquals(315, TestingPackageJsonHelper.parse(FixtureHelper.SRC_MODULE_DIR).containingModule().source().orElseThrow().length());
  }

  @Test
  public void testMainWithExports(@TempDir Path dir) throws IOException {
    assertMainWithExports("./a.js", "'./a.js'", dir);
    assertMainWithExports("./a.js", "{'import': './a.js', 'require': './b.js'}", dir);
    assertMainWithExports("./a.js", "{'.': './a.js', './sub': './b.js', './internal/*': null}", dir);
    assertMainWithExports("./a.js", "{'.': {'default': './a.js'}}", dir);
    assertMainWithExports("./a.js", "{'.': {'default': './b.js', 'import': './a.js'}}", dir);
    assertMainWithExports("./a.js", "{'.': {'import': {'types': './a.d.ts', 'default': './a.js'}}}", dir);
    assertMainWithExports("./a.js", "{'.': [{'require': './b.js'}, './a.js']}", dir);
    assertMainWithExports("./main.js", "{'./sub': './b.js'}", dir);
    assertMainWithExports("./main.js", "{'.': {'require': './b.js'}}", dir);
    assertMainWithExports("./main.js", "null", dir);
  }

  @Test
  public void testMainWithoutExtension(@TempDir Path dir) throws IOException {
    Files.createDirectories(dir.resolve("lib"));
    Files.writeString(dir.resolve("lib/index.js"), "");
    assertMain("lib/index.js", "{'main': 'lib/index'}", dir);
    assertMain("lib/index.js", "{'main': 'lib'}", dir);
    assertMain("./lib/index.js", "{'main': './lib/'}", dir);
    assertMain("lib/index.js", "{'module': 'lib', 'main': 'other.js'}", dir);
    assertMain("other.js", "{'module': '', 'main': 'other.js'}", dir);
    assertMain("lib/missing", "{'main': 'lib/missing'}", dir);
    assertMain(null, "{'main': ''}", dir);
  }

  @Test
  public void testPropertyTypes(@TempDir Path dir) throws IOException {
    Files.writeString(dir.resolve(IPackageJson.FILE_NAME), "{\"a\": [true, false, null, 1.5, \"text\", {\"b\": null}]}");
    var packageJson = TestingPackageJsonHelper.parse(dir);
    var expected = Arrays.asList(true, false, null, new BigDecimal("1.5"), "text", Collections.singletonMap("b", null));
    assertEquals(expected, packageJson.findPropertyAsArray(JsonPointer.compile("/a")).orElseThrow());
    assertEquals(Optional.of(true), packageJson.findPropertyAsBoolean(JsonPointer.compile("/a/0")));
    assertEquals(Optional.of("text"), packageJson.findPropertyAsString(JsonPointer.compile("/a/4")));
    assertTrue(packageJson.findPropertyAsString(JsonPointer.compile("/a/6")).isEmpty());
  }

  private static void assertMain(String expected, String json, Path dir) throws IOException {
    Files.writeString(dir.resolve(IPackageJson.FILE_NAME), json.replace('\'', '"'));
    assertEquals(Optional.ofNullable(expected), TestingPackageJsonHelper.parse(dir).main());
  }

  private static void assertMainWithExports(String expected, String exports, Path dir) throws IOException {
    var json = "{'main': './main.js', 'exports': " + exports + "}";
    Files.writeString(dir.resolve(IPackageJson.FILE_NAME), json.replace('\'', '"'));
    assertEquals(expected, TestingPackageJsonHelper.parse(dir).main().orElseThrow());
  }

  @Test
  public void testMainContent(@TempDir Path dir) throws IOException {
    Files.writeString(dir.resolve(IPackageJson.FILE_NAME), "{\"main\": \"./main.js\"}");
    var packageJson = TestingPackageJsonHelper.parse(dir);
    assertTrue(packageJson.mainContent().isEmpty());
    Files.writeString(dir.resolve("main.js"), "content");
    assertEquals("content", packageJson.mainContent().orElseThrow().toString());
  }

  @Test
  @SuppressWarnings({"ConstantConditions", "EqualsBetweenInconvertibleTypes", "SimplifiableAssertion", "EqualsWithItself"})
  public void testPackageHashCodeEqualsToString() {
    var packageJson1 = TestingPackageJsonHelper.parse(FixtureHelper.SIMPLE_MODULE_DIR);
    var packageJson2 = TestingPackageJsonHelper.parse(FixtureHelper.MINIMAL_MODULE_DIR);
    var packageJson3 = TestingPackageJsonHelper.parse(FixtureHelper.SIMPLE_MODULE_DIR);

    assertEquals(packageJson1, packageJson3);
    assertNotEquals(packageJson1, packageJson2);
    assertFalse(packageJson1.equals(null));
    assertTrue(packageJson1.equals(packageJson1));
    assertFalse(packageJson1.equals(""));
    assertNotSame(packageJson1, packageJson3);

    assertEquals("@eclipse-scout/sdk-test-module@23.1.0-snapshot", packageJson1.toString());
    assertNotEquals(packageJson1.toString(), packageJson2.toString());
    assertEquals(packageJson1.toString(), packageJson3.toString());

    assertEquals(packageJson1.hashCode(), packageJson3.hashCode());
    assertNotEquals(packageJson1.hashCode(), packageJson2.hashCode());
  }
}
