/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.nls.editor

import com.intellij.codeHighlighting.BackgroundEditorHighlighter
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorLocation
import com.intellij.openapi.fileEditor.FileEditorState
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.UserDataHolderBase
import com.intellij.openapi.vfs.AsyncFileListener
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import com.intellij.ui.components.ActionLink
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBPanel
import com.intellij.util.concurrency.AppExecutorUtil
import org.eclipse.scout.sdk.core.log.SdkLog
import org.eclipse.scout.sdk.core.s.nls.ITranslationStore
import org.eclipse.scout.sdk.core.s.nls.TextProviderService
import org.eclipse.scout.sdk.core.s.nls.Translations
import org.eclipse.scout.sdk.core.s.nls.manager.TranslationManager
import org.eclipse.scout.sdk.core.s.nls.manager.TranslationManagerEvent
import org.eclipse.scout.sdk.core.s.nls.properties.AbstractTranslationPropertiesFile
import org.eclipse.scout.sdk.core.util.Ensure.newFail
import org.eclipse.scout.sdk.core.util.Strings
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.eclipse.scout.sdk.s2i.containingModule
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment
import org.eclipse.scout.sdk.s2i.nls.TranslationManagerLoader
import org.eclipse.scout.sdk.s2i.util.isInContentOf
import java.awt.BorderLayout
import java.awt.Graphics
import java.beans.PropertyChangeListener
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.stream.Stream

class NlsEditor(val project: Project, private val m_virtualFile: VirtualFile) : UserDataHolderBase(), FileEditor {

    private val m_root = RootPanel()

    @Volatile
    private var m_reloadCheckNecessary = false

    @Volatile
    private var m_editorActive = false

    @Volatile
    private var m_scheduledReload: ScheduledFuture<*>? = null

    private var m_reloadQuestionOpen = false // only accessed in the UI thread

    private lateinit var m_manager: TranslationManager

    inner class RootPanel : JBPanel<RootPanel>(BorderLayout()) {
        private var m_first = true

        override fun paint(g: Graphics) {
            if (m_first) {
                m_first = false
                // do not schedule directly. instead, schedule after this paint. Otherwise, there might be ArrayIndexOutOfBoundsExceptions in swing.
                ApplicationManager.getApplication().invokeLater { loadManager() }
            }
            super.paint(g)
        }
    }

    private var m_content: NlsEditorContent? = null

    @Volatile
    private var m_translationSaver: TranslationSaver? = null

    private fun loadManager() {
        FileDocumentManager.getInstance().saveAllDocuments() // ensures all changes are visible to the loader.
        val module = m_virtualFile.containingModule(project)
        if (module == null) {
            onLoadError(newFail("Module of file '{}' not found.", m_virtualFile))
            return
        }
        TranslationManagerLoader.createModalLoader(module, Translations.DependencyScope.ALL, m_virtualFile)
            .withErrorHandler { onLoadError(it) }
            .withManagerCreatedHandler { onManagerCreated(it) }
            .withCancelHandler { onLoadCanceled() }
            .queue()
    }

    private fun onLoadCanceled() {
        val loadAgainLink = ActionLink(message("loading.translations.canceled")) {
            m_root.removeAll()
            m_root.repaint()
            loadManager()
        }
        m_root.add(loadAgainLink, BorderLayout.NORTH)
        m_root.revalidate()
    }

    private fun onManagerCreated(result: TranslationManagerLoader.TranslationManagerLoaderResult?) {
        if (result?.primaryStore == null) {
            m_root.add(JBLabel(message("no.translations.found")))
            m_root.revalidate()
            return
        }
        setReloadCheckNecessary(false) // it was just created
        m_manager = result.manager
        m_manager.addListener(this::onManagerChanged)
        m_translationSaver = TranslationSaver(project, m_manager).also { Disposer.register(this, it) }
        VirtualFileManager.getInstance().addAsyncFileListener(VfsListener(), this)
        val content = NlsEditorContent(project, m_manager, result.primaryStore)
        m_content = content
        m_root.add(content)
        m_root.revalidate()
        content.textFilterField().requestFocus()
    }

    private fun onManagerChanged(events: Stream<TranslationManagerEvent>) {
        val hasReload = events.anyMatch { it.type() == TranslationManagerEvent.TYPE_RELOAD }
        if (hasReload) {
            // on reload: forget about any pending reload checks
            setReloadCheckNecessary(false)

            // update primary store in content as reloading creates a new instance
            // otherwise e.g. the Excel import stores in the old instance which is never saved!
            findNewPrimaryStore()?.let { m_content?.primaryStore = it }
        } else if (isReloadCheckNecessary()) {
            scheduleReloadCheck()
        }
    }

    private fun findNewPrimaryStore(): ITranslationStore? {
        val old = m_content?.primaryStore ?: return null
        return m_manager.allStores()
            .filter { it.service().equals(old.service()) }
            .findFirst()
            .or { m_manager.primaryEditableStore() }
            .or { m_manager.allStores().findFirst() }
            .orElse(null)
    }

