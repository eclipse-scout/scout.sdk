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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EventListener;
import java.util.List;

import org.eclipse.scout.sdk.core.util.EventListenerList.IWeakEventListener;
import org.junit.jupiter.api.Test;

public class EventListenerListTest {

  @Test
  @SuppressWarnings({"CallToSystemGC", "UnusedAssignment"})
  public void testRemoveUnknownListenerWithReclaimedEntry() {
    var list = new EventListenerList();
    var known = new P_Listener();
    var weak = new P_WeakListener();
    list.add(known);
    list.add(weak);
    weak = null;
    System.gc();

    assertFalse(list.remove(new P_Listener()));
    assertEquals(List.of(known), list.get(EventListener.class));
    assertTrue(list.remove(known));
    assertTrue(list.isEmpty());
  }

  @Test
  public void testRemoveWeakListener() {
    var list = new EventListenerList();
    var weak = new P_WeakListener();
    list.add(weak);
    assertTrue(list.remove(weak));
    assertFalse(list.remove(weak));
  }

  private static final class P_Listener implements EventListener {
  }

  private static final class P_WeakListener implements IWeakEventListener {
  }
}
