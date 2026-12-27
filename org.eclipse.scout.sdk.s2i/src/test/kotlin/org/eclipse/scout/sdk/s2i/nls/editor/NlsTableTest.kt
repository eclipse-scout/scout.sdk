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

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.ProjectCloseListener
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.testFramework.PlatformTestUtil
import org.eclipse.scout.sdk.core.s.nls.Language
import org.eclipse.scout.sdk.core.s.nls.Translation
import org.eclipse.scout.sdk.core.s.nls.manager.TranslationManager
import org.eclipse.scout.sdk.s2i.refreshTempDir
import org.eclipse.scout.sdk.s2i.nls.AbstractTranslationFileTest
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import java.util.stream.Stream

class NlsTableTest : AbstractTranslationFileTest() {

    private lateinit var m_manager: TranslationManager
    private lateinit var m_table: NlsTable
    private lateinit var m_saver: TranslationSaver

    override fun setUp() {
        super.setUp()
        createTranslations("a=text a\nb=text b\nc=text c\n")
        m_manager = createManager()
        m_saver = TranslationSaver(project, m_manager)
        Disposer.register(testRootDisposable, m_saver)
        m_table = NlsTable(m_manager, project)
        m_table.setFilter({ it.hasEditableStores() }, null)
        assertEquals(3, m_table.visibleRowCount())
    }

    fun testRemovedRowsAreSaved() {
        m_manager.allTranslations().filter { it.hasEditableStores() }.map { it.key() }.toList().forEach {
            m_manager.removeTranslations(Stream.of(it))
        }
        assertEquals(0, m_table.visibleRowCount())
        PlatformTestUtil.waitWithEventsDispatching("Translations not saved", { !Files.exists(Path.of(myFixture.tempDirPath, "texts/Texts.properties")) }, 20)
    }

    fun testLastModelRowRemoved() {
        createTranslation("last", "text")
        m_manager.removeTranslations(Stream.of("last", "a"))
        assertEquals(2, m_table.visibleRowCount())
        waitForStoredKeys("b", "c")
    }

    fun testChangesAreSavedTogether() {
        val ownWrites = recordWrites()
        for (i in 1..20) createTranslation("key$i", "text")
        for (i in 1..20) m_manager.removeTranslations(Stream.of("key$i"))
        createTranslation("d", "text")
        assertTrue(m_saver.hasUnsavedChanges())
        assertEquals(setOf("a", "b", "c"), storedKeys())

        waitForStoredKeys("a", "b", "c", "d")
        assertEquals(listOf(true), ownWrites)
        assertFalse(m_saver.hasUnsavedChanges())
        assertTrue(createManager().contentEquals(m_manager))
    }

    fun testSavedWithDocuments() {
        createTranslation("d", "text")
        FileDocumentManager.getInstance().saveAllDocuments()
        assertEquals(setOf("a", "b", "c", "d"), storedKeys())
    }

    fun testSavedOnDispose() {
        createTranslation("d", "text")
        Disposer.dispose(m_saver)
        PlatformTestUtil.dispatchAllInvocationEventsInIdeEventQueue()
        assertEquals(setOf("a", "b", "c", "d"), storedKeys())
    }

    fun testSavedOnProjectClose() {
        createTranslation("d", "text")
        ApplicationManager.getApplication().messageBus.syncPublisher(ProjectCloseListener.TOPIC).projectClosingBeforeSave(project)
        assertEquals(setOf("a", "b", "c", "d"), storedKeys())
    }

    fun testExternalWritesAreNoOwnWrites() {
        val ownWrites = recordWrites()
        Files.writeString(Path.of(myFixture.tempDirPath, "texts/Texts.properties"), "external=changed text")
        refreshTempDir(myFixture)
        assertEquals(listOf(false), ownWrites)
    }

    private fun recordWrites(): List<Boolean> {
        val ownWrites = CopyOnWriteArrayList<Boolean>()
        VirtualFileManager.getInstance().addAsyncFileListener({ events ->
            events.filter { it.path.endsWith("/Texts.properties") }.forEach { _ -> ownWrites.add(m_saver.isSaving()) }
            null
        }, testRootDisposable)
        return ownWrites
    }

    private fun createTranslation(key: String, text: String) {
        val translation = Translation(key)
        translation.putText(Language.LANGUAGE_DEFAULT, text)
        m_manager.setTranslation(translation)
    }
}
