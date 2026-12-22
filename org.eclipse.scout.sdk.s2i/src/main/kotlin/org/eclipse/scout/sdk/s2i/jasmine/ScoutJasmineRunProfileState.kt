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
package org.eclipse.scout.sdk.s2i.jasmine

import com.intellij.execution.DefaultExecutionResult
import com.intellij.execution.ExecutionException
import com.intellij.execution.ExecutionResult
import com.intellij.execution.Executor
import com.intellij.execution.configurations.RunProfileState
import com.intellij.execution.executors.DefaultDebugExecutor
import com.intellij.execution.process.ProcessHandler
import com.intellij.execution.process.ProcessTerminatedListener
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.execution.runners.ProgramRunner
import com.intellij.execution.target.value.TargetValue
import com.intellij.execution.testframework.sm.SMTestRunnerConnectionUtil
import com.intellij.execution.testframework.sm.runner.ui.SMTRunnerConsoleView
import com.intellij.javascript.nodejs.execution.NodeTargetRun
import com.intellij.javascript.nodejs.execution.NodeTargetRunOptions
import com.intellij.javascript.nodejs.interpreter.NodeJsInterpreterRef
import com.intellij.javascript.nodejs.interpreter.local.NodeJsLocalInterpreter
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.ThrowableComputable
import com.intellij.openapi.util.io.NioFiles
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.util.net.NetUtils
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.jetbrains.concurrency.Promise
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

/**
 * Starts the Scout CLI (scout-scripts test:ci) with the reporter script preloaded and shows the results in the test runner.
 * Node.js runs locally or on the target of the project's interpreter (WSL, Docker, SSH).
 */
class ScoutJasmineRunProfileState(private val m_configuration: ScoutJasmineRunConfiguration, private val m_environment: ExecutionEnvironment, private val m_selection: () -> ScoutJasmineSpecSelection) : RunProfileState {

    /**
     * Remote debugging port of Chrome on the target of the Node.js interpreter if the specs are debugged:
     * Chrome waits for the IDE debugger before the specs run (see [ScoutJasmineDebugRunner]). Null if the specs are not debugged.
     */
    val debugPort: Int? by lazy {
        if (m_environment.executor.id == DefaultDebugExecutor.EXECUTOR_ID) NetUtils.findAvailableSocketPort() else null
    }

    /**
     * Local port forwarded to the [debugPort] on the target, resolved when the process has started. Null if the specs are not debugged.
     */
    var localDebugPort: Promise<Int>? = null
        private set

    /** source files of the spec bundle */
    val sources by lazy {
        ScoutJasmineSources(ScoutJasmine.findDirectory(m_configuration.workingDirectory) ?: throw ExecutionException(message("jasmine.invalid.working.directory")))
    }

    override fun execute(executor: Executor, runner: ProgramRunner<*>): ExecutionResult {
        val project = m_environment.project
        val processHandler = startProcess(project)
        ProcessTerminatedListener.attach(processHandler)
        try {
            val consoleProperties = ScoutJasmineConsoleProperties(m_configuration, executor, ScoutJasmineStackTraceFilter(project, sources))
            val console = SMTestRunnerConnectionUtil.createAndAttachConsole(ScoutJasmine.FRAMEWORK_NAME, processHandler, consoleProperties)
            console.addMessageFilter(consoleProperties.stackTraceFilter) // links in the console output
            val rerunFailedTestsAction = consoleProperties.createRerunFailedTestsAction(console)
            (console as? SMTRunnerConsoleView)?.let { view -> rerunFailedTestsAction.setModelProvider { view.resultsViewer } }
            return DefaultExecutionResult(console, processHandler).apply { setRestartActions(rerunFailedTestsAction) }
        } catch (e: Throwable) {
            ScoutJasmine.destroy(processHandler)
            throw e
        }
    }

    /**
     * Starts the process: in the background with modal progress if called on the EDT, as preparing the target (WSL, Docker, SSH) may take long.
     * @throws ProcessCanceledException if canceled by the user
     */
    private fun startProcess(project: Project): ProcessHandler {
        val start = ThrowableComputable<ProcessHandler, ExecutionException> { doStartProcess(project) }
        if (!ApplicationManager.getApplication().isDispatchThread) return start.compute()
        return ProgressManager.getInstance().runProcessWithProgressSynchronously(start, message("jasmine.starting.specs"), true, project)
    }

    private fun doStartProcess(project: Project): ProcessHandler {
        val selection = m_selection()
        val runDir = ScoutJasmine.createRunDir()
        var processHandler: ProcessHandler? = null
        try {
            processHandler = createTargetRun(project, sources.moduleDir, runDir, selection).startProcess()
            ProgressManager.checkCanceled()
            return processHandler
        } catch (e: Throwable) {
            processHandler?.let { ScoutJasmine.destroy(it) }
            runCatching { NioFiles.deleteRecursively(runDir) }
            throw e
        }
    }

    /**
     * @param runDir directory of this run: contains the run file of the reporter script, the spec bundle (deleted by the reporter script at the end) and the JUnit report, whose path is printed by the CLI. Deleted by a later run, see [ScoutJasmine.createRunDir]
     */
    private fun createTargetRun(project: Project, moduleDir: VirtualFile, runDir: Path, selection: ScoutJasmineSpecSelection): NodeTargetRun {
        val scoutScripts = ScoutJasmine.findScoutScripts(moduleDir)
            ?: throw ExecutionException(message("jasmine.scout.cli.not.found", m_configuration.workingDirectory))
        val interpreter = NodeJsInterpreterRef.createProjectRef().resolveNotNull(project)
        val port = debugPort
        val local = interpreter is NodeJsLocalInterpreter
        val options = NodeTargetRunOptions.of(NodeTargetRunOptions.shouldUsePtyForTestRunners(), m_configuration)
        val targetRun = NodeTargetRun(interpreter, project, null, options)
        val runFile = Files.writeString(runDir.resolve("run.json"), selection.toJson())
        val junitReportDir = Files.createDirectories(runDir.resolve("junit"))

        // local paths are converted to paths of the target (WSL, Docker, SSH); files outside the project are uploaded if necessary
        with(targetRun.commandLineBuilder) {
            setWorkingDirectory(targetRun.path(moduleDir.toNioPath()))
            charset = StandardCharsets.UTF_8
            addParameter("--require")
            addParameter(targetRun.path(ScoutJasmine.reporterScript()))
            addParameter(targetRun.path(scoutScripts))
            addParameter("test:ci")
            addParameter("--headless=${!m_configuration.showBrowser || !local}") // a target may have no display
            addParameter("--parallel=1") // the reporter reports the results of a single browser
            addParameter(TargetValue.map(targetRun.path(junitReportDir)) { "--junitReportDir=$it" })
            addEnvironmentVariable("SCOUT_JASMINE_CLI_DIR", targetRun.path(scoutScripts.parent.parent))
            addEnvironmentVariable("SCOUT_JASMINE_RUN", targetRun.path(runFile))
            if (port != null) {
                localDebugPort = targetRun.targetPortBinding(port).localValue
                addEnvironmentVariable("SCOUT_JASMINE_DEBUG_PORT", port.toString())
                addEnvironmentVariable("SCOUT_JASMINE_DEBUG_WAITING_MESSAGE", ScoutJasmine.DEBUGGER_WAITING_MESSAGE)
                if (!local) addEnvironmentVariable("SCOUT_JASMINE_DEBUG_REMOTE", "true")
            }
        }
        return targetRun
    }
}
