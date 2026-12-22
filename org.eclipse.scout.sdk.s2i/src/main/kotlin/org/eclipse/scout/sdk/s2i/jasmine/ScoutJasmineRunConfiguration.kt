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
import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.execution.configurations.LocatableConfigurationBase
import com.intellij.execution.configurations.RuntimeConfigurationError
import com.intellij.execution.configurations.RuntimeConfigurationWarning
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.javascript.nodejs.interpreter.NodeJsInterpreterRef
import com.intellij.openapi.options.SettingsEditor
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.JDOMExternalizerUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.util.PathUtil
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.jdom.Element

/**
 * Runs the specs of a Scout module, of a directory or a file of the module, or a suite or spec.
 */
class ScoutJasmineRunConfiguration(project: Project, factory: ConfigurationFactory, name: String) : LocatableConfigurationBase<Any>(project, factory, name) {

    private companion object {
        const val SCOPE = "scope"
        const val WORKING_DIRECTORY = "workingDirectory"
        const val TEST_DIRECTORY = "testDirectory"
        const val TEST_FILE = "testFile"
        const val TEST_NAMES = "testNames"
        const val SHOW_BROWSER = "showBrowser"
    }

    enum class Scope(val textKey: String) {
        MODULE("jasmine.scope.module"),
        DIRECTORY("jasmine.scope.directory"),
        FILE("jasmine.scope.file"),
        TEST("jasmine.scope.test")
    }

    var scope = Scope.TEST

    /** directory of the module containing the test config file */
    var workingDirectory = ""

    /** directory of the spec files, for [Scope.DIRECTORY] */
    var testDirectory = ""

    /** spec file, for [Scope.FILE] and [Scope.TEST] */
    var testFile = ""

    /** descriptions of the enclosing suites and of the suite or spec to run, for [Scope.TEST] */
    var testNames: List<String> = emptyList()

    /** true to show the browser window while the specs are executed. Only supported by a local Node.js interpreter. */
    var showBrowser = false

    override fun getConfigurationEditor(): SettingsEditor<ScoutJasmineRunConfiguration> = ScoutJasmineRunConfigurationEditor(project)

    override fun getState(executor: Executor, environment: ExecutionEnvironment) = ScoutJasmineRunProfileState(this, environment) { ScoutJasmineSpecSelection.of(this) }

    override fun checkConfiguration() {
        val moduleDir = resolveLocation().moduleDir
        if (ScoutJasmine.findScoutScripts(moduleDir) == null) throw RuntimeConfigurationError(message("jasmine.scout.cli.not.found", workingDirectory))
        if (NodeJsInterpreterRef.createProjectRef().resolve(project) == null) throw RuntimeConfigurationWarning(message("jasmine.no.node.interpreter"))
    }

    /**
     * Resolves the specs to run. They must exist and belong to the module: not to a nested module, not to node_modules and not outside the module.
     * @throws RuntimeConfigurationError if the module directory, the directory, the file or the suite or spec is invalid
     */
    fun resolveLocation(): SpecLocation {
        val moduleDir = ScoutJasmine.findDirectory(workingDirectory) ?: throw RuntimeConfigurationError(message("jasmine.invalid.working.directory"))
        if (ScoutJasmine.findTestModuleDir(moduleDir) != moduleDir) throw RuntimeConfigurationError(message("jasmine.no.test.config"))
        val location = when (scope) {
            Scope.MODULE -> moduleDir
            Scope.DIRECTORY -> ScoutJasmine.findDirectory(testDirectory) ?: throw RuntimeConfigurationError(message("jasmine.invalid.test.directory"))
            Scope.FILE, Scope.TEST -> ScoutJasmine.findFile(testFile) ?: throw RuntimeConfigurationError(message("jasmine.invalid.test.file"))
        }
        if (ScoutJasmine.findTestModuleDir(location) != moduleDir) throw RuntimeConfigurationError(message("jasmine.outside.working.directory"))
        if (scope == Scope.TEST && testNames.isEmpty()) throw RuntimeConfigurationError(message("jasmine.invalid.test.names"))
        return SpecLocation(moduleDir, location)
    }

    /**
     * @param location the module directory, the directory, the spec file or the spec file of the suite or spec, depending on the [Scope]
     */
    data class SpecLocation(val moduleDir: VirtualFile, val location: VirtualFile)

    override fun suggestedName(): String? = when (scope) {
        Scope.MODULE -> fileName(workingDirectory)
        Scope.DIRECTORY -> fileName(testDirectory)
        Scope.FILE -> fileName(testFile)
        Scope.TEST -> testNames.takeLast(2).joinToString(" > ").ifEmpty { null } // the suite and the spec
    }

    private fun fileName(path: String) = path.takeIf { it.isNotBlank() }?.let { PathUtil.getFileName(it) }

    override fun writeExternal(element: Element) {
        super.writeExternal(element)
        JDOMExternalizerUtil.writeField(element, SCOPE, scope.name)
        JDOMExternalizerUtil.writeField(element, WORKING_DIRECTORY, workingDirectory)
        JDOMExternalizerUtil.writeField(element, TEST_DIRECTORY, testDirectory)
        JDOMExternalizerUtil.writeField(element, TEST_FILE, testFile)
        JDOMExternalizerUtil.writeField(element, TEST_NAMES, ScoutJasmine.toJson(testNames))
        JDOMExternalizerUtil.writeField(element, SHOW_BROWSER, showBrowser.toString())
    }

    override fun readExternal(element: Element) {
        super.readExternal(element)
        scope = Scope.entries.firstOrNull { it.name == JDOMExternalizerUtil.readField(element, SCOPE) } ?: Scope.TEST
        workingDirectory = JDOMExternalizerUtil.readField(element, WORKING_DIRECTORY).orEmpty()
        testDirectory = JDOMExternalizerUtil.readField(element, TEST_DIRECTORY).orEmpty()
        testFile = JDOMExternalizerUtil.readField(element, TEST_FILE).orEmpty()
        testNames = JDOMExternalizerUtil.readField(element, TEST_NAMES)?.let { ScoutJasmine.fromJson(it) }.orEmpty()
        showBrowser = JDOMExternalizerUtil.readField(element, SHOW_BROWSER).toBoolean()
    }
}
