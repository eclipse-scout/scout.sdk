/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.classid

import com.intellij.ide.highlighter.JavaFileType
import com.intellij.lang.java.JavaLanguage
import com.intellij.openapi.module.Module
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.openapi.vfs.AsyncFileListener
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.openapi.vfs.newvfs.events.VFileContentChangeEvent
import com.intellij.openapi.vfs.newvfs.events.VFileCopyEvent
import com.intellij.openapi.vfs.newvfs.events.VFileDeleteEvent
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import com.intellij.openapi.vfs.newvfs.events.VFileMoveEvent
import com.intellij.openapi.vfs.newvfs.events.VFilePropertyChangeEvent
import com.intellij.psi.*
import com.intellij.psi.impl.java.stubs.index.JavaStubIndexKeys
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.stubs.StubIndex
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.concurrency.AppExecutorUtil
import org.eclipse.scout.sdk.core.java.JavaTypes
import org.eclipse.scout.sdk.core.log.SdkLog
import org.eclipse.scout.sdk.core.s.dto.AbstractDtoGenerator
import org.eclipse.scout.sdk.core.s.environment.SdkFuture
import org.eclipse.scout.sdk.core.s.java.apidef.IScoutApi
import org.eclipse.scout.sdk.core.s.java.apidef.ScoutApi
import org.eclipse.scout.sdk.core.util.DelayedBuffer
import org.eclipse.scout.sdk.s2i.containingModule
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment.Factory.computeInReadAction
import org.eclipse.scout.sdk.s2i.environment.IdeaProgress
import org.eclipse.scout.sdk.s2i.findAllTypesAnnotatedWith
import org.eclipse.scout.sdk.s2i.isJavaModule
import org.eclipse.scout.sdk.s2i.util.ApiHelper
import org.eclipse.scout.sdk.s2i.util.isDirectoryEvent
import org.eclipse.scout.sdk.s2i.util.isInContentOf
import org.eclipse.scout.sdk.s2i.util.isStructureChange
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.streams.asSequence

class ClassIdCacheImplementor @JvmOverloads constructor(val project: Project, silentTimeMillis: Long = 2_000) : ClassIdCache {

    private companion object {
        const val SETUP_CHUNK_SIZE = 50 // number of files
    }

    private val m_fileCache = ConcurrentHashMap<String /* file path */, MutableMap<String /* fqn */, String /* classid */>>()
    private val m_stopTypes: Array<Class<out PsiElement>> = arrayOf(PsiClass::class.java, PsiModifierList::class.java, PsiTypeElement::class.java, PsiTypeParameter::class.java, PsiJavaFile::class.java)
    private val m_delayedProcessor = DelayedBuffer(silentTimeMillis, TimeUnit.MILLISECONDS, AppExecutorUtil.getAppScheduledExecutorService(), true, this::processChangedFiles)
    private var m_listenersRegistered = false // guarded by m_fileCache

    private val m_modificationCount = AtomicLong() // incremented after each change of m_fileCache

    @Volatile
    private var m_duplicates: Pair<Long /* modification count */, Map<String /* classId */, List<ClassIdCache.ClassIdOccurrence>>>? = null

    @Volatile
    private var m_cacheReady = false

    @Volatile
    private var m_cacheSetupRunning = false

    override fun isCacheReady() = m_cacheReady

    fun isCacheSetupRunning() = m_cacheSetupRunning

    override fun scheduleSetup(): Future<*> {
        if (isCacheReady()) {
            return SdkFuture.completed(null) // already set up
        }
        if (isCacheSetupRunning()) {
            return SdkFuture.completed(null) // already setting up
        }
        return AppExecutorUtil.getAppExecutorService().submit { setup() }
    }

    override fun setup() {
        synchronized(m_fileCache) {
            // synchronized so that only one is creating the cache at a time
            if (isCacheReady()) {
                return
            }

            try {
                m_cacheSetupRunning = true
                registerListeners() // before the initial scan so that no change is missed
                trySetupCache()

                m_cacheReady = true

                duplicates().forEach { SdkLog.debug("Duplicate @ClassId value '{}' found for types {}.", it.key, it.value) }
            } catch (t: Exception) {
                SdkLog.warning("Error building @ClassId value cache.", t)
            } catch (t: AssertionError) {
                // assertion error might be thrown by PsiFile (e.g. "Stub count doesn't match stubbed node length" in FileTrees.reconcilePsi
                SdkLog.warning("Error building @ClassId value cache.", t)
            } finally {
                m_cacheSetupRunning = false
            }
        }
    }

