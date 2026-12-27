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
package org.eclipse.scout.sdk.s2i.nls.editor

import org.eclipse.scout.sdk.core.s.nls.Language
import org.eclipse.scout.sdk.core.s.nls.Translation
import org.eclipse.scout.sdk.core.s.nls.TranslationValidator.isForbidden
import org.eclipse.scout.sdk.s2i.nls.AbstractTranslationFileTest

class NlsTableModelTest : AbstractTranslationFileTest() {

    fun testValidationWithHiddenDefaultLanguage() {
        createTranslations("a=text\n")
        myFixture.addFileToProject("texts/Texts_de.properties", "a=Text\n")
        val model = NlsTableModel(createManager(), project)
        val row = model.rowForTranslationWithKey("a")
        assertEquals(2, model.languages().size)
        assertTrue(isForbidden(model.validate("", row, 1)))
        assertFalse(isForbidden(model.validate("", row, 2)))

        model.setFilter(null) { it != Language.LANGUAGE_DEFAULT }
        assertEquals(1, model.languages().size)
        assertFalse(isForbidden(model.validate("", row, 1)))
    }

    fun testTableWithoutTranslations() {
        createTranslations("")
        val manager = createManager()
        val table = NlsTable(manager, project)
        val model = NlsTableModel(manager, project)
        assertEquals(0, table.visibleRowCount())

        val translation = Translation("a")
        translation.putText(Language.LANGUAGE_DEFAULT, "text")
        manager.setTranslation(translation)
        assertEquals(1, table.visibleRowCount())
        assertEquals(listOf(Language.LANGUAGE_DEFAULT), model.languages())
    }
}
