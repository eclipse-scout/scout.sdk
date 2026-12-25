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
package org.eclipse.scout.sdk.core.s.derived;

import static java.util.Collections.emptyList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.eclipse.scout.sdk.core.s.environment.IEnvironment;
import org.eclipse.scout.sdk.core.s.environment.IFuture;
import org.eclipse.scout.sdk.core.s.environment.IProgress;
import org.eclipse.scout.sdk.core.s.environment.NullProgress;
import org.eclipse.scout.sdk.core.util.CoreUtils;
import org.junit.jupiter.api.Test;

public class AbstractDerivedResourceHandlerTest {

  @Test
  public void testUsernameOfThreadIsRestored() {
    var original = CoreUtils.setUsernameForThread(null);
    try {
      assertEquals("Scout robot", usernameWithinHandler());
      assertNull(CoreUtils.setUsernameForThread("custom")); // no username was set before

      assertEquals("Scout robot", usernameWithinHandler());
      assertEquals("custom", CoreUtils.getUsername());
    }
    finally {
      CoreUtils.setUsernameForThread(original);
    }
  }

  private static String usernameWithinHandler() {
    List<String> usernames = new ArrayList<>();
    new AbstractDerivedResourceHandler(mock(IDerivedResourceInput.class)) {
      @Override
      protected Collection<? extends IFuture<?>> execute(IEnvironment env, IProgress progress) {
        usernames.add(CoreUtils.getUsername());
        return emptyList();
      }
    }.apply(mock(IEnvironment.class), new NullProgress());
    return usernames.getFirst();
  }
}
