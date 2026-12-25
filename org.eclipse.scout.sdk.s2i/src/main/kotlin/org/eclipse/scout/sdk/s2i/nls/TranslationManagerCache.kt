/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.nls

import com.intellij.openapi.Disposable
import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vfs.AsyncFileListener
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import com.intellij.openapi.vfs.newvfs.events.VFilePropertyChangeEvent
import com.intellij.util.concurrency.AppExecutorUtil
import org.eclipse.scout.sdk.core.s.nls.TextProviderService
import org.eclipse.scout.sdk.core.s.nls.Translations.DependencyScope
import org.eclipse.scout.sdk.core.s.nls.UiTextContributor
import org.eclipse.scout.sdk.core.s.nls.manager.TranslationManager
import org.eclipse.scout.sdk.core.s.nls.properties.AbstractTranslationPropertiesFile
import org.eclipse.scout.sdk.core.util.TtlCache
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment.Factory.computeInReadAction
import org.eclipse.scout.sdk.s2i.nls.TranslationManagerLoader.computeManager
import org.eclipse.scout.sdk.s2i.nls.TranslationManagerLoader.computeUiTextKeys
import org.eclipse.scout.sdk.s2i.util.isDirectoryEvent
import org.eclipse.scout.sdk.s2i.util.isInContentOf
import org.eclipse.scout.sdk.s2i.util.isStructureChange
import java.nio.file.Path
import java.util.concurrent.TimeUnit

@Service(Service.Level.PROJECT)
class TranslationManagerCache(val project: Project) : Disposable {

    companion object {
        /**
         * @return a cache key to be used for a [TranslationManager].
         */
        fun createCacheKey(modulePath: Path, scope: DependencyScope?) = modulePath to scope

    }

    private val m_cache = TtlCache<Pair<Path, DependencyScope?>, TranslationManager>(2, TimeUnit.HOURS, AppExecutorUtil.getAppScheduledExecutorService())
    private val m_uiTextKeysCache = TtlCache<Path, Set<String>>(2, TimeUnit.HOURS, AppExecutorUtil.getAppScheduledExecutorService())

    init {
        VirtualFileManager.getInstance().addAsyncFileListener(TranslationFileListener(), this)
    }

    /**
     * If the computation fails or is canceled, the exception is thrown and nothing is cached.
     *
     * @param modulePath The [Path] to the root of the module (the directory where the pom.xml of the module can be found).
     * @param scope An optional [DependencyScope] for which the cache should be created. If it is null, [DependencyScope.ALL] is used.
     * @return The [TranslationManager] for the module and scope given or null if no manager can be created for the module given (e.g. if it is no Scout module).
     */
    fun getOrCreateManager(modulePath: Path, scope: DependencyScope?): TranslationManager? = computeInReadAction(project) {
        m_cache.computeIfAbsent(createCacheKey(modulePath, scope)) {
            computeManager(project, modulePath, scope)
        }
    }

    /**
     * @param modulePath The [Path] to the root of the module (the directory where the pom.xml of the module can be found).
     * @param scope An optional [DependencyScope] for which the cache should be created. If it is null, [DependencyScope.ALL] is used.
     * @return The [TranslationManager] for the module and scope given or null if no manager exists in this cache yet.
     */
    fun get(modulePath: Path, scope: DependencyScope?): TranslationManager? {
        val key = createCacheKey(modulePath, scope)
        return m_cache.get(key)
    }

    /**
     * Puts the manager given into the cache. An existing entry may be replaced.
     * @param modulePath The [Path] to the root of the module (the directory where the pom.xml of the module can be found).
     * @param scope An optional [DependencyScope] for which the cache should be created. If it is null, [DependencyScope.ALL] is used.
     * @param manager The [TranslationManager] to store.
     * @return the previous [TranslationManager] associated with the path and scope, or null if there was no mapping before.
     */
    fun putManager(modulePath: Path, scope: DependencyScope?, manager: TranslationManager?): TranslationManager? =
        m_cache.put(createCacheKey(modulePath, scope), manager)

    /**
     * If the computation fails or is canceled, the exception is thrown and nothing is cached.
     *
     * @param modulePath The [Path] to the root of the Node module (the directory where the package.json of the module can be found).
     * @return The translation keys available in the browser for the module given.
     */
    fun getOrCreateUiTextKeys(modulePath: Path): Set<String> = computeInReadAction(project) {
        m_uiTextKeysCache.computeIfAbsent(modulePath) {
            computeUiTextKeys(project, modulePath)
        }
    }

    /**
     * Removes all managers and text keys from the cache.
     */
    fun clear() {
        m_cache.clear()
        m_uiTextKeysCache.clear()
    }

    override fun dispose() {
        Disposer.dispose(this)
        clear()
    }

    /**
     * Clears the cache if files containing translations change on the file system. This includes saved documents and external changes.
     */
    private inner class TranslationFileListener : AsyncFileListener {
        override fun prepareChange(events: List<VFileEvent>): AsyncFileListener.ChangeApplier? {
            if (events.none { isRelevant(it) }) return null
            return object : AsyncFileListener.ChangeApplier {
                override fun afterVfsChange() = clear()
            }
        }

        private fun isRelevant(event: VFileEvent) = (isTranslationFile(event) || isDirectoryStructureChange(event)) && event.isInContentOf(project)

        private fun isDirectoryStructureChange(event: VFileEvent) = event.isStructureChange() && event.isDirectoryEvent()

        private fun isTranslationFile(event: VFileEvent) = isTranslationFile(event.path) || (event is VFilePropertyChangeEvent && isTranslationFile(event.newPath))

        private fun isTranslationFile(path: String) = path.endsWith(AbstractTranslationPropertiesFile.FILE_SUFFIX)
                || path.endsWith(TextProviderService.TEXT_SERVICE_FILE_SUFFIX)
                || path.endsWith(UiTextContributor.UI_TEXT_CONTRIBUTOR_FILE_SUFFIX)
    }
}
