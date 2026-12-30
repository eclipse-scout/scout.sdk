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
import com.intellij.psi.search.SearchScope
import org.eclipse.scout.sdk.core.s.derived.IDerivedResourceHandler

/**
 * Describes a type of derived resources: how to find the sources and on which other files the resources depend.
 */
interface DerivedResourceHandlerFactory {

    /**
     * Finds the sources to update because of files changed by the update. By default, the resources only depend on their source.
     *
     * The search is executed only once for all factories returning the same instance.
     */
    val dependentSourceSearch: DependentSourceSearch
        get() = NoDependentSourceSearch

    /**
     * Specifies if a handler is executed again after it has changed a file itself.
     *
     * - `false` (default): The handler is only executed again if its source depends on a file changed by another handler. Use this if the handler creates the same result
     *   again, e.g. because it writes to a different file than its source.
     * - `true`: The handler is executed again until it does not change its files anymore. Use this if the result depends on what the handler has written before, e.g.
     *   because it modifies its own source.
     *
     * In both cases, the source must be found by the [dependentSourceSearch].
     */
    val isDependentOnOwnFiles: Boolean
        get() = false

    /**
     * Creates the handlers for all sources in the given [scope].
     *
     * The function and the resulting [Sequence] are called without read access. Read actions should be short because they are repeated if interrupted by a write action.
     */
    fun createHandlersFor(scope: SearchScope, project: Project, indicator: ProgressIndicator): Sequence<IDerivedResourceHandler>
}
