/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.derived

import com.intellij.openapi.editor.Document
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileDocumentManagerListener
import com.intellij.openapi.progress.util.ProgressIndicatorUtils.computeWithLockAndCheckingCanceled
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.search.SearchScope
import com.intellij.util.ConcurrencyUtil
import com.intellij.util.concurrency.AppExecutorUtil
import com.intellij.util.messages.MessageBusConnection
import org.eclipse.scout.sdk.core.log.SdkLog
import org.eclipse.scout.sdk.core.s.environment.IFuture
import org.eclipse.scout.sdk.core.util.DelayedBuffer
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.eclipse.scout.sdk.s2i.environment.IdeaProgress
import org.eclipse.scout.sdk.s2i.environment.OperationTask
import org.eclipse.scout.sdk.s2i.environment.reportErrors
import org.eclipse.scout.sdk.s2i.resolveLocalPath
import org.eclipse.scout.sdk.s2i.settings.ScoutSettings
import org.eclipse.scout.sdk.s2i.settings.ScoutSettingsHelper
import org.eclipse.scout.sdk.s2i.settings.SettingsChangedListener
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock

class DerivedResourceManagerImplementor @JvmOverloads constructor(val project: Project, silentTimeMillis: Long = 2_000) : DerivedResourceManager, SettingsChangedListener {

    private val m_updateHandlerFactories = ConcurrentHashMap<Class<*>, DerivedResourceHandlerFactory>() // use a map so that there is always only one factory of the same type
    private val m_updateLocks = ConcurrentHashMap<Class<*>, ReentrantLock>()
    private val m_filesBeingWritten = ConcurrentHashMap.newKeySet<Path>()
    private val m_delayedProcessor = DelayedBuffer(silentTimeMillis, TimeUnit.MILLISECONDS, AppExecutorUtil.getAppScheduledExecutorService(), true) { files: List<VirtualFile> ->
        trigger(GlobalSearchScope.filesWithoutLibrariesScope(project, files.filter { it.isValid }.distinct()))
    }
    private var m_busConnection: MessageBusConnection? = null

    override fun start() {
        ScoutSettingsHelper.addListener(this)
        updateSubscription()
    }

    override fun dispose() {
        unsubscribe()
        ScoutSettingsHelper.removeListener(this)
        m_updateHandlerFactories.clear()
    }

    override fun changed(key: String, oldVal: String?, newVal: String?) {
        if (ScoutSettings.KEY_AUTO_UPDATE_DERIVED_RESOURCES == key) {
            updateSubscription()
        }
    }

    private fun subscribe() = synchronized(this) {
        if (m_busConnection != null) {
            return@synchronized
        }
        m_busConnection = project.messageBus.connect()
        m_busConnection?.subscribe(FileDocumentManagerListener.TOPIC, DocumentSyncListener())
    }

    private fun unsubscribe() = synchronized(this) {
        m_busConnection?.disconnect()
        m_busConnection = null
    }

    private fun updateSubscription() {
        if (isAutoUpdateDerivedResources()) {
            subscribe()
        } else {
            unsubscribe()
        }
    }

    override fun isAutoUpdateDerivedResources(): Boolean = ScoutSettingsHelper.isAutoUpdateDerivedResources(project)

    override fun trigger(scope: SearchScope) {
        SdkLog.debug("Derived resource update event for scope $scope")
        if (!project.isInitialized) return
        if (SearchScope.isEmptyScope(scope)) return
        val title = message("update.derived.resources")
        scheduleUpdate(title, message("error.updating.derived.resources"), javaClass) { progress ->
            DerivedResourceUpdate(project, title, m_updateHandlerFactories.values, progress, m_filesBeingWritten).run(scope)
        }
    }

    override fun scheduleUpdate(scope: SearchScope, factory: DerivedResourceHandlerFactory, title: String, errorMessage: String) =
        scheduleUpdate(title, errorMessage, factory.javaClass) { progress ->
            DerivedResourceUpdate(project, title, listOf(factory), progress).run(scope)
        }

    /**
     * @param lockKey Updates having the same key are executed one after the other.
     */
    private fun scheduleUpdate(title: String, errorMessage: String, lockKey: Class<*>, update: (IdeaProgress) -> Unit): IFuture<Unit> =
        OperationTask(title, project) { progress ->
            val lock = m_updateLocks.computeIfAbsent(lockKey) { ReentrantLock() }
            computeWithLockAndCheckingCanceled<Unit, RuntimeException>(lock, ConcurrencyUtil.DEFAULT_TIMEOUT_MS.toInt(), TimeUnit.MILLISECONDS) {
                PsiDocumentManager.getInstance(project).commitAndRunReadAction { } // waits until the last changes of the user are available
                val start = System.currentTimeMillis()
                update(progress)
                SdkLog.debug("{} took {}ms", title, System.currentTimeMillis() - start)
            }
        }
            .schedule<Unit>()
            .reportErrors(errorMessage)

    override fun addDerivedResourceHandlerFactory(factory: DerivedResourceHandlerFactory) {
        m_updateHandlerFactories[factory::class.java] = factory
    }

    override fun removeDerivedResourceHandlerFactory(factory: DerivedResourceHandlerFactory): Boolean = m_updateHandlerFactories.remove(factory::class.java) != null

    private inner class DocumentSyncListener : FileDocumentManagerListener {
        override fun fileContentReloaded(file: VirtualFile, document: Document) {
            if (m_filesBeingWritten.isNotEmpty() && file.resolveLocalPath() in m_filesBeingWritten) return // written by a running update
            if (ProjectFileIndex.getInstance(project).isInContent(file)) {
                // batch process consecutive file events
                m_delayedProcessor.submit(file)
            }
        }

        override fun beforeDocumentSaving(document: Document) {
            val file = FileDocumentManager.getInstance().getFile(document) ?: return
            fileContentReloaded(file, document)
        }
    }
}
