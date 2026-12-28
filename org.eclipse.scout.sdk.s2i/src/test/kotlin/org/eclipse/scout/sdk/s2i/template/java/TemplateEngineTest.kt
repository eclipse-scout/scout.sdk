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
package org.eclipse.scout.sdk.s2i.template.java

import com.intellij.openapi.application.ApplicationManager
import org.eclipse.scout.sdk.core.s.java.apidef.ScoutApi
import org.eclipse.scout.sdk.core.s.uniqueid.UniqueIds
import org.eclipse.scout.sdk.s2i.AbstractTestCaseWithRunningClasspathModule
import java.util.function.Function

class TemplateEngineTest : AbstractTestCaseWithRunningClasspathModule() {

    fun testUniqueIdIsRequestedInBackground() {
        var isRequestedInUiThread = true
        val source = buildTemplate {
            isRequestedInUiThread = ApplicationManager.getApplication().isDispatchThread
            "42"
        }
        assertTrue(source, source.contains("ID = 42;"))
        assertFalse(isRequestedInUiThread)
    }

    fun testDefaultValueIsUsedIfThereIsNoUniqueId() {
        val source = buildTemplate { null }
        assertTrue(source, source.contains("ID = 0;"))
    }

    private fun buildTemplate(uniqueIdProvider: (String) -> String?): String {
        val provider = Function<String, String?> { uniqueIdProvider(it) }
        val declaringClass = myFixture.addClass("public class UniqueIdOwner {}")
        val context = TemplateEngine.TemplateContext(declaringClass, module, ScoutApi.latest(), 0, emptyList())
        UniqueIds.registerIdProvider(provider)
        try {
            return TemplateEngine(TemplateDescriptor("template.java.UniqueId"), context).buildTemplate()
        } finally {
            UniqueIds.removeIdProvider(provider)
        }
    }
}
