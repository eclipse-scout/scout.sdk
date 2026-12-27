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

import com.intellij.codeInspection.InspectionManager
import com.intellij.testFramework.IndexingTestUtil
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.eclipse.scout.sdk.s2i.nls.AbstractTranslationFileTest

class MissingTranslationInspectionTest : AbstractTranslationFileTest() {

    fun testMissingKeys() {
        createTranslations("existing=a\n")
        assertEquals(emptyList<String>(), inspect("\"existing\""))
        assertEquals(emptyList<String>(), inspect("TEXTS.get(\"existing\")"))
        assertEquals(listOf(message("missing.translation.for.key.x", "missing")), inspect("TEXTS.get(\"missing\")"))
    }

    private fun inspect(expression: String): List<String> {
        val type = myFixture.addClass("package pck; import org.eclipse.scout.rt.platform.text.TEXTS; class C${m_counter++} { String s = $expression; }")
        IndexingTestUtil.waitUntilIndexesAreReady(project)
        return listOf(true, false)
            .map { isOnTheFly -> MissingTranslationInspection().checkFile(type.containingFile, InspectionManager.getInstance(project), isOnTheFly).map { it.descriptionTemplate } }
            .distinct()
            .single()
    }

    private var m_counter = 0
}
