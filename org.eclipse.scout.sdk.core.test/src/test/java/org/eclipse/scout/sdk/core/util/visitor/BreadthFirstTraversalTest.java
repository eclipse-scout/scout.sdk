/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.util.visitor;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * <h3>{@link BreadthFirstTraversalTest}</h3>
 *
 * @since 8.0.0
 */
public class BreadthFirstTraversalTest {

  private static final String NULL_CHILD = "null";

  private final Object m_root = new Object();
  private final Object m_child = new Object();

  @Test
  public void testWithNullChildren() {
    IBreadthFirstVisitor<Object> visitor = (element, level, index) -> TreeVisitResult.CONTINUE;
    var result = TreeTraversals.create(visitor, this::children).traverse(m_root);
    assertEquals(TreeVisitResult.CONTINUE, result);
  }

  private Stream<Object> children(Object parent) {
    if (parent == m_root) {
      return Stream.of(null, m_child, null);
    }
    return null;
  }

  @Test
  public void testSkipSiblings() {
    var tree = Map.of(
        "root", List.of("a", "b", "c"),
        "a", List.of(NULL_CHILD, "a1", "a2"),
        "b", List.of("b0", "b1"),
        "c", List.of("c0"));
    assertEquals(List.of("root", "a", "b", "a1", "a2", "b0", "b1"), visitWithSkipSiblingsOn(tree, "b"));
    assertEquals(List.of("root", "a", "b", "c", "a1", "b0", "b1", "c0"), visitWithSkipSiblingsOn(tree, "a1"));
    assertEquals(List.of("root", "a", "a1", "a2"), visitWithSkipSiblingsOn(tree, "a"));
  }

  private static List<String> visitWithSkipSiblingsOn(Map<String, List<String>> tree, String skipSiblingsOn) {
    var visited = new ArrayList<String>();
    IBreadthFirstVisitor<String> visitor = (element, level, index) -> {
      visited.add(element);
      return element.equals(skipSiblingsOn) ? TreeVisitResult.SKIP_SIBLINGS : TreeVisitResult.CONTINUE;
    };
    TreeTraversals.create(visitor, element -> tree.getOrDefault(element, List.of()).stream()
        .map(child -> NULL_CHILD.equals(child) ? null : child)).traverse("root");
    return visited;
  }
}
