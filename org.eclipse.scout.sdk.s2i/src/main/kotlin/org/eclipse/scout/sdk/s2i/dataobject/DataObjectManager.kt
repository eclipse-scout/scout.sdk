/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.dataobject

import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import com.intellij.psi.search.SearchScope
import org.eclipse.scout.sdk.core.s.environment.IFuture
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.derivedResourceManager
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message

/**
 * Service to deal with DataObject related tasks
 */
@Service(Service.Level.PROJECT)
class DataObjectManager(private val m_project: Project) {
    /**
     * Schedules an update of the DataObject convenience methods for all dataobjects in the scope given and for all their subclasses.
     * @param scope The [SearchScope] in which the dataobjects should be updated.
     * @return A future representing the asynchronous update operation.
     */
    fun scheduleConvenienceMethodsUpdate(scope: SearchScope): IFuture<Unit> = derivedResourceManager(m_project)
        .scheduleUpdate(scope, DoConvenienceMethodsUpdateHandlerFactory, message("update.dataobject.in.scope"), message("error.updating.do.convenience.methods"))
}
