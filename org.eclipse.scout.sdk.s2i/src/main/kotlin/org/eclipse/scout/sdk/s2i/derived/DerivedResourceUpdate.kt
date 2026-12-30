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
package org.eclipse.scout.sdk.s2i.derived

import com.intellij.concurrency.SensitiveProgressWrapper
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.util.ProgressIndicatorUtils.awaitWithCheckCanceled
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.refreshAndFindVirtualFileOrDirectory
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.search.SearchScope
import com.intellij.util.concurrency.AppExecutorUtil
import org.eclipse.scout.sdk.core.log.SdkLog
import org.eclipse.scout.sdk.core.s.derived.IDerivedResourceHandler
import org.eclipse.scout.sdk.core.s.environment.IFuture
import org.eclipse.scout.sdk.core.s.environment.SdkFuture
import org.eclipse.scout.sdk.core.util.SdkException
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.eclipse.scout.sdk.s2i.environment.FileWriter
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment.Factory.computeInReadAction
import org.eclipse.scout.sdk.s2i.environment.IdeaProgress
import org.eclipse.scout.sdk.s2i.environment.TransactionManager
import org.eclipse.scout.sdk.s2i.environment.TransactionManager.Companion.callInExistingTransaction
import org.eclipse.scout.sdk.s2i.environment.TransactionManager.Companion.callInNewTransaction
import org.eclipse.scout.sdk.s2i.environment.TransactionManager.Companion.makeWritable
import org.eclipse.scout.sdk.s2i.environment.TransactionMember
import java.nio.file.Path
import java.util.concurrent.Callable
import java.util.concurrent.CompletionException
import java.util.concurrent.ExecutionException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.jvm.optionals.getOrNull

/**
 * Updates the derived resources of a scope and all resources depending on them.
 *
 * The handlers are executed in rounds: All handlers of a round are executed in parallel, then the changed files are written. The next round contains the handlers that
 * depend on a changed file and the ones that failed. The update is complete if there is nothing left to execute.
 *
 * @param m_title The name of the update shown to the user, e.g. to undo it.
 * @param m_filesBeingWritten Contains the files while they are written by this update.
 */
