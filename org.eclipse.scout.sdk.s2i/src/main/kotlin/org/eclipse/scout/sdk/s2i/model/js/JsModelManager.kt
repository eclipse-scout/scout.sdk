/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.model.js

import com.intellij.lang.ecmascript6.psi.ES6ImportDeclaration
import com.intellij.lang.javascript.JSTokenTypes
import com.intellij.lang.javascript.library.JSLibraryManager
import com.intellij.lang.javascript.library.JSLibraryManager.JSLibraryManagerChangeListener
import com.intellij.lang.javascript.psi.JSElement
import com.intellij.lang.javascript.psi.JSFunction
import com.intellij.lang.javascript.psi.JSObjectLiteralExpression
import com.intellij.openapi.Disposable
import com.intellij.openapi.components.Service
import com.intellij.openapi.module.Module
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessModuleDir
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vfs.AsyncFileListener
import com.intellij.openapi.vfs.InvalidVirtualFileAccessException
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.openapi.vfs.newvfs.events.VFileContentChangeEvent
import com.intellij.openapi.vfs.newvfs.events.VFileCopyEvent
import com.intellij.openapi.vfs.newvfs.events.VFileCreateEvent
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import com.intellij.openapi.vfs.newvfs.events.VFileMoveEvent
import com.intellij.openapi.vfs.newvfs.events.VFilePropertyChangeEvent
import com.intellij.psi.*
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.psi.util.PsiUtilCore
import com.intellij.util.concurrency.AppExecutorUtil
import org.eclipse.scout.sdk.core.log.SdkLog
import org.eclipse.scout.sdk.core.s.model.js.ScoutJsModels
import org.eclipse.scout.sdk.core.typescript.model.api.IPackageJson
import org.eclipse.scout.sdk.core.typescript.model.api.NodeModulesProvider
import org.eclipse.scout.sdk.core.typescript.model.spi.NodeModuleSpi
import org.eclipse.scout.sdk.core.typescript.model.spi.NodeModulesProviderSpi
import org.eclipse.scout.sdk.core.util.CoreUtils
import org.eclipse.scout.sdk.core.util.DelayedBuffer
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment.Factory.computeInReadAction
import org.eclipse.scout.sdk.s2i.model.typescript.IdeaNodeModules
import org.eclipse.scout.sdk.s2i.resolveLocalPath
import org.eclipse.scout.sdk.s2i.util.isDirectoryEvent
import org.eclipse.scout.sdk.s2i.util.isInContentOf
import org.eclipse.scout.sdk.s2i.util.isStructureChange
import java.nio.file.Path
import java.util.*
import java.util.concurrent.TimeUnit

@Service(Service.Level.PROJECT)
class JsModelManager(val project: Project) : NodeModulesProviderSpi, Disposable {

    private val m_nodeModuleInventory = IdeaNodeModules(project)
    private val m_busConnection = project.messageBus.connect()
    private val m_delayedProcessor = DelayedBuffer(2, TimeUnit.SECONDS, AppExecutorUtil.getAppScheduledExecutorService(), true) { changedPaths: List<Path> ->
        if (project.isInitialized) computeInReadAction(project, false) { removeNodeModules(changedPaths.distinct()) }
    }

    companion object {
        private val MODEL_FILE_EXTENSIONS = setOf("js", "jsx", "ts", "tsx")

        fun getOrCreateScoutJsModel(module: Module) = moduleDir(module)?.let {
            try {
                ScoutJsModels.create(it, module.project).orElse(null)
            } catch (e: Throwable) {
                handleJsModelLoadError(e, module.name)
                null
            }
        }

        fun getOrCreateNodeModule(module: Module) = moduleDir(module)?.let {
            try {
                NodeModulesProvider.createNodeModule(it, module.project).orElse(null)?.api()
            } catch (e: Throwable) {
                handleJsModelLoadError(e, module.name)
                null
            }
        }

        fun handleJsModelLoadError(t: Throwable, moduleName: String) {
            val msg = "Error creating Scout JS model for module '{}'."
            val root = CoreUtils.getRootCause(t)
            when (root) {
                is InvalidVirtualFileAccessException -> SdkLog.info(msg, moduleName, t)

                // Might be thrown if a VCS update is changing files while creating the ScoutJsModel
                // E.g. thrown from ResolveScopeManagerImpl.getDefaultResolveScope when the old file gets invalid.
                is AssertionError -> SdkLog.info(msg, moduleName, t)

                else -> SdkLog.warning(msg, moduleName, t)
            }
        }

        private fun removeNodeModules(changedPaths: Collection<Path>) = changedPaths.forEach {
            NodeModulesProvider.removeNodeModule(it)
                .forEach { removedModule -> SdkLog.debug("NodeModule cache entry for '{}' removed.", removedModule.api()) }
        }

        private fun moduleDir(module: Module) = module.guessModuleDir()?.canonicalFile?.resolveLocalPath()
    }

