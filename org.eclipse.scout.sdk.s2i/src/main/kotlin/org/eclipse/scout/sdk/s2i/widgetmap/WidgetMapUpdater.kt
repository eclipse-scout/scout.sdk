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

import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import com.intellij.psi.search.SearchScope
import org.eclipse.scout.sdk.core.s.environment.IFuture
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.derivedResourceManager
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message

@Service(Service.Level.PROJECT)
class WidgetMapUpdater(private val m_project: Project) {

    /**
     * Updates the WidgetMaps of all models in the [scope] in the background. The scope may contain the models or the classes owning them.
     */
    fun scheduleUpdate(scope: SearchScope): IFuture<Unit> = derivedResourceManager(m_project)
        .scheduleUpdate(scope, WidgetMapUpdateHandlerFactory(scope), message("update.widgetMap.in.scope"), message("error.updating.widgetMaps"))
}
