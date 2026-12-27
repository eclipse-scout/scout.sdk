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
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.util.ProgressIndicatorUtils.computeWithLockAndCheckingCanceled
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.search.GlobalSearchScope.fileScope
import com.intellij.psi.search.SearchScope
import com.intellij.util.ConcurrencyUtil
import com.intellij.util.concurrency.AppExecutorUtil
import com.intellij.util.messages.MessageBusConnection
import org.eclipse.scout.sdk.core.java.JavaTypes
import org.eclipse.scout.sdk.core.log.SdkLog
import org.eclipse.scout.sdk.core.s.derived.IDerivedResourceHandler
import org.eclipse.scout.sdk.core.s.environment.IFuture
import org.eclipse.scout.sdk.core.s.environment.IProgress
import org.eclipse.scout.sdk.core.s.environment.SdkFuture
import org.eclipse.scout.sdk.core.util.DelayedBuffer
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment.Factory.callInIdeaEnvironment
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment.Factory.computeInReadAction
import org.eclipse.scout.sdk.s2i.environment.IdeaProgress
import org.eclipse.scout.sdk.s2i.environment.TransactionManager
import org.eclipse.scout.sdk.s2i.environment.TransactionManager.Companion.callInExistingTransaction
import org.eclipse.scout.sdk.s2i.environment.reportErrors
import org.eclipse.scout.sdk.s2i.settings.ScoutSettings
import org.eclipse.scout.sdk.s2i.settings.ScoutSettingsHelper
import org.eclipse.scout.sdk.s2i.settings.SettingsChangedListener
import java.util.Collections.emptyList
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock

class DerivedResourceManagerImplementor(val project: Project) : DerivedResourceManager, SettingsChangedListener {

    private val m_updateHandlerFactories = ConcurrentHashMap<Class<*>, DerivedResourceHandlerFactory>() // use a map so that there is always only one factory of the same type
    private val m_updateLock = ReentrantLock()
    private val m_delayedProcessor = DelayedBuffer(2, TimeUnit.SECONDS, AppExecutorUtil.getAppScheduledExecutorService(), true) { events ->
        if (!project.isInitialized || events.isEmpty()) return@DelayedBuffer
        val unionScope = union(events)
        trigger(unionScope)
    }
    private var m_busConnection: MessageBusConnection? = null

    override fun start() {
        addDerivedResourceHandlerFactory(DtoUpdateHandlerFactory())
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
        scheduleUpdate(scope)
    }

    private fun union(events: List<SearchScope>): SearchScope {
        var union = GlobalSearchScope.EMPTY_SCOPE
        for (scope in events) {
            union = union.union(scope)
        }
        return union
    }

    private fun scheduleUpdate(scope: SearchScope): IFuture<Unit> = callInIdeaEnvironment(project, message("update.derived.resources")) { env, progress ->
        try {
            performUpdateAsync(scope, env, progress)
        } catch (e: Throwable) {
            SdkLog.warning("Derived resource update for scope '{}' failed.", scope, e)
        }
    }.reportErrors(message("error.updating.derived.resources"))

    private fun performUpdateAsync(scope: SearchScope, env: IdeaEnvironment, progress: IdeaProgress) {
        // only one at a time
        computeWithLockAndCheckingCanceled<Unit, RuntimeException>(m_updateLock, ConcurrencyUtil.DEFAULT_TIMEOUT_MS.toInt(), TimeUnit.MILLISECONDS) {
            performUpdate(scope, env, progress)
        }
    }

    private fun performUpdate(scope: SearchScope, env: IdeaEnvironment, progress: IdeaProgress) {
        SdkLog.debug("Check for derived resource updates in scope $scope")
        val start = System.currentTimeMillis()
        val handlers = m_updateHandlerFactories.values.flatMap { executeDerivedResourceHandlerFactory(it, scope, progress.indicator) }
        SdkLog.debug("Derived resource handler creation took {}ms. Number of created handlers: {}", System.currentTimeMillis() - start, handlers.size)
        if (handlers.isNotEmpty() && !progress.indicator.isCanceled) {
            executeAllHandlersAndWait(handlers, env, progress)
        }
    }

