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
package org.eclipse.scout.sdk.s2i.settings

import com.intellij.openapi.ui.ComboBox
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.components.JBCheckBox
import com.intellij.util.ui.UIUtil
import org.eclipse.scout.sdk.core.s.nls.Language

class ScoutSettingsTest : BasePlatformTestCase() {

    fun testApplyAndReset() {
        val settings = ScoutSettings(project)
        val component = settings.createComponent()
        try {
            settings.reset()
            assertFalse(settings.isModified)
            val checkBoxes = UIUtil.findComponentsOfType(component, JBCheckBox::class.java)
            assertEquals(listOf(true, false, true), checkBoxes.map { it.isSelected })

            checkBoxes[1].isSelected = true
            UIUtil.findComponentOfType(component, ComboBox::class.java)!!.selectedItem = Language.parseThrowingOnError("it")
            assertTrue(settings.isModified)
            settings.apply()
            assertFalse(settings.isModified)
            assertTrue(ScoutSettingsHelper.isAutoCreateClassIdAnnotations(project))
            assertEquals("it", ScoutSettingsHelper.getTranslationLanguage(project).locale().toString())
            ScoutSettingsHelper.setTranslationLanguage(project, null)
            assertFalse("null" == ScoutSettingsHelper.getTranslationLanguage(project).locale().toString())
        } finally {
            settings.disposeUIResources()
            ScoutSettingsHelper.setAutoCreateClassIdAnnotations(project, false)
            ScoutSettingsHelper.setTranslationLanguage(project, Language.LANGUAGE_DEFAULT)
        }
    }
}
