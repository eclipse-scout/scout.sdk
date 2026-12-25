/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.maven

import com.intellij.execution.process.ProcessEvent
import com.intellij.execution.process.ProcessHandler
import com.intellij.execution.process.ProcessListener
import com.intellij.execution.ui.RunContentDescriptor
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import com.intellij.util.ui.EDT
import org.eclipse.scout.sdk.core.log.SdkLog
import org.eclipse.scout.sdk.core.s.environment.IEnvironment
import org.eclipse.scout.sdk.core.s.environment.IProgress
import org.eclipse.scout.sdk.core.s.util.maven.IMavenRunnerSpi
import org.eclipse.scout.sdk.core.s.util.maven.MavenBuild
import org.eclipse.scout.sdk.core.s.util.maven.MavenRunner
import org.eclipse.scout.sdk.core.util.Ensure
import org.eclipse.scout.sdk.core.util.Ensure.newFail
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment
import org.eclipse.scout.sdk.s2i.toIdea
import org.jetbrains.idea.maven.execution.MavenExecutionOptions
import org.jetbrains.idea.maven.execution.MavenRunConfigurationType
import org.jetbrains.idea.maven.execution.MavenRunnerParameters
import org.jetbrains.idea.maven.execution.MavenRunnerSettings
import org.jetbrains.idea.maven.project.MavenGeneralSettings
import org.jetbrains.idea.maven.project.MavenProjectsManager
import java.util.Optional
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

open class IdeaMavenRunner : IMavenRunnerSpi, ProjectActivity, DumbAware {

    /**
     * Executed on [Project] open
     */
    override suspend fun execute(project: Project) {
        MavenRunner.set(this)
    }

    override fun execute(build: MavenBuild, env: IEnvironment, progress: IProgress) {
        SdkLog.debug("Executing embedded {}", build.toString())

        val project = (env as IdeaEnvironment).project

        val generalSettings = getGeneralSettings(project, build)
        val settings = getMavenRunnerSettings(project, build)
        val parameters = MavenRunnerParameters(false, build.workingDirectory.toString(), null, build.goals.toList(), null, null)

        runConfigurationAndWait(project, parameters, generalSettings, settings, progress)
    }

    protected fun getMavenRunnerSettings(project: Project, build: MavenBuild): MavenRunnerSettings {
        val runner = org.jetbrains.idea.maven.execution.MavenRunner.getInstance(project)
        val settings = runner.state.clone()
        settings.mavenProperties.putAll(build.properties)
        settings.isSkipTests = build.properties.containsKey(MavenBuild.PROPERTY_SKIP_TESTS) || build.properties.containsKey(MavenBuild.PROPERTY_SKIP_TEST_CREATION)
        return settings
    }

    protected fun getGeneralSettings(project: Project, build: MavenBuild): MavenGeneralSettings {
        val projectsManager = MavenProjectsManager.getInstance(project)
        val debug = SdkLog.isDebugEnabled() || build.hasOption(MavenBuild.OPTION_DEBUG)
        val generalSettings = projectsManager.generalSettings.clone()
        generalSettings.beginUpdate()
        try {
            generalSettings.isAlwaysUpdateSnapshots = build.hasOption(MavenBuild.OPTION_UPDATE_SNAPSHOTS)
            generalSettings.isNonRecursive = build.hasOption(MavenBuild.OPTION_NON_RECURSIVE)
            generalSettings.isWorkOffline = build.hasOption(MavenBuild.OPTION_OFFLINE)
            generalSettings.threads = "1"
            generalSettings.outputLevel = if (debug) MavenExecutionOptions.LoggingLevel.DEBUG else MavenExecutionOptions.LoggingLevel.INFO
            generalSettings.isPrintErrorStackTraces = debug
        } finally {
            generalSettings.endUpdate()
        }
        return generalSettings
    }

    /**
     * @throws RuntimeException if the Maven build cannot be started, fails, takes too long or if it has been cancelled.
     */
    protected open fun runConfigurationAndWait(project: Project, parameters: MavenRunnerParameters, generalSettings: MavenGeneralSettings, settings: MavenRunnerSettings, progress: IProgress) {
        Ensure.isFalse(EDT.isCurrentThreadEdt(), "Not allowed to execute Maven runner in UI thread.")
        val indicator = progress.toIdea().indicator
        val startedHandler = CompletableFuture<ProcessHandler>()
        val exitCode = CompletableFuture<Int?>()
        MavenRunConfigurationType.runConfiguration(project, parameters, generalSettings, settings) { onMavenProcessStarted(it, startedHandler, exitCode) }

        val finished = try {
            await(startedHandler, 1, TimeUnit.MINUTES, indicator) ?: throw newFail("Embedded Maven call could not be started.")
            await(exitCode.thenApply { Optional.ofNullable(it) }, 30, TimeUnit.MINUTES, indicator) ?: throw newFail("Embedded Maven call did not finish in time.")
        } finally {
            if (!exitCode.isDone) startedHandler.thenAccept { it.destroyProcess() } // canceled or timed out: the process might be started later
        }

        val code = finished.orElse(null)
        if (code != 0) {
            throw newFail("Embedded Maven call completed with error code {}. See the output of the Maven call for details.", code)
        }
        SdkLog.debug("Embedded Maven call completed successfully.")
    }

    /**
     * @return The value of the future or null if the timeout elapsed.
     */
    private fun <T : Any> await(future: Future<T>, timeout: Long, unit: TimeUnit, indicator: ProgressIndicator): T? {
        val deadline = System.nanoTime() + unit.toNanos(timeout)
        while (System.nanoTime() < deadline) {
            indicator.checkCanceled()
            try {
                return future.get(200, TimeUnit.MILLISECONDS)
            } catch (_: TimeoutException) {
                // check for cancellation and try again
            } catch (e: ExecutionException) {
                throw e.cause ?: e
            }
        }
        return null
    }

    protected open fun onMavenProcessStarted(descriptor: RunContentDescriptor, startedHandler: CompletableFuture<ProcessHandler>, exitCode: CompletableFuture<Int?>) {
        val handler = descriptor.processHandler
        if (handler == null) {
            startedHandler.completeExceptionally(newFail("No handler for embedded Maven call."))
            return
        }

        handler.addProcessListener(object : ProcessListener {
            override fun processTerminated(event: ProcessEvent) {
                exitCode.complete(event.exitCode)
            }
        }, descriptor)
        if (handler.isProcessTerminated) {
            // in case the maven call ended already before the listener has been attached
            exitCode.complete(handler.exitCode)
        }
        startedHandler.complete(handler)
    }
}
