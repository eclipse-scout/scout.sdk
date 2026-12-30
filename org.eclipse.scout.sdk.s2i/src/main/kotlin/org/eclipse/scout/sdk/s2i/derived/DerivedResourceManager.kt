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

import com.intellij.openapi.Disposable
import com.intellij.psi.search.SearchScope
import org.eclipse.scout.sdk.core.s.environment.IFuture

interface DerivedResourceManager : Disposable {

    /**
     * Starts the automatic update of the registered types.
     */
    fun start()

    /**
     * Updates all registered types in the given [scope] in the background.
     */
    fun trigger(scope: SearchScope)

    /**
     * Updates a single type in the given [scope] in the background. The [factory] does not need to be registered. There is only one update at a time for the same factory class.
     *
     * @param title The name of the update shown to the user.
     * @param errorMessage The message shown to the user if the update fails.
     */
    fun scheduleUpdate(scope: SearchScope, factory: DerivedResourceHandlerFactory, title: String, errorMessage: String): IFuture<Unit>

    /**
     * Registers a type of derived resources. It is updated by [trigger] and automatically if one of its sources is saved.
     *
     * Replaces an existing factory of the same class.
     */
    fun addDerivedResourceHandlerFactory(factory: DerivedResourceHandlerFactory)

    fun removeDerivedResourceHandlerFactory(factory: DerivedResourceHandlerFactory): Boolean

    fun isAutoUpdateDerivedResources(): Boolean
}
