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

import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import org.eclipse.scout.sdk.core.s.derived.IDerivedResourceHandler
import java.nio.file.Path

/**
 * Finds the sources whose derived resources might change because other files have been changed by an update.
 */
interface DependentSourceSearch {

    /**
     * Must be called without read access. Read actions should be short because they are repeated if interrupted by a write action.
     *
     * @param changedFiles The changed files with the handlers that created them. Is never empty. Also contains files created by handlers of other factories.
     * @return The files of the dependent sources with the changed files they depend on.
     */
    fun search(changedFiles: Map<Path, Collection<IDerivedResourceHandler>>, project: Project, indicator: ProgressIndicator): Map<VirtualFile, Set<Path>>
}

/**
 * For derived resources that only depend on their source.
 */
object NoDependentSourceSearch : DependentSourceSearch {
    override fun search(changedFiles: Map<Path, Collection<IDerivedResourceHandler>>, project: Project, indicator: ProgressIndicator): Map<VirtualFile, Set<Path>> = emptyMap()
}
