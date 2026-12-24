/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.typescript.model.api.query;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.eclipse.scout.sdk.core.model.query.IQuery;
import org.eclipse.scout.sdk.core.typescript.model.api.INodeElement;
import org.eclipse.scout.sdk.core.typescript.model.api.INodeModule;
import org.eclipse.scout.sdk.core.typescript.testing.ExtendWithNodeModules;
import org.junit.jupiter.api.Test;

@ExtendWithNodeModules("DependencyQueryTest")
public class DependencyQueryTest {

  @Test
  public void testWithSelf(INodeModule root) {
    assertNames(root.packageJson().dependencies().withSelf(true), "root", "a", "b", "c", "d");
    assertNames(root.packageJson().dependencies().withSelf(true).withName("root"), "root");
    assertNames(root.packageJson().dependencies().withSelf(true).withName("notExisting"));
  }

  @Test
  public void testOnlyDirect(INodeModule root) {
    assertNames(root.packageJson().dependencies(), "a", "b", "c", "d");
    assertNames(root.packageJson().dependencies().withName("d"), "d");
    assertNames(root.packageJson().dependencies().withName("notExisting"));
  }

  @Test
  public void testRecursive(INodeModule root) {
    assertNames(root.packageJson().dependencies().withRecursive(true).withSelf(true),
        "root", "a", "b", "c", "d", "1", "2", "3", "1_1", "1_2", "1_3", "3_1", "3_2", "1_3_1", "@eclipse-scout/core", "1_3_3", "1_3_2_1", "1_3_2_2", "1_3_3_1");
    assertNames(root.packageJson().dependencies().withRecursive(true).withSelf(true).withName("1_3_3_1"), "1_3_3_1");
    assertNames(root.packageJson().dependencies().withRecursive(true).withSelf(true).withName("notExisting"));
  }

  @Test
  public void testWithCycle(INodeModule root) {
    var core = root.packageJson()
        .dependencies()
        .withRecursive(true)
        .withSelf(true)
        .withName("@eclipse-scout/core")
        .first().orElseThrow();
    core.packageJson().spi().dependencies().add(root.spi()); // build cycle
    assertNames(root.packageJson().dependencies().withRecursive(true).withSelf(true),
        "root", "a", "b", "c", "d", "1", "2", "3", "1_1", "1_2", "1_3", "3_1", "3_2", "1_3_1", "@eclipse-scout/core", "1_3_3", "1_3_2_1", "1_3_2_2", "1_3_3_1");
  }

  private static void assertNames(IQuery<? extends INodeElement> query, String... expectedNames) {
    assertEquals(List.of(expectedNames), query.stream().map(INodeElement::name).toList());
  }
}