    init {
        PsiManager.getInstance(project).addPsiTreeChangeListener(PsiListener(), this)
        VirtualFileManager.getInstance().addAsyncFileListener(ExternalChangeListener(), this)
        m_busConnection.subscribe(JSLibraryManager.TOPIC, JSLibraryChangeListener(project))
        NodeModulesProvider.registerProvider(project, this)
    }

    private class JSLibraryChangeListener(private val m_project: Project) : JSLibraryManagerChangeListener {
        override fun onChange() {
            NodeModulesProvider.clearNodeModules(m_project)
            SdkLog.debug("NodeModule cache cleared because of JS library change.")
        }
    }

    override fun create(nodeModuleDir: Path): Optional<NodeModuleSpi> {
        val path = VirtualFileManager.getInstance().findFileByNioPath(nodeModuleDir) ?: return Optional.empty()
        return Optional.ofNullable(m_nodeModuleInventory.create(path))
    }

    override fun remove(changedPath: Path): Set<NodeModuleSpi> {
        val path = VirtualFileManager.getInstance().findFileByNioPath(changedPath) ?: return emptySet()
        return m_nodeModuleInventory.remove(path)
    }

    override fun clear() = m_nodeModuleInventory.clear()

    override fun dispose() {
        Disposer.dispose(this)
        m_busConnection.disconnect()
        NodeModulesProvider.clearNodeModules(project)
        NodeModulesProvider.removeProvider(project)
    }

    private inner class PsiListener : PsiTreeChangeAdapter() {

        override fun childAdded(event: PsiTreeChangeEvent) {
            if (!isRelevant(event.child)) return
            submit(event.child.containingFile)
        }

        override fun childRemoved(event: PsiTreeChangeEvent) {
            if (!isRelevant(event.child) || !isRelevant(event.parent)) return
            submit(event.parent.containingFile)
        }

        override fun childReplaced(event: PsiTreeChangeEvent) {
            if (!isRelevant(event.child)) return
            submit(event.child.containingFile)
        }

        override fun childMoved(event: PsiTreeChangeEvent) {
            if (!isRelevant(event.child)) return
            submit(event.child.containingFile)
        }

        private fun isRelevant(element: PsiElement): Boolean {
            try {
                // do not use element.language.isKindOf here as it mighty throw NPE for some languages (e.g. XML)
                if (PsiUtilCore.getElementType(element) != JSTokenTypes.IDENTIFIER && element !is JSElement) return false // skips PsiWhiteSpace, but does not skip e.g. identifiers (like class names)

                val insideFunction = PsiTreeUtil.getParentOfType(element, JSFunction::class.java, false) != null
                if (insideFunction) return false

                val insideObjectLiteral = PsiTreeUtil.getParentOfType(element, JSObjectLiteralExpression::class.java, false) != null
                if (insideObjectLiteral) return false

                val insideImport = PsiTreeUtil.getParentOfType(element, ES6ImportDeclaration::class.java, false) != null
                return !insideImport
            } catch (e: Exception) {
                SdkLog.warning("Failed to check element: {}", element, e)
                return false
            }
        }

        private fun submit(file: PsiFile?) {
            if (file == null || !file.isPhysical) return
            file.virtualFile
                ?.takeIf { it.isInLocalFileSystem }
                ?.resolveLocalPath()
                ?.let { m_delayedProcessor.submit(it) }
        }
    }

    /**
     * Handles changes not covered by the [PsiListener]: files modified outside the IDE, changes in package.json files and created, copied, renamed, moved or deleted files and directories.
     */
    private inner class ExternalChangeListener : AsyncFileListener {
        override fun prepareChange(events: List<VFileEvent>): AsyncFileListener.ChangeApplier? {
            val changedPaths = events.asSequence()
                .filter { isRelevant(it) && it.isInContentOf(project) }
                .flatMap { affectedDirectories(it) }
                .distinct()
                .mapNotNull { it.resolveLocalPath() }
                .toList()
            if (changedPaths.isEmpty()) return null
            return object : AsyncFileListener.ChangeApplier {
                override fun afterVfsChange() = changedPaths.forEach { m_delayedProcessor.submit(it) }
            }
        }

        private fun isRelevant(event: VFileEvent) = when {
            event is VFileContentChangeEvent -> isPackageJson(event.path) || (!event.isFromSave && isModelFile(event.path))
            event.isStructureChange() -> event.isDirectoryEvent() || isModelFile(event.path) || (event is VFilePropertyChangeEvent && isModelFile(event.newPath))
            else -> false
        }

        private fun isModelFile(path: String) = path.substringAfterLast('.') in MODEL_FILE_EXTENSIONS || isPackageJson(path)

        private fun isPackageJson(path: String) = path.endsWith("/${IPackageJson.FILE_NAME}")

        /**
         * The parent directories are used because the changed file itself may no longer exist when the event is processed.
         */
        private fun affectedDirectories(event: VFileEvent) = when (event) {
            is VFileCreateEvent -> listOf(event.parent)
            is VFileCopyEvent -> listOf(event.newParent)
            is VFileMoveEvent -> listOf(event.oldParent, event.newParent)
            else -> listOfNotNull(event.file?.parent)
        }
    }
}