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
package org.eclipse.scout.sdk.s2i.classid

import org.eclipse.scout.sdk.s2i.AbstractTestCaseWithRunningClasspathModule
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message

class AddMissingClassIdQuickFixTest : AbstractTestCaseWithRunningClasspathModule() {

    fun testWithoutAnnotation() = assertClassIdAdded("")

    fun testWithEmptyAnnotation() = assertClassIdAdded("@ClassId(\"\")")

    private fun assertClassIdAdded(existingAnnotation: String) {
        myFixture.enableInspections(MissingClassIdInspection())
        myFixture.configureByText(
            "MyForm.java", """
            import org.eclipse.scout.rt.client.ui.form.AbstractForm;
            import org.eclipse.scout.rt.platform.classid.ClassId;

            $existingAnnotation
            public class My<caret>Form extends AbstractForm {}
            """.trimIndent()
        )
        myFixture.launchAction(myFixture.findSingleIntention(message("add.missing.classid.annotation")))
        val text = myFixture.editor.document.text
        assertEquals(text, 1, Regex("@ClassId\\(\"[^\"]+\"\\)").findAll(text).count())
        assertFalse(text, text.contains("@ClassId(\"\")"))
    }
}
