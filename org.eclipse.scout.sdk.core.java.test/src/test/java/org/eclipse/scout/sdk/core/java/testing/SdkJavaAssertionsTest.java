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
package org.eclipse.scout.sdk.core.java.testing;

import static org.eclipse.scout.sdk.core.java.testing.SdkJavaAssertions.assertAnnotation;
import static org.eclipse.scout.sdk.core.java.testing.SdkJavaAssertions.assertFieldExist;
import static org.eclipse.scout.sdk.core.java.testing.SdkJavaAssertions.assertHasFlags;
import static org.eclipse.scout.sdk.core.java.testing.SdkJavaAssertions.assertMethodExist;
import static org.eclipse.scout.sdk.core.java.testing.SdkJavaAssertions.assertTypeExists;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.eclipse.scout.sdk.core.java.ecj.JavaEnvironmentFactories.RunningJavaEnvironmentFactory;
import org.eclipse.scout.sdk.core.java.model.api.Flags;
import org.eclipse.scout.sdk.core.java.model.api.IJavaEnvironment;
import org.eclipse.scout.sdk.core.java.testing.context.ExtendWithJavaEnvironmentFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

@ExtendWithJavaEnvironmentFactory(RunningJavaEnvironmentFactory.class)
public class SdkJavaAssertionsTest {

  @Test
  public void testAssertHasFlags(IJavaEnvironment env) {
    var string = env.requireType(String.class.getName());
    assertHasFlags(string, Flags.AccPublic | Flags.AccFinal);
    assertFails("Member 'String' has flags [public final] (0x11) expected [] (0x0)!", () -> assertHasFlags(string, Flags.AccDefault));
    assertFails("Member 'String' has flags [public final] (0x11) expected [public] (0x1)!", () -> assertHasFlags(string, Flags.AccPublic));
    assertFails("Member 'String' has flags [public final] (0x11) expected [public static final] (0x19)!",
        () -> assertHasFlags(string, Flags.AccPublic | Flags.AccStatic | Flags.AccFinal));
    assertFails("msg", () -> assertHasFlags(string, Flags.AccPublic, "msg"));
  }

  @Test
  public void testMissingMembers(IJavaEnvironment env) {
    var object = env.requireType(Object.class.getName());
    assertFails("Type 'X' in type 'java.lang.Object' does not exist!", () -> assertTypeExists(object, "X"));
    assertFails("msg", () -> assertTypeExists(object, "X", "msg"));
    assertFails("Field 'x' in type 'java.lang.Object' does not exist!", () -> assertFieldExist(object, "x"));
    assertFails("msg", () -> assertFieldExist(object, "x", "msg"));
    assertFails("Method 'x' in type 'java.lang.Object' does not exist! [parameters: ]", () -> assertMethodExist(object, "x"));
    assertFails("Method 'x' in type 'java.lang.Object' does not exist! [parameters: 'int', 'long']", () -> assertMethodExist(object, "x", new String[]{"int", "long"}));
    assertFails("msg", () -> assertMethodExist(object, "x", new String[0], "msg"));
    assertFails("Element 'Object' does not have the expected annotation 'a.B'.", () -> assertAnnotation(object, "a.B"));
  }

  private static void assertFails(String expectedMessage, Executable task) {
    assertEquals(expectedMessage, assertThrows(AssertionError.class, task).getMessage());
  }
}