    private fun onLoadError(e: Throwable) = ApplicationManager.getApplication().invokeLater {
        SdkLog.warning("Error loading translations for '{}'.", m_virtualFile, e)
        val msg = Strings.escapeHtml(e.message)
        val stackTrace = Strings.normalizeNewLines(Strings.fromThrowable(e)).replace("\n", "<br>")
        val labelString = "<html>$msg<br>$stackTrace</html>"
        m_root.add(JBLabel(labelString))
        m_root.revalidate()
    }

    private fun doReloadCheck() {
        if (m_translationSaver?.isLastSaveFailed() == true) return // is checked after the next save
        setReloadCheckNecessary(false) // changes from now on require a new check
        IdeaEnvironment.computeInReadActionAsync(project) { compareWithFileSystem() }
    }

    private fun compareWithFileSystem() {
        val modificationCount = m_translationSaver?.modificationCount()
        val newManager = m_virtualFile.containingModule(project)
            ?.let { TranslationManagerLoader.createManager(it, Translations.DependencyScope.ALL, false, null) }
            ?.manager ?: return
        ApplicationManager.getApplication().invokeLater { askToReloadIfChanged(newManager, modificationCount) }
    }

    private fun askToReloadIfChanged(newManager: TranslationManager, modificationCount: Int?) {
        if (m_reloadQuestionOpen || project.isDisposed || !isValid) return
        val saver = m_translationSaver
        if (saver != null && (saver.hasUnsavedChanges() || saver.modificationCount() != modificationCount)) {
            // modified in this editor since the files were read
            setReloadCheckNecessary(true)
            scheduleReloadCheck()
            return
        }
        if (newManager.contentEquals(m_manager)) return
        if (!isEditorActive()) {
            setReloadCheckNecessary(true) // check again as soon as the editor is selected
            return
        }

        val parent = m_content
        val message = message("translations.changed.reload.question")
        val title = m_virtualFile.name
        val icon = Messages.getQuestionIcon()
        m_reloadQuestionOpen = true
        val result = try {
            if (parent == null) Messages.showYesNoDialog(project, message, title, icon) else Messages.showYesNoDialog(parent, message, title, icon)
        } finally {
            m_reloadQuestionOpen = false
        }
        setReloadCheckNecessary(false) // reload will be scheduled just afterward or user not interested in the changes
        if (result != Messages.YES) return

        FileDocumentManager.getInstance().saveAllDocuments()
        TranslationManagerLoader.scheduleManagerReload(project, m_manager)
    }

    /**
     * Checks for changes after a short delay if the editor has the focus. Otherwise, it is checked as soon as the editor is selected.
     */
    private fun scheduleReloadCheck() {
        if (!isEditorActive()) return
        m_scheduledReload?.cancel(true)
        m_scheduledReload = AppExecutorUtil.getAppScheduledExecutorService().schedule({
            m_scheduledReload = null
            if (isEditorActive()) doReloadCheck()
        }, 2, TimeUnit.SECONDS)
    }

    private inner class VfsListener : AsyncFileListener {
        override fun prepareChange(events: MutableList<out VFileEvent>): AsyncFileListener.ChangeApplier? {
            if (isReloadCheckNecessary()) return null // already known that this editor must check its dirty state. Not necessary to handle more events.
            if (events.none { isInteresting(it) }) return null

            setReloadCheckNecessary(true)
            scheduleReloadCheck()
            return null
        }

        private fun isInteresting(event: VFileEvent): Boolean {
            val path = event.path // use path here because the virtual file might be invalid (already deleted)
            val isTranslationFile = path.endsWith(AbstractTranslationPropertiesFile.FILE_SUFFIX) || path.endsWith(TextProviderService.TEXT_SERVICE_FILE_SUFFIX)
            return isTranslationFile && m_translationSaver?.isSaving() != true && event.isInContentOf(project)
        }
    }

    private fun isReloadCheckNecessary() = m_reloadCheckNecessary

    private fun setReloadCheckNecessary(checkNecessary: Boolean) {
        m_reloadCheckNecessary = checkNecessary
    }

    private fun isEditorActive() = m_editorActive

    override fun getFile() = m_virtualFile

    override fun isModified() = false

    override fun getName() = "Scout NLS"

    override fun isValid() = file.isValid

    override fun getComponent() = m_root

    override fun getPreferredFocusedComponent() = m_root

    override fun setState(state: FileEditorState) {}

    override fun selectNotify() {
        m_editorActive = true
        if (!isReloadCheckNecessary()) return // nothing to do
        doReloadCheck() // check if reload is necessary (async to not block the ui thread)
    }

    override fun deselectNotify() {
        m_editorActive = false
        m_translationSaver?.saveLater()
    }

    override fun getCurrentLocation(): FileEditorLocation? = null

    override fun getBackgroundHighlighter(): BackgroundEditorHighlighter? = null

    override fun removePropertyChangeListener(listener: PropertyChangeListener) {}

    override fun addPropertyChangeListener(listener: PropertyChangeListener) {}

    override fun dispose() {
        m_editorActive = false
        m_scheduledReload?.cancel(false)
    }
}