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
package org.eclipse.scout.sdk.s2i.maven

import com.intellij.execution.process.NopProcessHandler
import com.intellij.execution.runners.ProgramRunner
import com.intellij.execution.ui.RunContentDescriptor
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.progress.EmptyProgressIndicator
import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import org.eclipse.scout.sdk.s2i.environment.IdeaProgress
import org.jetbrains.idea.maven.execution.MavenRunConfigurationType
import org.jetbrains.idea.maven.execution.MavenRunnerParameters
import org.jetbrains.idea.maven.execution.MavenRunnerSettings
import org.jetbrains.idea.maven.project.MavenGeneralSettings
import org.mockito.Mockito.mockStatic
import javax.swing.JPanel

class IdeaMavenRunnerTest : BasePlatformTestCase() {

    fun testProcessStartedAfterCancelIsDestroyed() {
        var callback: ProgramRunner.Callback? = null
        val indicator = EmptyProgressIndicator()
        val run = ApplicationManager.getApplication().executeOnPooledThread<Boolean> {
            mockStatic(MavenRunConfigurationType::class.java) {
                callback = it.arguments.filterIsInstance<ProgramRunner.Callback>().first()
                indicator.cancel()
                null
            }.use { TestRunner().run(IdeaProgress(indicator)) }
        }
        assertTrue(PlatformTestUtil.waitForFuture(run, 20_000))

        val handler = NopProcessHandler()
        handler.startNotify()
        val descriptor = RunContentDescriptor(null, handler, JPanel(), "Maven")
        Disposer.register(testRootDisposable, descriptor)
        callback!!.processStarted(descriptor)
        assertTrue(handler.waitFor(20_000))
    }

    private inner class TestRunner : IdeaMavenRunner() {
        /**
         * @return true if the run has been canceled.
         */
        fun run(progress: IdeaProgress) = try {
            runConfigurationAndWait(project, MavenRunnerParameters(), MavenGeneralSettings(), MavenRunnerSettings(), progress)
            false
        } catch (_: ProcessCanceledException) {
            true
        }
    }
}
