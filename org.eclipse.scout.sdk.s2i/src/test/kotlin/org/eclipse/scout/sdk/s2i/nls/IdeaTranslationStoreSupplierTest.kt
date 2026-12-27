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
package org.eclipse.scout.sdk.s2i.nls

import com.intellij.openapi.application.WriteAction
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile
import org.eclipse.scout.sdk.core.s.nls.ITranslationStore
import org.eclipse.scout.sdk.core.s.nls.Language
import org.eclipse.scout.sdk.s2i.environment.IdeaProgress

class IdeaTranslationStoreSupplierTest : AbstractTranslationFileTest() {

    private lateinit var m_store: ITranslationStore

    override fun setUp() {
        super.setUp()
        createTranslations("a=initial\n")
        m_store = createManager().allEditableStores().findFirst().orElseThrow()
    }

    fun testSavedChangesAreVisibleImmediately() {
        val documentManager = FileDocumentManager.getInstance()
        val document = documentManager.getDocument(textsFile()!!)!!
        for (i in 1..20) {
            WriteAction.run<RuntimeException> {
                document.setText("a=text $i\n")
                documentManager.saveDocument(document)
            }
            assertEquals("text $i", loadText())
        }
    }

    fun testDeletedAndRecreatedFile() {
        val file = textsFile()!!
        val directory = file.parent
        WriteAction.run<Exception> { file.delete(this) }
        assertNull(loadText())
        WriteAction.run<Exception> { VfsUtil.saveText(directory.createChildData(this, "Texts.properties"), "a=recreated\n") }
        assertEquals("recreated", loadText())
    }

    private fun textsFile(): VirtualFile? = myFixture.findFileInTempDir("texts/Texts.properties")

    private fun loadText(): String? {
        m_store.reload(IdeaProgress.empty())
        return m_store.get("a").flatMap { it.text(Language.LANGUAGE_DEFAULT) }.orElse(null)
    }
}
