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
package org.eclipse.scout.sdk.s2i

import com.intellij.testFramework.IndexingTestUtil
import org.eclipse.scout.sdk.core.s.java.apidef.ScoutApi

class OrderAnnotationTest : AbstractTestCaseWithRunningClasspathModule() {

    fun testValues() {
        myFixture.addClass("package pck; public interface Constants { int BASE = 100; }")
        assertOrder(10.0, "10")
        assertOrder(10.5, "10.5")
        assertOrder(-10.0, "-10")
        assertOrder(100.0, "Constants.BASE")
        assertOrder(120.0, "Constants.BASE + 2 * 10")
    }

    fun testInstanceOf() {
        val type = myFixture.addClass("package pck; public class Impl extends java.util.ArrayList<String> { }")
        IndexingTestUtil.waitUntilIndexesAreReady(project)
        assertTrue(type.isInstanceOf("pck.Impl"))
        assertTrue(type.isInstanceOf("not.Existing", "java.util.Collection"))
        assertFalse(type.isInstanceOf("java.util.Set"))
    }

    private fun assertOrder(expected: Double, source: String) {
        val type = myFixture.addClass("package pck; @org.eclipse.scout.rt.platform.Order($source) public class Type${m_counter++} { }")
        IndexingTestUtil.waitUntilIndexesAreReady(project)
        assertEquals(expected, OrderAnnotation.valueOf(type, project, ScoutApi.latest()))
    }

    private var m_counter = 0
}
