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

class IsInstanceOfTest : AbstractTestCaseWithRunningClasspathModule() {

    fun testInstanceOf() {
        val type = myFixture.addClass("package pck; public class Impl extends java.util.ArrayList<String> { }")
        IndexingTestUtil.waitUntilIndexesAreReady(project)
        assertTrue(type.isInstanceOf("pck.Impl"))
        assertTrue(type.isInstanceOf("not.Existing", "java.util.Collection"))
        assertFalse(type.isInstanceOf("java.util.Set"))
    }
}