    private fun registerListeners() {
        if (m_listenersRegistered) return
        PsiManager.getInstance(project).addPsiTreeChangeListener(PsiListener(), this)
        VirtualFileManager.getInstance().addAsyncFileListener(VfsListener(), this)
        m_listenersRegistered = true
    }

    override fun dispose() {
        m_fileCache.clear()
        m_duplicates = null
    }

    override fun duplicates(): Map<String, List<ClassIdCache.ClassIdOccurrence>> {
        val modificationCount = m_modificationCount.get() // before reading the cache so that a concurrent change is not missed
        m_duplicates?.takeIf { it.first == modificationCount }?.let { return it.second }
        return usageByClassId()
            .filter { it.value.size > 1 }
            .also { m_duplicates = modificationCount to it }
    }

    override fun duplicates(absoluteFilePath: String) = duplicates().filter { it.value.any { occurrence -> occurrence.path == absoluteFilePath } }

    internal fun usageByClassId(): Map<String /* classId */, List<ClassIdCache.ClassIdOccurrence>> = m_fileCache.asSequence()
        .flatMap { it.value.asSequence().map { entry -> ClassIdCache.ClassIdOccurrence(it.key, entry.key, entry.value) } }
        .groupBy { it.classId }

    internal fun trySetupCache() {
        SdkLog.debug("Start building @ClassId value cache.")
        val start = System.currentTimeMillis()
        ScoutApi.allKnown().asSequence().distinctBy { it.ClassId().fqn() }.forEach { scoutApi ->
            findCandidateFiles(scoutApi)
                .chunked(SETUP_CHUNK_SIZE) // short read actions
                .forEach { files -> computeInReadAction(project) { addToCache(files, scoutApi) } }
        }
        SdkLog.debug("Finished building initial @ClassId value cache in {}ms. @ClassId values found in {} files.", System.currentTimeMillis() - start, m_fileCache.size)
    }

    /**
     * @return All files containing an annotation with the simple name of the ClassId annotation.
     */
    private fun findCandidateFiles(scoutApi: IScoutApi): List<VirtualFile> = computeInReadAction(project) {
        val scope = GlobalSearchScope.allScope(project) // include libraries in case classId values are copied e.g. from Scout rt
        StubIndex.getInstance()
            .getContainingFilesIterator(JavaStubIndexKeys.ANNOTATIONS, scoutApi.ClassId().simpleName(), project, scope)
            .asSequence()
            .toList()
    }

    private fun addToCache(files: List<VirtualFile>, scoutApi: IScoutApi) {
        val scope = GlobalSearchScope.filesScope(project, files.filter { it.isValid })
        project.findAllTypesAnnotatedWith(scoutApi.ClassId().fqn(), scope).forEach { addToCache(it, scoutApi) }
    }

    private fun addToCache(psiClass: PsiClass, scoutApi: IScoutApi) {
        val classId = ClassIdAnnotation.of(psiClass, project, scoutApi) ?: return
        if (!classId.hasValue() || ignoreClassId(classId)) return
        val fqn = classId.ownerFqn() ?: return
        val classIdValue = classId.value() ?: return
        val filePath = psiClass.containingFile.virtualFile?.path ?: return
        m_fileCache.computeIfAbsent(filePath) { ConcurrentHashMap() }[fqn] = classIdValue
        m_modificationCount.incrementAndGet()
    }

    internal fun ignoreClassId(classId: ClassIdAnnotation) = classId.value()?.endsWith(AbstractDtoGenerator.FORMDATA_CLASSID_SUFFIX) ?: true

    internal fun fileCache() = m_fileCache // for testing

    /**
     * @param changedFiles Created or changed files and directories. All Java sources in the directories are processed.
     */
    internal fun processChangedFiles(changedFiles: List<VirtualFile>) {
        if (!project.isInitialized) return
        val index = ProjectFileIndex.getInstance(project)
        val psiManager = PsiManager.getInstance(project)
        val sources = LinkedHashSet<VirtualFile>()
        val filesByModule = computeInReadAction(project) {
            changedFiles.filter { it.isValid }.forEach { root ->
                VfsUtilCore.iterateChildrenRecursively(root, { !index.isExcluded(it) }) {
                    ProgressManager.checkCanceled()
                    if (!it.isDirectory && it.fileType == JavaFileType.INSTANCE && index.isInSourceContent(it)) sources.add(it)
                    true
                }
            }
            sources
                .mapNotNull { psiManager.findFile(it) }
                .groupBy { it.containingModule() }
        }
        if (filesByModule.isEmpty()) return
        IdeaEnvironment.callInIdeaEnvironmentSync(project, IdeaProgress.empty()) { env, _ ->
            filesByModule.forEach { it.key?.let { module -> processModule(module, env, it.value) } }
        }
    }

