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

import com.intellij.ide.actions.SaveAllAction
import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.ex.AnActionListener
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.fileEditor.FileDocumentManagerListener
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectCloseListener
import com.intellij.util.concurrency.ThreadingAssertions
import com.intellij.util.concurrency.annotations.RequiresEdt
import org.eclipse.scout.sdk.core.log.SdkLog
import org.eclipse.scout.sdk.core.s.nls.ITranslationManagerListener
import org.eclipse.scout.sdk.core.s.nls.manager.TranslationManager
import org.eclipse.scout.sdk.core.s.nls.manager.TranslationManagerEvent
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment.Factory.callInIdeaEnvironmentSync
import org.eclipse.scout.sdk.s2i.environment.IdeaProgress
import org.eclipse.scout.sdk.s2i.environment.TransactionManager
import org.eclipse.scout.sdk.s2i.environment.TransactionManager.Companion.callInExistingTransaction
import java.util.concurrent.atomic.AtomicInteger
import java.util.stream.Stream
import javax.swing.Timer

/**
 * Saves the changes of a [TranslationManager] in the UI thread. All changes are saved together shortly after the last one,
 * or earlier if the IDE saves its documents, the project is closed or this instance is disposed.
 */
class TranslationSaver(private val m_project: Project, private val m_translationManager: TranslationManager) : ITranslationManagerListener, Disposable {

    private val m_timer = Timer(1000) { saveLater() }.apply { isRepeats = false }
    private val m_modificationCount = AtomicInteger()

    @Volatile
    private var m_saving = false

    @Volatile
    private var m_saveFailed = false

    init {
        m_translationManager.addListener(this)
        val connection = ApplicationManager.getApplication().messageBus.connect(this)
        connection.subscribe(FileDocumentManagerListener.TOPIC, object : FileDocumentManagerListener {
            override fun beforeAllDocumentsSaving() {
                if (!isLastSaveFailed()) save() // do not repeat a failing save on each automatic save of the IDE
            }
        })
        connection.subscribe(AnActionListener.TOPIC, object : AnActionListener {
            override fun beforeActionPerformed(action: AnAction, event: AnActionEvent) {
                if (action is SaveAllAction) m_saveFailed = false
            }
        })
        connection.subscribe(ProjectCloseListener.TOPIC, object : ProjectCloseListener {
            override fun projectClosingBeforeSave(project: Project) {
                if (project === m_project) save()
            }
        })
    }

    override fun managerChanged(events: Stream<TranslationManagerEvent>) {
        if (!hasUnsavedChanges()) return
        m_modificationCount.incrementAndGet()
        m_timer.restart()
    }

    /**
     * Saves as soon as no modal dialog is open.
     */
    fun saveLater() = ApplicationManager.getApplication().invokeLater({ save() }, ModalityState.nonModal(), m_project.disposed)

    @RequiresEdt
    fun save() {
        ThreadingAssertions.assertEventDispatchThread()
        m_timer.stop()
        if (m_saving || !m_project.isInitialized || !hasUnsavedChanges()) return
        m_saving = true
        var saved = false
        try {
            val transaction = TransactionManager(m_project, message("saving.translations"))
            ReadAction.runBlocking<RuntimeException> {
                callInExistingTransaction(transaction) {
                    callInIdeaEnvironmentSync(m_project, IdeaProgress.empty(), m_translationManager::flush)
                }
            }
            saved = transaction.checkpoint(IdeaProgress.empty())
            if (!saved) SdkLog.error(message("error.saving.translations"))
        } catch (e: RuntimeException) {
            SdkLog.error(message("error.saving.translations"), e)
        } finally {
            if (!saved) m_translationManager.flushFailed() // rollback the flush in case it partly worked so it will be retried next time
            m_saveFailed = !saved
            m_modificationCount.incrementAndGet()
            m_saving = false
        }
    }

    fun hasUnsavedChanges() = m_translationManager.isDirty

    /**
     * @return true if there are changes that could not be saved. They are saved again after the next change, an explicit save by the user or when the editor is left.
     */
    fun isLastSaveFailed() = m_saveFailed && hasUnsavedChanges()

    /**
     * @return true while this instance writes the files.
     */
    fun isSaving() = m_saving

    /**
     * @return A number that increases with each change and each save.
     */
    fun modificationCount() = m_modificationCount.get()

    override fun dispose() {
        m_translationManager.removeListener(this)
        m_timer.stop()
        saveLater()
    }
}
