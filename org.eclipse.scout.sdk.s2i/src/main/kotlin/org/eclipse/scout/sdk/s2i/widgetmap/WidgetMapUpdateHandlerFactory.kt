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
package org.eclipse.scout.sdk.s2i.widgetmap

import com.intellij.lang.javascript.JavaScriptFileType
import com.intellij.lang.javascript.TypeScriptFileType
import com.intellij.openapi.module.Module
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.search.FileTypeIndex
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.search.SearchScope
import org.eclipse.scout.sdk.core.log.SdkLog
import org.eclipse.scout.sdk.core.s.derived.IDerivedResourceHandler
import org.eclipse.scout.sdk.core.s.model.js.ScoutJsCoreConstants.MODEL_FILE_SUFFIX
import org.eclipse.scout.sdk.core.typescript.IWebConstants
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.eclipse.scout.sdk.s2i.containingModule
import org.eclipse.scout.sdk.s2i.derived.DependentSourceSearch
import org.eclipse.scout.sdk.s2i.derived.DerivedResourceHandlerFactory
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment.Factory.computeInReadAction
import org.eclipse.scout.sdk.s2i.model.js.JsModelManager
import org.eclipse.scout.sdk.s2i.model.typescript.IdeaNodeModule
import org.eclipse.scout.sdk.s2i.model.typescript.util.NodeModuleUtils

/**
 * @return The model by name convention if the [file] is the owner of a model. Otherwise, the [file] itself if it might contain a model.
 */
internal fun modelFileOf(file: VirtualFile): VirtualFile? {
    if (file.name.endsWith(MODEL_FILE_SUFFIX)) return file
    val isTypeScript = file.name.endsWith(IWebConstants.TS_FILE_SUFFIX)
    if (!isTypeScript && !file.name.endsWith(IWebConstants.JS_FILE_SUFFIX)) return null
    val baseName = file.name.removeSuffix(IWebConstants.TS_FILE_SUFFIX).removeSuffix(IWebConstants.JS_FILE_SUFFIX)
    return file.parent?.findChild(baseName + MODEL_FILE_SUFFIX)?.takeIf { it.isValid } ?: file.takeIf { isTypeScript }
}

/**
 * Creates a handler for each model in the scope. Modules whose dependencies are not installed are skipped because the types of the widgets are not known.
 *
 * @param m_selectedScope The scope selected by the user. Existing code is preserved in all other models.
 */
internal class WidgetMapUpdateHandlerFactory(private val m_selectedScope: SearchScope) : DerivedResourceHandlerFactory {

    override val dependentSourceSearch: DependentSourceSearch get() = WidgetMapDependentSourceSearch

    override fun createHandlersFor(scope: SearchScope, project: Project, indicator: ProgressIndicator): Sequence<IDerivedResourceHandler> {
        val selectedModels = HashSet<VirtualFile>()
        val models = computeInReadAction(project, progress = indicator) {
            val searchScope = GlobalSearchScope.EMPTY_SCOPE.union(scope)
            val files = listOf(TypeScriptFileType, JavaScriptFileType).flatMap { FileTypeIndex.getFiles(it, searchScope) }
            files.filter { it in m_selectedScope }.mapNotNullTo(selectedModels) { modelFileOf(it) }
            files.mapNotNullTo(LinkedHashSet()) { modelFileOf(it) }
        }
        val (installed, skipped) = partitionByInstalledPackages(models, project, indicator)
        skipped
            .filter { (_, models) -> models.any { it.name.endsWith(MODEL_FILE_SUFFIX) } }
            .map { (module) -> module.name }
            .takeIf { it.isNotEmpty() }
            ?.let { SdkLog.warning(message("widgetMap.packages.not.installed", it.sorted().joinToString())) }
        return installed.asSequence().flatMap { (module, models) -> models.map { WidgetMapUpdateHandler(it, module, project, it !in selectedModels) } }
    }

    companion object {

        /**
         * @return The [models] by module: first the modules whose dependencies are installed, second the ones without.
         */
        fun partitionByInstalledPackages(models: Collection<VirtualFile>, project: Project, indicator: ProgressIndicator): Pair<List<Pair<Module, List<VirtualFile>>>, List<Pair<Module, List<VirtualFile>>>> {
            val modelsByModule = computeInReadAction(project, progress = indicator) {
                models
                    .filter { it.isValid && it.isInLocalFileSystem }
                    .groupBy { it.containingModule(project) }
            }
            return modelsByModule.entries
                .mapNotNull { (module, files) -> module?.let { it to files } }
                .partition { (module) -> isInstalled(module, project, indicator) }
        }

        /**
         * Also ensures that the handlers see the latest changes.
         */
        private fun isInstalled(module: Module, project: Project, indicator: ProgressIndicator): Boolean {
            if (module.isDisposed) return false
            val nodeModule = JsModelManager.getOrCreateNodeModuleAfterBufferedEvents(module)?.spi() as? IdeaNodeModule ?: return true // no JS module: nothing to update
            return computeInReadAction(project, progress = indicator) { nodeModule.isValid() && NodeModuleUtils.isInstalled(nodeModule.nodeModuleDir) }
        }
    }
}
