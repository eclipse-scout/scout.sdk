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
package org.eclipse.scout.sdk.core.s.java.apidef;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.eclipse.scout.sdk.core.java.model.api.IJavaEnvironment;
import org.eclipse.scout.sdk.core.java.testing.context.ExtendWithJavaEnvironmentFactory;
import org.eclipse.scout.sdk.core.s.testing.ScoutFixtureHelper.ScoutClientJavaEnvironmentFactory;
import org.junit.jupiter.api.Test;

@ExtendWithJavaEnvironmentFactory(ScoutClientJavaEnvironmentFactory.class)
public class ScoutModelHierarchyClientTest {

  @Test
  public void testDesktopExtension(IJavaEnvironment env) {
    var scoutApi = env.requireApi(IScoutApi.class);
    var desktopExtension = scoutApi.IDesktopExtension().fqn();
    var extension = scoutApi.IExtension().fqn();
    assertTrue(scoutApi.hierarchy().isSubtypeOf(desktopExtension, extension));
    assertTrue(env.requireType(desktopExtension).isInstanceOf(extension));
  }
}
