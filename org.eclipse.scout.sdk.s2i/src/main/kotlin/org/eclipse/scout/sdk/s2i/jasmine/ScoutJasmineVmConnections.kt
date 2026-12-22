/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.jasmine

import com.intellij.openapi.project.Project
import com.intellij.util.Url
import com.jetbrains.debugger.wip.WipRemoteVmConnection
import org.eclipse.scout.sdk.s2i.util.compat.CompatibilityMethodCaller
import org.eclipse.scout.sdk.s2i.util.compat.CompatibilityMethodCaller.Companion.CONSTRUCTOR_NAME

/**
 * Creates connections of the IDE debugger to Chrome.
 * The `BootstrapProvider` of the JavaScript debugger is experimental API and therefore only used by reflection.
 * Can be removed as soon as BootstrapProvider is no longer experimental or there is another public API.
 */
object ScoutJasmineVmConnections {

    private val BOOTSTRAP_PROVIDER = CompatibilityMethodCaller<Any>()
        .withCandidate("com.jetbrains.debugger.wip.BootstrapProviderKt", "BootstrapProvider", Project::class.java.name) {
            it.invokeStatic(it.parameters[0])
        }

    private val CONNECTION = CompatibilityMethodCaller<WipRemoteVmConnection>()
        .withCandidate(WipRemoteVmConnection::class.java.name, CONSTRUCTOR_NAME, Url::class.java.name, String::class.java.name, "com.jetbrains.debugger.wip.BootstrapProvider") {
            it.invokeStatic(null, null, it.parameters[0])
        }

    /**
     * @return a connection to the page of a Chrome that is opened with [WipRemoteVmConnection.open]
     */
    fun create(project: Project): WipRemoteVmConnection = CONNECTION.invoke(BOOTSTRAP_PROVIDER.invoke(project))
}
