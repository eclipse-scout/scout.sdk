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
package org.eclipse.scout.sdk.s2i.settings.ide

import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle
import org.jetbrains.idea.maven.project.MavenProjectsManager

class AutoUpdateIdeSettingsListenerTest : BasePlatformTestCase() {

    fun testEnableAndDisable() {
        val listener = EclipseScoutBundle.autoUpdateIdeSettingsListener(project)
        repeat(2) {
            listener.enable()
            listener.disable()
        }
    }

    fun testDisposeOnlyCancelsOwnUpdates() {
        val parentScope = CoroutineScope(Job())
        try {
            val updater = ScoutIdeSettingsUpdater(MavenProjectsManager.getInstance(project), parentScope)
            val updaterJob = parentScope.coroutineContext.job.children.single()
            assertTrue(updaterJob.isActive)
            Disposer.dispose(updater)
            assertTrue(updaterJob.isCancelled)
            assertTrue(parentScope.isActive)
            updater.scheduleUpdate() // has no effect anymore
            assertTrue(updaterJob.children.none())
        } finally {
            parentScope.cancel()
        }
    }
}
