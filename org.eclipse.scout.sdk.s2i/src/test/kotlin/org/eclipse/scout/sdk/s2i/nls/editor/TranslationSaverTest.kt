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

import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.PlatformTestUtil
import org.eclipse.scout.sdk.core.s.nls.Language
import org.eclipse.scout.sdk.core.s.nls.Translation
import org.eclipse.scout.sdk.core.util.Strings
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment.Factory.callInIdeaEnvironment
import org.eclipse.scout.sdk.s2i.nls.AbstractTranslationFileTest
import org.eclipse.scout.sdk.s2i.nls.flushAndCommit

class TranslationSaverTest : AbstractTranslationFileTest() {

    fun testFailedSaveIsRepeated() {
        createTranslations("a=text\n")
        val manager = createManager()
        val saver = TranslationSaver(project, manager)
        try {
            val document = FileDocumentManager.getInstance().getDocument(myFixture.findFileInTempDir("texts/Texts.properties"))!!
            document.setReadOnly(true)
            val translation = Translation("b")
            translation.putText(Language.LANGUAGE_DEFAULT, "new")
            manager.setTranslation(translation)
            saver.save()
            assertTrue(saver.hasUnsavedChanges())
            assertEquals(setOf("a"), storedKeys())

            assertTrue(saver.isLastSaveFailed())
            document.setReadOnly(false)
            FileDocumentManager.getInstance().saveAllDocuments()
            assertTrue(saver.isLastSaveFailed()) // no retry by an automatic save

            myFixture.configureByText("test.txt", "")
            myFixture.performEditorAction("SaveAll")
            assertFalse(saver.isLastSaveFailed())
            assertFalse(saver.hasUnsavedChanges())
            assertEquals(setOf("a", "b"), storedKeys())
        } finally {
            Disposer.dispose(saver)
        }
    }

    fun testFailedCommitReportsTexts() {
        createTranslations("a=text\n")
        // The document must be referenced until the end of the test. Otherwise, it might be garbage collected and replaced by a new document which is writable.
        val document = FileDocumentManager.getInstance().getDocument(myFixture.findFileInTempDir("texts/Texts.properties"))!!
        document.setReadOnly(true)
        val manager = createManager()
        val translation = Translation("b")
        translation.putText(Language.LANGUAGE_DEFAULT, "entered text")
        manager.setTranslation(translation)

        var error: Throwable? = null
        callInIdeaEnvironment(project, "Test") { env, progress -> manager.flushAndCommit(env, progress, translation) }.whenComplete { _, e -> error = e }
        PlatformTestUtil.waitWithEventsDispatching("Save not completed", { error != null }, 20)
        assertTrue(Strings.fromThrowable(error!!).contains("entered text"))
        assertEquals(setOf("a"), storedKeys())
        assertFalse(document.isWritable) // also keeps the reference to the document
    }
}