    internal fun processModule(module: Module, env: IdeaEnvironment, files: List<PsiFile>) {
        if (!module.isJavaModule()) return
        val scoutApi = ApiHelper.scoutApiFor(module, env) ?: return
        files.forEach { processFile(scoutApi, it) }
    }

    internal fun processFile(scoutApi: IScoutApi, file: PsiFile) {
        val path = file.virtualFile?.path ?: return
        val mappingsInFile = computeInReadAction(project) {
            val mappings = ConcurrentHashMap<String /* fqn */, String /* classid value */>()
            if (!file.isValid) return@computeInReadAction mappings
            file.accept(object : JavaRecursiveElementWalkingVisitor() {
                override fun visitLiteralExpression(expression: PsiLiteralExpression) {
                    if (expression.parent !is PsiNameValuePair) {
                        return
                    }
                    val declaringAnnotation = PsiTreeUtil.getParentOfType(expression, PsiAnnotation::class.java, false, *m_stopTypes) ?: return
                    val classId = ClassIdAnnotation.of(declaringAnnotation, project, scoutApi) ?: return
                    if (ignoreClassId(classId)) {
                        return
                    }
                    val value = classId.value() ?: return
                    val qualifiedName = classId.ownerFqn() ?: return
                    mappings[qualifiedName] = value
                }

                override fun visitField(field: PsiField) {
                    // do not set into fields
                }

                override fun visitMethod(method: PsiMethod) {
                    // do not step into methods
                }
            })
            mappings
        }

        if (mappingsInFile.isEmpty()) {
            m_fileCache.remove(path)
        } else {
            m_fileCache[path] = mappingsInFile
        }
        m_modificationCount.incrementAndGet()
    }

    private inner class PsiListener : PsiTreeChangeAdapter() {
        override fun childrenChanged(event: PsiTreeChangeEvent) {
            val file = event.file ?: return
            if (!file.language.isKindOf(JavaLanguage.INSTANCE) || file is PsiCompiledElement || !file.isPhysical) return
            file.virtualFile?.let { m_delayedProcessor.submit(it) }
        }
    }

    private inner class VfsListener : AsyncFileListener {
        override fun prepareChange(events: List<VFileEvent>): AsyncFileListener.ChangeApplier? {
            val removedPaths = events.mapNotNull { toPathIfRemoved(it) }
            val changedEvents = events.filter { isNewOrChanged(it) && it.isInContentOf(project) }
            if (removedPaths.isEmpty() && changedEvents.isEmpty()) {
                return null
            }
            return object : AsyncFileListener.ChangeApplier {
                override fun afterVfsChange() {
                    removeFromCache(removedPaths)
                    changedEvents.mapNotNull { fileAfterChange(it) }.forEach { m_delayedProcessor.submit(it) }
                }
            }
        }

        private fun toPathIfRemoved(event: VFileEvent) = when (event) {
            is VFileDeleteEvent, is VFileMoveEvent -> event.file?.path
            is VFilePropertyChangeEvent if event.isRename -> event.oldPath
            else -> null
        }

        private fun isNewOrChanged(event: VFileEvent): Boolean {
            if (event is VFileDeleteEvent) return false
            val isExternalChange = event is VFileContentChangeEvent && !event.isFromSave // changes in the IDE are handled by the PsiListener
            if (!isExternalChange && !event.isStructureChange()) return false
            return event.isDirectoryEvent() || event.path.endsWith(JavaTypes.JAVA_FILE_SUFFIX) || (event is VFilePropertyChangeEvent && event.newPath.endsWith(JavaTypes.JAVA_FILE_SUFFIX))
        }

        private fun fileAfterChange(event: VFileEvent) = if (event is VFileCopyEvent) event.findCreatedFile() else event.file
    }

    /**
     * Removes the files with the given paths. If a path is a directory, all files within are removed.
     */
    internal fun removeFromCache(paths: Collection<String>) {
        if (paths.isEmpty()) return
        val removed = paths.toSet()
        m_fileCache.keys.removeIf { cached -> generateSequence(cached) { it.substringBeforeLast('/', "").ifEmpty { null } }.any { it in removed } }
        m_modificationCount.incrementAndGet()
    }
}
