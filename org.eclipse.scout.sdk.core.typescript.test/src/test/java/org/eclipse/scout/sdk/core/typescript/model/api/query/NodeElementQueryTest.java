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

@ExtendWithNodeModules("ExportFromQueryTest")
public class NodeElementQueryTest {
  @Test
  public void testSelf(INodeModule root) {
    assertNames(root.elements().withExportName("OwnExport2"), "OwnExport2Class");
    assertNames(root.elements(), "OwnExport1Class", "OwnExport2Class", "OwnExport3Class");
    assertNames(root.elements().withExportName("Widget"));
  }

  @Test
  public void testRecursive(INodeModule root) {
    assertNames(root.elements().withExportName("Widget").withRecursive(true), "Widget");
    assertNames(root.elements().withRecursive(true).withExportName("NotExisting"));
    assertNames(root.elements().withRecursive(true),
        "OwnExport1Class", "OwnExport2Class", "OwnExport3Class", "Ex1Class", "Widget", "Ex2Class", "Ex3Class", "Ex4Class");
  }

  private static void assertNames(IQuery<? extends INodeElement> query, String... expectedNames) {
    assertEquals(List.of(expectedNames), query.stream().map(INodeElement::name).toList());
  }
}
