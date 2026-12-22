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

import com.intellij.execution.ExecutionResult
import com.intellij.execution.configurations.RunProfile
import com.intellij.execution.configurations.RunProfileState
import com.intellij.execution.configurations.RunnerSettings
import com.intellij.execution.configurations.WrappingRunConfiguration
import com.intellij.execution.executors.DefaultDebugExecutor
import com.intellij.execution.process.*
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.execution.runners.GenericProgramRunner
import com.intellij.execution.ui.RunContentDescriptor
import com.intellij.javascript.debugger.DebuggableFileFinder
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.Key
import com.intellij.xdebugger.XDebugProcess
import com.intellij.xdebugger.XDebugProcessStarter
import com.intellij.xdebugger.XDebugSession
import com.intellij.xdebugger.XDebuggerManager
import com.jetbrains.debugger.wip.BrowserChromeDebugProcess
import com.jetbrains.debugger.wip.WipRemoteVmConnection
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.jetbrains.wip.WipVm
import org.jetbrains.wip.protocol.runtime.GetIsolateId
import java.net.InetAddress
import java.net.InetSocketAddress

/**
 * Debugs specs: Chrome is started with a remote debugging port, the IDE debugger attaches to it,
 * and the specs run as soon as the debugger has set the breakpoints. The DOM can be inspected in the Elements tab of the debugger.
 * The debugging port of Chrome is forwarded to a local port if Node.js runs on another target (WSL, Docker, SSH).
 */
class ScoutJasmineDebugRunner : GenericProgramRunner<RunnerSettings>() {

    private companion object {
        /** URL of the spec bundle built by the Scout CLI (testBundleName in constants.js) */
        const val SPEC_BUNDLE_URL_PATTERN = """/spec-bundle\.js$"""
    }

    override fun getRunnerId() = "ScoutJasmineDebugRunner"

    override fun canRun(executorId: String, profile: RunProfile) = executorId == DefaultDebugExecutor.EXECUTOR_ID && isScoutJasmine(profile)

    override fun doExecute(state: RunProfileState, environment: ExecutionEnvironment): RunContentDescriptor? {
        val jasmineState = state as? ScoutJasmineRunProfileState ?: return null
        FileDocumentManager.getInstance().saveAllDocuments()
        // created before the process starts: fails early if the API of the JavaScript debugger is not compatible
        val connection = ScoutJasmineVmConnections.create(environment.project)
        var processHandler: ProcessHandler? = null
        var descriptor: RunContentDescriptor? = null
        try {
            val executionResult = jasmineState.execute(environment.executor, this)
            processHandler = executionResult.processHandler
            descriptor = XDebuggerManager.getInstance(environment.project).newSessionBuilder(createStarter(jasmineState, connection, executionResult))
                .environment(environment)
                .startSession()
                .runContentDescriptor
            return descriptor
        } finally {
            if (descriptor == null) {
                processHandler?.let { ScoutJasmine.destroy(it) }
                Disposer.dispose(connection)
            }
        }
    }

    private fun createStarter(state: ScoutJasmineRunProfileState, connection: WipRemoteVmConnection, executionResult: ExecutionResult) = object : XDebugProcessStarter() {
        override fun start(session: XDebugSession): XDebugProcess {
            val processHandler = executionResult.processHandler
            val debugProcess = ScoutJasmineDebugProcess(session, ScoutJasmineFileFinder(state.sources), connection, executionResult) { startSpecs(processHandler) }
            attachWhenChromeWaits(processHandler, connection, state)
            return debugProcess
        }
    }

    /**
     * Opens the connection to Chrome as soon as the reporter script writes that Chrome waits for the debugger (to stdout, possibly split into several chunks).
     * Stops the run if the debug port cannot be forwarded from the target.
     */
    private fun attachWhenChromeWaits(processHandler: ProcessHandler, connection: WipRemoteVmConnection, state: ScoutJasmineRunProfileState) {
        var tail = "" // end of the previous chunks of stdout, shorter than the message
        processHandler.addProcessListener(object : ProcessListener {
            override fun onTextAvailable(event: ProcessEvent, outputType: Key<*>) {
                if (!ProcessOutputType.isStdout(outputType)) return
                val text = tail + event.text
                tail = text.takeLast(ScoutJasmine.DEBUGGER_WAITING_MESSAGE.length - 1)
                if (!text.contains(ScoutJasmine.DEBUGGER_WAITING_MESSAGE)) return
                processHandler.removeProcessListener(this)
                state.localDebugPort
                    ?.onSuccess { port -> connection.open(InetSocketAddress(InetAddress.getLoopbackAddress(), port)) }
                    ?.onError { e ->
                        processHandler.notifyTextAvailable("⚠️ ${message("jasmine.debug.port.forwarding.failed", state.debugPort?.toString().orEmpty(), e.message ?: e.toString())}\n", ProcessOutputTypes.STDERR)
                        processHandler.destroyProcess()
                    }
            }
        })
    }

    /**
     * Signals the reporter script that the debugger is attached and the breakpoints are set: the specs start.
     */
    private fun startSpecs(processHandler: ProcessHandler) {
        processHandler.processInput?.apply {
            write('\n'.code)
            flush()
        }
    }

    /**
     * Pauses Chrome on the first line of the spec bundle until the IDE has loaded its source map and set the breakpoints in the bundle.
     *
     * Calls [onBreakpointsSet] as soon as Chrome has processed the commands setting the breakpoints known before the bundle is loaded, including the one on the first line.
     * Chrome processes the commands of a connection in order: the breakpoints are set when Chrome answers a command sent after them.
     */
    private class ScoutJasmineDebugProcess(
        session: XDebugSession, fileFinder: DebuggableFileFinder, connection: WipRemoteVmConnection, executionResult: ExecutionResult, val onBreakpointsSet: () -> Unit
    ) : BrowserChromeDebugProcess(session, fileFinder, connection, executionResult) {

        init {
            addFirstLineBreakpointPattern(SPEC_BUNDLE_URL_PATTERN)
        }

        override fun doInitBreakpoints() {
            super.doInitBreakpoints()
            val vm = mainVm as? WipVm
            if (vm == null) {
                onBreakpointsSet()
                return
            }
            vm.commandProcessor.send(GetIsolateId()).onProcessed { onBreakpointsSet() }
        }
    }

    private fun isScoutJasmine(profile: RunProfile) = profile is ScoutJasmineRunConfiguration || (profile as? WrappingRunConfiguration<*>)?.peer is ScoutJasmineRunConfiguration
}
