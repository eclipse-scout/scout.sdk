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
package org.eclipse.scout.sdk.s2i.nls.inspection

import com.intellij.analysis.AnalysisScope
import com.intellij.codeInspection.ex.GlobalInspectionToolWrapper
import com.intellij.testFramework.IndexingTestUtil
import com.intellij.testFramework.InspectionTestUtil
import com.intellij.testFramework.createGlobalContextForTool
import org.eclipse.scout.sdk.core.s.nls.Translations
import org.eclipse.scout.sdk.s2i.AbstractTestCaseWithRunningClasspathModule
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.eclipse.scout.sdk.s2i.nls.IdeaTranslationStoreSupplier

class UnusedTranslationInspectionTest : AbstractTestCaseWithRunningClasspathModule() {

    private val m_supplier = IdeaTranslationStoreSupplier()

    override fun setUp() {
        super.setUp()
        Translations.registerStoreSupplier(m_supplier)
    }

    override fun tearDown() {
        try {
            Translations.removeStoreSupplier(m_supplier)
        } finally {
            super.tearDown()
        }
    }

    fun testFindsUnusedKeyOnly() {
        myFixture.addFileToProject("texts/Texts.properties", "usedKey=a\nunusedKey=b\n")
        myFixture.addClass(
            """
            package texts;
            public class MyTextProviderService extends org.eclipse.scout.rt.platform.text.AbstractDynamicNlsTextProviderService {
              @Override
              public String getDynamicNlsBaseName() {
                return "texts.Texts";
              }
            }
            """.trimIndent()
        )
        myFixture.addClass("package texts; class User { String s = org.eclipse.scout.rt.platform.text.TEXTS.get(\"usedKey\"); }")
        IndexingTestUtil.waitUntilIndexesAreReady(project)

        val wrapper = GlobalInspectionToolWrapper(UnusedTranslationInspection())
        val scope = AnalysisScope(project)
        val context = createGlobalContextForTool(scope, project, listOf(wrapper))
        InspectionTestUtil.runTool(wrapper, scope, context)
        val problems = context.getPresentation(wrapper).problemDescriptors.map { it.descriptionTemplate }
        assertEquals(listOf(message("translation.x.not.used", "unusedKey")), problems)
    }
}
