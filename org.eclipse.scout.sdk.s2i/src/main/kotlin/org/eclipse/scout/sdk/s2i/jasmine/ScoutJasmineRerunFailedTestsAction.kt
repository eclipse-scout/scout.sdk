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
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.execution.testframework.TestConsoleProperties
import com.intellij.execution.testframework.actions.AbstractRerunFailedTestsAction
import com.intellij.openapi.module.Module
import com.intellij.openapi.ui.ComponentContainer

/**
 * Runs the failed specs of the last run again: the failed suites and specs are selected by their paths.
 */
class ScoutJasmineRerunFailedTestsAction(componentContainer: ComponentContainer, consoleProperties: TestConsoleProperties) : AbstractRerunFailedTestsAction(componentContainer) {

    init {
        init(consoleProperties)
    }

    override fun getRunProfile(environment: ExecutionEnvironment): MyRunProfile? {
        val configuration = myConsoleProperties.configuration as? ScoutJasmineRunConfiguration ?: return null
        val moduleDir = ScoutJasmine.findDirectory(configuration.workingDirectory) ?: return null
        val selection = ScoutJasmineSpecSelection.ofFailedTests(getFailedTests(configuration.project), moduleDir.url) ?: return null
        return object : MyRunProfile(configuration) {
            override fun getState(executor: Executor, environment: ExecutionEnvironment) = ScoutJasmineRunProfileState(configuration, environment) { selection }

            override fun getModules(): Array<Module> = Module.EMPTY_ARRAY
        }
    }
}
