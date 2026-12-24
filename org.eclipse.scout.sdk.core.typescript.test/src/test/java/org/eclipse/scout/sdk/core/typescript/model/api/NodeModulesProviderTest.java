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
package org.eclipse.scout.sdk.core.typescript.model.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Set;

import org.eclipse.scout.sdk.core.typescript.testing.spi.TestingNodeModulesProviderSpi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class NodeModulesProviderTest {

  private final Object m_context = new Object();
  private final Object m_otherContext = new Object();
  private TestingNodeModulesProviderSpi m_provider;
  private TestingNodeModulesProviderSpi m_otherProvider;

  @BeforeEach
  public void before() {
    m_provider = new TestingNodeModulesProviderSpi();
    m_otherProvider = new TestingNodeModulesProviderSpi();
    NodeModulesProvider.registerProvider(m_context, m_provider);
    NodeModulesProvider.registerProvider(m_otherContext, m_otherProvider);
  }

  @AfterEach
  public void after() {
    NodeModulesProvider.removeProvider(m_context);
    NodeModulesProvider.removeProvider(m_otherContext);
  }

  @Test
  public void testClearSingleContext() {
    var module = m_provider.getOrCreateModule("a", "1").orElseThrow();
    var otherModule = m_otherProvider.getOrCreateModule("a", "1").orElseThrow();

    assertEquals(Set.of(module), NodeModulesProvider.clearNodeModules(m_context));
    assertSame(otherModule, m_otherProvider.getOrCreateModule("a", "1").orElseThrow());

    // nothing to remove
    assertEquals(Set.of(), NodeModulesProvider.clearNodeModules(m_context));
    assertEquals(Set.of(), NodeModulesProvider.clearNodeModules(new Object()));
  }

  @Test
  public void testClearAllContexts() {
    m_provider.getOrCreateModule("a", "1");
    m_otherProvider.getOrCreateModule("a", "1");

    NodeModulesProvider.clearNodeModules();
    assertEquals(Set.of(), NodeModulesProvider.clearNodeModules(m_context));
    assertEquals(Set.of(), NodeModulesProvider.clearNodeModules(m_otherContext));
  }

  @Test
  public void testUnknownContext() {
    assertTrue(NodeModulesProvider.getProvider(null).isEmpty());
    assertTrue(NodeModulesProvider.createNodeModule(Path.of("a"), new Object()).isEmpty());
  }
}
