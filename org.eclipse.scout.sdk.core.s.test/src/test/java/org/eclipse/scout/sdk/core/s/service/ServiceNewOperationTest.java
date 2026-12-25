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
package org.eclipse.scout.sdk.core.s.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.eclipse.scout.sdk.core.java.testing.context.ExtendWithJavaEnvironmentFactory;
import org.eclipse.scout.sdk.core.s.testing.ScoutFixtureHelper.ScoutFullJavaEnvironmentFactory;
import org.eclipse.scout.sdk.core.s.testing.context.ExtendWithTestingEnvironment;
import org.eclipse.scout.sdk.core.s.testing.context.TestingEnvironment;
import org.junit.jupiter.api.Test;

@ExtendWithTestingEnvironment(primary = @ExtendWithJavaEnvironmentFactory(ScoutFullJavaEnvironmentFactory.class))
public class ServiceNewOperationTest {

  @Test
  public void testServiceTestFqn(TestingEnvironment env) {
    var expected = "org.eclipse.scout.sdk.server.test.MyServiceTest";
    assertServiceTestCreated(expected, env);
    assertServiceTestCreated(expected, env); // test class already exists
  }

  private static void assertServiceTestCreated(String expectedFqn, TestingEnvironment env) {
    var op = new ServiceNewOperation();
    op.setServiceName("My");
    op.setSharedPackage("org.eclipse.scout.sdk.shared.test");
    op.setSharedSourceFolder(env.primarySourceFolder());
    op.setServerSourceFolder(env.primarySourceFolder());
    op.setTestSourceFolder(env.primarySourceFolder());
    op.setCreateTest(true);
    env.run(op);
    assertEquals(expectedFqn, op.getCreatedServiceTestFqn());
    assertEquals(expectedFqn, op.getCreatedServiceTest().result().name());
  }
}
