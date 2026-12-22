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
package org.eclipse.scout.sdk.core.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import org.eclipse.scout.sdk.core.util.SuperHierarchySpliterator.ISuperHierarchyElement;
import org.junit.jupiter.api.Test;

public class SuperHierarchySpliteratorTest {

  @Test
  public void testCyclicSuperClasses() {
    var superClasses = Map.of("A", "B", "B", "C", "C", "A");
    assertEquals(List.of("A", "B", "C"), namesOf(new P_Element("A", superClasses, Map.of()), true));
    assertEquals(List.of("B", "C"), namesOf(new P_Element("A", superClasses, Map.of()), false));
    assertEquals(List.of(), namesOf(new P_Element("A", Map.of("A", "A"), Map.of()), false));
  }

  @Test
  public void testCyclicSuperInterfaces() {
    var superInterfaces = Map.of("I1", List.of("I2"), "I2", List.of("I1", "I3"));
    assertEquals(List.of("I1", "I2", "I3"), namesOf(new P_Element("I1", Map.of(), superInterfaces), true));
  }

  @Test
  public void testInterfaceImplementedOnSeveralLevels() {
    var superInterfaces = Map.of("A", List.of("I1"), "B", List.of("I1", "I2"));
    assertEquals(List.of("A", "B", "I1", "I2"), namesOf(new P_Element("A", Map.of("A", "B"), superInterfaces), true));
  }

  private static List<String> namesOf(P_Element start, boolean includeStart) {
    return StreamSupport.stream(new SuperHierarchySpliterator<>(start, true, true, includeStart), false)
        .limit(20)
        .map(P_Element::name)
        .toList();
  }

  private record P_Element(String name, Map<String, String> superClassNames, Map<String, List<String>> superInterfaceNames) implements ISuperHierarchyElement<P_Element> {
    @Override
    public boolean isInterface() {
      return name().startsWith("I");
    }

    @Override
    public Optional<P_Element> superClass() {
      return Optional.ofNullable(superClassNames().get(name())).map(this::withName);
    }

    @Override
    public Stream<P_Element> superInterfaces() {
      return superInterfaceNames().getOrDefault(name(), List.of()).stream().map(this::withName);
    }

    private P_Element withName(String newName) {
      return new P_Element(newName, superClassNames(), superInterfaceNames());
    }
  }
}
