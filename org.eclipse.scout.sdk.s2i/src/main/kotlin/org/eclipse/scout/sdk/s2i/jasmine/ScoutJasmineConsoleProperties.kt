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

import com.intellij.execution.Executor
import com.intellij.execution.testframework.sm.runner.SMTRunnerConsoleProperties
import com.intellij.execution.testframework.sm.runner.SMTestLocator
import com.intellij.execution.ui.ConsoleView

class ScoutJasmineConsoleProperties(configuration: ScoutJasmineRunConfiguration, executor: Executor, val stackTraceFilter: ScoutJasmineStackTraceFilter) :
    SMTRunnerConsoleProperties(configuration, ScoutJasmine.FRAMEWORK_NAME, executor) {

    init {
        addStackTraceFilter(stackTraceFilter) // navigation from a failed test to the failing line
    }

    override fun getTestLocator(): SMTestLocator = ScoutJasmineTestLocator

    override fun createRerunFailedTestsAction(consoleView: ConsoleView) = ScoutJasmineRerunFailedTestsAction(consoleView, this)
}