    private fun executeDerivedResourceHandlerFactory(factory: DerivedResourceHandlerFactory, scope: SearchScope, indicator: ProgressIndicator) = computeInReadAction(project) {
        factory.createHandlersFor(scope, project, indicator).toList() // create a list (terminal operation) so that the factory is executed here!
    }

    override fun addDerivedResourceHandlerFactory(factory: DerivedResourceHandlerFactory) {
        m_updateHandlerFactories[factory::class.java] = factory
    }

    override fun removeDerivedResourceHandlerFactory(factory: DerivedResourceHandlerFactory): Boolean = m_updateHandlerFactories.remove(factory::class.java) != null

    private fun executeAllHandlersAndWait(handlers: List<IDerivedResourceHandler>, env: IdeaEnvironment, progress: IdeaProgress) {
        val workForHandler = 1000
        val start = System.currentTimeMillis()
        val transaction = TransactionManager.current()
        val runningFileWrites = ConcurrentLinkedQueue<IFuture<*>>()
        val indicator = progress.indicator
        progress.init(handlers.size * workForHandler, message("update.derived.resources"))

        handlers.forEach {
            try {
                if (indicator.isCanceled) {
                    return@forEach
                }
                indicator.text2 = it.toString()
                runningFileWrites.addAll(executeHandler(it, transaction, env, progress.newChild(workForHandler)))
                commitTransactionIfNecessary(transaction, runningFileWrites, indicator)
            } catch (t: Throwable) {
                indicator.cancel() // fatal error: abort all
                SdkLog.error("Fatal error while: {}", it, t)
            }
        }

        // wait for the remaining file writes to participate in the current transaction.
        // The failure of a single file does not fail the whole transaction, therefore only log the failed writes.
        SdkFuture.awaitAllLoggingOnError(runningFileWrites)

        if (handlers.size > 1) {
            SdkLog.debug("All derived resource handlers took {}ms", System.currentTimeMillis() - start)
        }
    }

    private fun executeHandler(handler: IDerivedResourceHandler, transaction: TransactionManager, env: IdeaEnvironment, progress: IProgress): Collection<IFuture<*>> {
        val start = System.currentTimeMillis()

        try {
            return callInExistingTransaction(transaction) {
                SdkLog.debug("About to execute derived resource handler: {}", handler)
                handler.apply(env, progress)
            }
        } catch (e: Exception) {
            // log the exception but continue processing. The failure of one handler does not abort the transaction
            SdkLog.error("Error while: {}", handler, e)
        } finally {
            SdkLog.info("Derived resource handler took {}ms to execute: {}", System.currentTimeMillis() - start, handler)
        }
        return emptyList()
    }

    private fun commitTransactionIfNecessary(transaction: TransactionManager, runningFileWrites: MutableCollection<IFuture<*>>, indicator: ProgressIndicator) {
        if (indicator.isCanceled) {
            return
        }

        // to save memory the running transaction is committed in chunk blocks
        // bigger chunks are faster (fewer events in the IDE) but require more memory to store the transaction members
        val chunkSize = TransactionManager.BULK_UPDATE_LIMIT
        if (transaction.size() < chunkSize) {
            return
        }

        SdkFuture.awaitAllLoggingOnError(runningFileWrites)
        runningFileWrites.clear()

        SdkLog.debug("Derived resource update transaction chunk size reached. Performing intermediate commit.")
        transaction.checkpoint(null)
    }

    private inner class DocumentSyncListener : FileDocumentManagerListener {
        override fun fileContentReloaded(file: VirtualFile, document: Document) {
            if (JavaTypes.JAVA_FILE_EXTENSION == file.extension && ProjectFileIndex.getInstance(project).isInContent(file)) {
                // batch process consecutive file events
                m_delayedProcessor.submit(fileScope(project, file))
            }
        }

        override fun beforeDocumentSaving(document: Document) {
            val file = FileDocumentManager.getInstance().getFile(document) ?: return
            fileContentReloaded(file, document)
        }
    }
}
