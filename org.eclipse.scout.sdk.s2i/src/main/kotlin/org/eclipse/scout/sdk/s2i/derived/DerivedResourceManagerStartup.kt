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

import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle
import org.eclipse.scout.sdk.s2i.derived.dto.DtoUpdateHandlerFactory

class DerivedResourceManagerStartup : ProjectActivity, DumbAware {
    /**
     * Executed on [Project] open
     */
    override suspend fun execute(project: Project) {
        val manager = EclipseScoutBundle.derivedResourceManager(project)
        manager.addDerivedResourceHandlerFactory(DtoUpdateHandlerFactory())
        manager.start() // it will dispose itself
    }
}