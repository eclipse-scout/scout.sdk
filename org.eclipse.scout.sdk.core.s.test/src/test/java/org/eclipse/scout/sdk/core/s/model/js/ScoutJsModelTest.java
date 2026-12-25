/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.s.model.js;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import org.eclipse.scout.sdk.core.typescript.model.api.INodeElement;
import org.eclipse.scout.sdk.core.typescript.model.api.INodeModule;
import org.eclipse.scout.sdk.core.typescript.model.api.IPackageJson;
import org.eclipse.scout.sdk.core.typescript.testing.ExtendWithNodeModules;
import org.eclipse.scout.sdk.core.typescript.testing.spi.TestingNodeModuleSpi;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class ScoutJsModelTest {

  @Test
  @ExtendWithNodeModules("ScoutJsModelTestEmpty")
  public void testScoutJsDependenciesRecursivelyEmpty(INodeModule withoutDependencies) {
    assertTrue(ScoutJsModels.create(withoutDependencies).isEmpty());
  }

  @Test
  @ExtendWithNodeModules("ScoutJsModelTestSingle")
  public void testScoutJsDependenciesRecursivelySingle(INodeModule withOnlyScoutCoreDependency) {
    assertTransitiveScoutDependencies(withOnlyScoutCoreDependency, ScoutJsCoreConstants.SCOUT_JS_CORE_MODULE_NAME);
  }

  @Test
  @ExtendWithNodeModules("ScoutJsModelTestOnlyScout")
  public void testScoutJsDependenciesRecursivelyOnlyScout(INodeModule scoutCore) {
    var model = ScoutJsModels.create(scoutCore).orElseThrow();
    var widgetObject = model.scoutObjects().stream()
        .filter(o -> ScoutJsCoreConstants.CLASS_NAME_WIDGET.equals(o.name()))
        .findAny()
        .orElse(null);
    assertNotNull(widgetObject);
  }

  @Test
  @ExtendWithNodeModules("ScoutJsModelTestCycle")
  public void testScoutJsDependenciesRecursivelyWithCycle(INodeModule root) {
    // build cycle between b and d
    var b = root.packageJson().dependencies().withRecursive(true).withName("b").first().orElseThrow();
    root.packageJson().dependencies().withRecursive(true).withName("d").first().orElseThrow().packageJson().spi().dependencies().add(b.spi());
    assertTransitiveScoutDependencies(root, ScoutJsCoreConstants.SCOUT_JS_CORE_MODULE_NAME, "d", "c", "b");
  }

  @Test
  @ExtendWithNodeModules("ScoutJsModelTestTreeWithDuplicates")
  public void testScoutJsDependenciesRecursivelyMultipleTree(INodeModule root) {
    assertTransitiveScoutDependencies(root, ScoutJsCoreConstants.SCOUT_JS_CORE_MODULE_NAME, "1_3", "1_3_3", "1", "b", "3_2", "3", "d");
  }

  private static void assertTransitiveScoutDependencies(INodeModule root, String... expectedDependencyNames) {
    var dependencyNames = ScoutJsModels.create(root).orElseThrow()
        .scoutJsDependenciesRecursively()
        .map(INodeElement::name)
        .toList();
    assertEquals(Arrays.asList(expectedDependencyNames), dependencyNames);
  }

  @Test
  @ExtendWithNodeModules("ScoutJsModelTestWithEnums")
  public void testScoutJsModelTestWithEnums(INodeModule scoutCore) {
    var model = ScoutJsModels.create(scoutCore).orElseThrow();

    var realEnumTS = model.findScoutEnums().withName("RealEnumTS").first().orElse(null);
    assertNotNull(realEnumTS);
    assertEquals(List.of("FIRST", "SECOND", "THIRD"), realEnumTS.constants());

    var vertical = model.findScoutEnums().withName("Vertical").first().orElse(null);
    assertNull(vertical);
    var verticalEnum = model.findScoutEnums().withName("VerticalEnum").first().orElse(null);
    assertNotNull(verticalEnum);
    assertEquals(List.of("TOP", "BOTTOM"), verticalEnum.constants());

    var horizontal = model.findScoutEnums().withName("Horizontal").first().orElse(null);
    assertNotNull(horizontal);
    assertEquals(List.of("LEFT", "RIGHT"), horizontal.constants());
  }

  @Test
  @ExtendWithNodeModules("ScoutJsModelTestSingle")
  @SuppressWarnings("ConstantValue")
  public void testQueryAfterLastElement(INodeModule module) {
    var model = ScoutJsModels.create(module).orElseThrow();
    var iterator = model.findScoutObjects().withIncludeDependencies(true).stream().iterator();
    assertEquals("Widget", iterator.next().name());
    assertFalse(iterator.hasNext());
    assertFalse(iterator.hasNext());

    var empty = model.findScoutObjects().withIncludeSelf(false).stream().iterator();
    assertFalse(empty.hasNext());
    assertFalse(empty.hasNext());
  }

  @Test
  @ExtendWithNodeModules("ScoutJsModelTestSingle")
  public void testModelIsCached(INodeModule module) {
    assertSame(ScoutJsModels.create(module).orElseThrow(), ScoutJsModels.create(module).orElseThrow());
  }

  @Test
  @SuppressWarnings({"CallToSystemGC", "BusyWait"})
  public void testModuleIsNotRetained(@TempDir Path dir) throws IOException, InterruptedException {
    Files.writeString(dir.resolve(IPackageJson.FILE_NAME), "{\"name\": \"a\", \"version\": \"1.0.0\"}");
    var module = createModelOfUnregisteredModule(dir);
    for (var i = 0; i < 100 && module.get() != null; i++) {
      System.gc();
      Thread.sleep(20);
    }
    assertNull(module.get());
  }

  private static WeakReference<INodeModule> createModelOfUnregisteredModule(Path dir) {
    var module = new TestingNodeModuleSpi(dir).api();
    assertTrue(ScoutJsModels.create(module).isEmpty());
    return new WeakReference<>(module);
  }
}