internal class DerivedResourceUpdate(
    private val m_project: Project,
    private val m_title: String,
    private val m_factories: Collection<DerivedResourceHandlerFactory>,
    private val m_progress: IdeaProgress,
    private val m_filesBeingWritten: MutableSet<Path> = HashSet()
) {

    companion object {
        private const val NUM_WORKERS = 4
        private const val MAX_ITEMS_PER_ENVIRONMENT = 250 // limits the memory consumption
        private const val MAX_ITEMS_WITH_PENDING_FILES = 50 // limits the number of files formatted at the same time
        private const val MAX_FILES_PER_COMMIT = 10 // limits the duration of a write action in the UI thread
        private const val MAX_ROUNDS = 10
        private const val MAX_ATTEMPTS = 3
        private const val MAX_FAILURES_IN_MESSAGE = 10
        private val EXECUTOR = AppExecutorUtil.createBoundedApplicationPoolExecutor("Derived Resource Update", NUM_WORKERS)
    }

    private val m_indicator = m_progress.indicator
    private val m_producers = HashMap<Path, MutableMap<Any, Producer>>() // by key of the item
    private val m_writtenFiles = HashSet<Path>()
    private val m_readOnlyFiles = HashSet<Path>()
    private val m_completionHandlers = LinkedHashSet<IDerivedResourceHandler>()
    private val m_failures = LinkedHashMap<Any, Failure>()
    private val m_attempts = HashMap<Any, Int>()

    fun run(scope: SearchScope) {
        m_progress.init(100, message("search.files.to.update"))
        val items = searchItems(scope)
        m_progress.worked(5)
        executeUntilStable(items, m_progress.newChild(85)) { changedFiles ->
            if (changedFiles.isEmpty()) return@executeUntilStable emptyList()
            showProgress(message("search.dependent.files"), "")
            findDependentItems(changedFiles)
        }

        val completionItems = m_completionHandlers.map { DerivedResourceItem(it) }
        val completionProgress = m_progress.newChild(10).init(completionItems.size, null)
        completionItems.forEach { item ->
            // repeated after a change so that the handler can detect that the change has been written
            executeUntilStable(listOf(item), completionProgress.newChild(1)) { changedFiles -> if (changedFiles.isEmpty()) emptyList() else listOf(item) }
            item.handler.updateCompleted()
        }
        reportAmbiguousFiles()
        reportFailures()
    }

    private fun executeUntilStable(initialItems: List<DerivedResourceItem>, progress: IdeaProgress, dependentItems: (Set<Path>) -> List<DerivedResourceItem>) {
        progress.init(100, null)
        var remainingWork = 100
        var items = initialItems
        var round = 0
        while (items.isNotEmpty()) {
            round++
            if (round > MAX_ROUNDS) {
                SdkLog.warning("Files still change after {} updates: {}", MAX_ROUNDS, items.take(MAX_FAILURES_IN_MESSAGE))
                return
            }
            SdkLog.debug("Derived resource update round {} with {} handlers.", round, items.size)
            val work = remainingWork * 3 / 4
            remainingWork -= work
            val changedFiles = executeRound(items, progress.newChild(work))
            items = (dependentItems(changedFiles) + itemsToRetry()).distinctBy { it.key }
        }
    }

    /**
     * @return The files that have been changed.
     */
    private fun executeRound(items: List<DerivedResourceItem>, progress: IdeaProgress): Set<Path> {
        progress.init(100, null)
        val handlerProgress = progress.newChild(70).init(items.size, null)
        val numStarted = AtomicInteger()
        val groups = items.groupBy { it.moduleName }.values
            .flatMap { it.chunked(MAX_ITEMS_PER_ENVIRONMENT) }
            .sortedByDescending { it.size }
        val results = computeInParallel(groups) { group ->
            executeGroup(group) {
                synchronized(handlerProgress) {
                    showProgress(message("update.x.of.y", numStarted.incrementAndGet(), items.size), it.description)
                    handlerProgress.worked(1)
                }
            }
        }

        val executedKeys = items.mapTo(HashSet()) { it.key }
        m_failures.keys.removeAll(executedKeys)
        m_producers.values.forEach { it.keys.removeAll(executedKeys) }
        results.flatMap { it.createdHashes.entries }.forEach { (file, hashByItem) ->
            val producers = m_producers.computeIfAbsent(file) { LinkedHashMap() }
            hashByItem.forEach { (item, hash) -> producers[item.key] = Producer(item, hash) }
        }
        items.mapNotNullTo(m_completionHandlers) { it.handler.completionHandler().getOrNull() }
        results.forEach { result -> result.errors.forEach { (item, error) -> addFailure(item, error) } }
        val changedFiles = write(results.flatMap { it.writers }, progress.newChild(30))
        commit(results.flatMap { it.otherMembers })
        return changedFiles
    }

    private fun showProgress(text: String, details: String) {
        m_indicator.text = text
        m_indicator.text2 = details
    }

    private fun <T, R> computeInParallel(elements: List<T>, task: (T) -> R): List<R> {
        val futures = elements.map { element ->
            EXECUTOR.submit(Callable {
                computeWithOwnProgress { task(element) }
            })
        }
        try {
            return futures.map { awaitWithCheckCanceled(it, m_indicator) }
        } finally {
            futures.forEach { it.cancel(false) } // skips groups not started yet if canceled or failed, no effect if already completed
        }
    }

    private fun <T> computeWithOwnProgress(task: () -> T): T = ProgressManager.getInstance().runProcess<T>({ task() }, ChildIndicator(m_indicator))

    private fun executeGroup(items: List<DerivedResourceItem>, onStart: (DerivedResourceItem) -> Unit): GroupResult {
        val transaction = TransactionManager(m_project)
        val errors = LinkedHashMap<DerivedResourceItem, Throwable>()
        val futures = ArrayList<IFuture<*>>()
        return DerivedResourceEnvironment(m_project).use { env ->
            try {
                callInExistingTransaction(transaction) {
                    items.chunked(MAX_ITEMS_WITH_PENDING_FILES).forEach { chunk ->
                        val futuresByItem = chunk.map { item ->
                            onStart(item)
                            env.currentItem = item
                            val itemFutures = ArrayList<IFuture<*>>()
                            collectError(item, errors) { itemFutures.addAll(item.handler.apply(env, IdeaProgress.empty())) }
                            futures.addAll(itemFutures)
                            item to itemFutures
                        }
                        futuresByItem.forEach { (item, itemFutures) -> itemFutures.forEach { collectError(item, errors) { awaitTask(it) } } }
                    }
                }
            } finally {
                futures.forEach { it.cancel(false) } // no effect if already completed
            }
            val members = transaction.members()
            val writers = members
                .filterIsInstance<FileWriter>()
                .map { DerivedResourceWriter(it, env.outputOf(it.file())) }
                .filter { it.isChanged }
            GroupResult(writers, members.filterNot { it is FileWriter }, env.createdHashes(), errors)
        }
    }

    /**
     * Waits until the task is completed or this update is canceled.
     */
    private fun awaitTask(task: IFuture<*>) {
        try {
            awaitWithCheckCanceled(task, m_indicator)
        } catch (e: RuntimeException) {
            throw (e.cause as? ExecutionException)?.cause ?: e
        }
    }

    private fun collectError(item: DerivedResourceItem, errors: MutableMap<DerivedResourceItem, Throwable>, task: () -> Unit) {
        ProgressManager.checkCanceled()
        try {
            task()
        } catch (e: Throwable) {
            ProgressManager.checkCanceled()
            if (m_project.isDisposed) throw e
            errors[item] = (e as? CompletionException)?.cause ?: e
        }
    }

    /**
     * @return The files that have been changed.
     */
    private fun write(allWriters: List<DerivedResourceWriter>, progress: IdeaProgress): Set<Path> {
        val changedWriters = allWriters.associateBy { it.file() }.values
            .filterNot { it.file() in m_writtenFiles && isAmbiguous(it.file()) } // otherwise the content would change in each round
        val writers = removeReadOnlyFiles(changedWriters)
        val changedFiles = LinkedHashSet<Path>()
        progress.init(writers.size, null)
        writers.chunked(MAX_FILES_PER_COMMIT).forEachIndexed { index, chunk ->
            m_indicator.checkCanceled()
            showProgress(message("write.file.x.of.y", index * MAX_FILES_PER_COMMIT + chunk.size, writers.size), chunk.joinToString { it.file().fileName.toString() })
            commit(chunk)
            chunk.filter { checkWritten(it) }.mapTo(changedFiles) { it.file() }
            progress.worked(chunk.size)
        }
        return changedFiles
    }

    /**
     * Makes all files writable at once because this might ask the user.
     * @return The writers whose file is writable. All others are reported as failure.
     */
    private fun removeReadOnlyFiles(writers: List<DerivedResourceWriter>): List<DerivedResourceWriter> {
        val fileByWriter = writers
            .filterNot { it.file() in m_readOnlyFiles }
            .associateWith { it.file().refreshAndFindVirtualFileOrDirectory() }
        val readOnlyFiles = makeWritable(m_project, fileByWriter.values.filterNotNull())?.readonlyFiles.orEmpty().toSet()
        fileByWriter.filterValues { it in readOnlyFiles }.keys.mapTo(m_readOnlyFiles) { it.file() }
        val (readOnly, writable) = writers.partition { it.file() in m_readOnlyFiles }
        readOnly.forEach { addFailure(it, "error.file.not.written", false) }
        return writable
    }

    private fun commit(members: List<TransactionMember>) {
        if (members.isEmpty()) return
        val files = members.mapTo(HashSet()) { it.file() }
        m_filesBeingWritten.addAll(files)
        try {
            callInNewTransaction(m_project, m_title) {
                members.forEach { TransactionManager.current().register(it) }
            }
        } finally {
            m_filesBeingWritten.removeAll(files)
        }
    }

    /**
     * Schedules the producers of the file again if the file does not have the expected content.
     * @return true if the content of the file has been changed by this update or by the user.
     */
    private fun checkWritten(writer: DerivedResourceWriter): Boolean {
        if (writer.state == DerivedResourceWriter.State.WRITTEN && writer.isSaved()) {
            m_writtenFiles.add(writer.file())
            return true
        }
        if (writer.state == DerivedResourceWriter.State.PENDING) {
            addFailure(writer, "error.file.not.written", false)
            return false
        }
        synchronizeFile(writer.file(), m_project)
        addFailure(writer, if (writer.state == DerivedResourceWriter.State.CONFLICT) "error.file.changed.concurrently" else "error.file.not.written")
        return true
    }

    private fun addFailure(writer: DerivedResourceWriter, messageKey: String, retry: Boolean = true) =
        writer.producers.forEach { addFailure(it, SdkException(message(messageKey, writer.file())), retry) }

    private fun addFailure(item: DerivedResourceItem, error: Throwable, retry: Boolean = true) {
        val attempts = countAttempt(item.key)
        m_failures[item.key] = Failure(item, error, retry && attempts < MAX_ATTEMPTS)
    }

    private fun countAttempt(key: Any) = m_attempts.merge(key, 1, Int::plus) ?: 1

    /**
     * @return true if the items creating the file do not agree on its content.
     */
    private fun isAmbiguous(file: Path) = m_producers[file].orEmpty().values.distinctBy { it.hash }.size > 1

    /**
     * @return The handlers whose latest execution created the [file].
     */
    private fun handlersCreating(file: Path) = m_producers[file].orEmpty().values.map { it.item.handler }

    private fun itemsToRetry(): List<DerivedResourceItem> {
        val attemptsByAmbiguousFile = m_producers.keys.filter { isAmbiguous(it) }.associateWith { countAttempt(it) }
        val ambiguousItems = attemptsByAmbiguousFile
            .filterValues { it < MAX_ATTEMPTS } // might be based on an outdated source
            .keys.flatMap { file -> m_producers.getValue(file).values.map { it.item } }
        val items = (m_failures.values.filter { it.retry }.map { it.item } + ambiguousItems).distinctBy { it.key }
        if (items.isEmpty()) return emptyList()
        val (valid, invalid) = computeInReadAction(m_project) { items.partition { it.source?.isValid() ?: true } }
        val invalidKeys = invalid.mapTo(HashSet()) { it.key }
        return valid + searchItems(invalid.mapNotNull { item -> item.file?.takeIf { it.isValid } }).filter { it.key in invalidKeys }
    }

    private fun reportAmbiguousFiles() {
        val files = m_producers.keys.filter { isAmbiguous(it) }.sorted()
        if (files.isEmpty()) return
        val messages = files.take(MAX_FAILURES_IN_MESSAGE).map { file ->
            message("derived.resource.ambiguous", file.fileName, m_producers.getValue(file).values.map { it.item.name }.sorted().joinToString())
        }
        val suffix = if (files.size > MAX_FAILURES_IN_MESSAGE) "\n..." else ""
        SdkLog.warning(messages.joinToString("\n") + suffix)
    }

    private fun reportFailures() {
        if (m_failures.isEmpty()) return
        val items = m_failures.values.take(MAX_FAILURES_IN_MESSAGE).joinToString { it.item.description }
        val suffix = if (m_failures.size > MAX_FAILURES_IN_MESSAGE) ", ..." else ""
        SdkLog.error(message("error.updating.x", m_failures.size, items + suffix), SdkFuture.CompositeException(m_failures.values.map { it.error }))
    }

    private fun searchItems(files: Collection<VirtualFile>, factories: Collection<DerivedResourceHandlerFactory> = m_factories) =
        if (files.isEmpty()) emptyList() else searchItems(GlobalSearchScope.filesWithoutLibrariesScope(m_project, files), factories)

    private fun searchItems(scope: SearchScope, factories: Collection<DerivedResourceHandlerFactory> = m_factories): List<DerivedResourceItem> {
        val start = System.currentTimeMillis()
        val items = factories
            .flatMap { factory ->
                computeWithRetry { indicator ->
                    factory.createHandlersFor(scope, m_project, indicator)
                        .map { computeInReadAction(m_project) { DerivedResourceItem(it) } }
                        .toList() // terminal operation so that the handlers are created here
                }
            }
            .distinctBy { it.key }
        SdkLog.debug("Derived resource handler creation took {}ms. Number of created handlers: {}", System.currentTimeMillis() - start, items.size)
        return items
    }

    /**
     * Repeats the [task] if it fails because the index might temporarily not match the files just written.
     */
    private fun <T> computeWithRetry(task: (ProgressIndicator) -> T): T = computeWithOwnProgress {
        val indicator = ProgressManager.getInstance().progressIndicator
        repeat(MAX_ATTEMPTS - 1) {
            try {
                return@computeWithOwnProgress task(indicator)
            } catch (e: RuntimeException) {
                m_indicator.checkCanceled()
                if (m_project.isDisposed) throw e
                SdkLog.info("Search for derived resources failed and will be repeated: {}", e.toString())
            }
        }
        task(indicator)
    }

    /**
     * Finds the items in the project that might create a different result because of the already changed files.
     * @param changedFiles The files that have been changed by this update. Is never empty.
     */
    private fun findDependentItems(changedFiles: Set<Path>): List<DerivedResourceItem> {
        val handlersByFile = changedFiles.associateWith { handlersCreating(it) }
        return m_factories
            .groupBy { it.dependentSourceSearch }
            .flatMap { (dependentSourceSearch, factories) ->
                val changedFilesByDependentSource = computeWithRetry { dependentSourceSearch.search(handlersByFile, m_project, it) }
                factories.flatMap { factory ->
                    searchItems(changedFilesByDependentSource.keys, listOf(factory)).filter { item ->
                        changedFilesByDependentSource[item.file].orEmpty().any { factory.isDependentOnOwnFiles || item.key !in m_producers[it].orEmpty() }
                    }
                }
            }
    }

    /**
     * Is canceled together with its parent but does not change the text and the fraction of it.
     */
    private class ChildIndicator(parent: ProgressIndicator) : SensitiveProgressWrapper(parent) {
        override fun setText(text: String?) {}
        override fun setText2(text: String?) {}
        override fun setFraction(fraction: Double) {}
        override fun setIndeterminate(indeterminate: Boolean) {}
    }

    /**
     * @param otherMembers All members that do not write a file, e.g. because they delete it.
     */
    private class GroupResult(val writers: List<DerivedResourceWriter>, val otherMembers: List<TransactionMember>, val createdHashes: Map<Path, Map<DerivedResourceItem, Int>>, val errors: Map<DerivedResourceItem, Throwable>)

    private class Producer(val item: DerivedResourceItem, val hash: Int)

    private class Failure(val item: DerivedResourceItem, val error: Throwable, val retry: Boolean)
}
