/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.widgetmap

import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import org.eclipse.scout.sdk.core.s.derived.IDerivedResourceHandler
import org.eclipse.scout.sdk.s2i.derived.DependentSourceSearch
import java.nio.file.Path

/**
 * Finds all models that refer to a WidgetMap that has been added, renamed or removed. Modules whose dependencies are not installed are ignored.
 */
internal object WidgetMapDependentSourceSearch : DependentSourceSearch {

    override fun search(changedFiles: Map<Path, Collection<IDerivedResourceHandler>>, project: Project, indicator: ProgressIndicator): Map<VirtualFile, Set<Path>> {
        val usageSearch = WidgetMapUsageSearch(project, indicator)
        val result = LinkedHashMap<VirtualFile, MutableSet<Path>>()
        changedFiles.forEach { (path, handlers) ->
            handlers.asSequence()
                .filterIsInstance<WidgetMapUpdateHandler>()
                .filter { it.changedNames.isNotEmpty() }
                .flatMap { usageSearch.findModelsUsing(it.changedNames) - it.sourceFile }
                .forEach { result.computeIfAbsent(it) { HashSet() }.add(path) }
        }
        val updatableModels = WidgetMapUpdateHandlerFactory.partitionByInstalledPackages(result.keys, project, indicator).first.flatMapTo(HashSet()) { (_, models) -> models }
        return result.filterKeys { it in updatableModels }
    }
}
