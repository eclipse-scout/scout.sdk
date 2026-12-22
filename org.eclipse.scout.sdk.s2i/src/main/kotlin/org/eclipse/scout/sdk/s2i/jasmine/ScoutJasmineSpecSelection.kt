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

import com.intellij.execution.ExecutionException
import com.intellij.execution.configurations.RuntimeConfigurationException
import com.intellij.execution.testframework.AbstractTestProxy
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.VirtualFileManager
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment.Factory.computeInReadAction
import org.eclipse.scout.sdk.s2i.jasmine.ScoutJasmineRunConfiguration.Scope

/**
 * The suites and specs of a run, passed to the reporter script.
 * @param paths the paths (descriptions of the suites and of the spec) of the suites and specs to run, all specs if empty
 * @param moduleUrl the URL of the module directory, part of the location hints
 */
data class ScoutJasmineSpecSelection(val paths: List<List<String>>, val moduleUrl: String) {

    fun toJson() = ScoutJasmine.toJson(mapOf("paths" to paths, "moduleUrl" to moduleUrl))

    companion object {

        /**
         * @return the suites and specs of the scope of the configuration
         */
        fun of(configuration: ScoutJasmineRunConfiguration): ScoutJasmineSpecSelection {
            val (moduleDir, location) = try {
                configuration.resolveLocation()
            } catch (e: RuntimeConfigurationException) {
                throw ExecutionException(e.localizedMessage, e)
            }
            return of(configuration.project, configuration.scope, moduleDir, location, configuration.testNames)
        }

        /**
         * A file or directory selects its top-level suites: top-level suites with the same description in other spec files of the module are run too.
         * @param location the module directory, the directory, the spec file or the spec file of the suite or spec
         * @param names the descriptions of the suite or spec, for [Scope.TEST], not empty
         */
        fun of(project: Project, scope: Scope, moduleDir: VirtualFile, location: VirtualFile, names: List<String> = emptyList()): ScoutJasmineSpecSelection {
            val paths = when (scope) {
                Scope.MODULE -> emptyList()
                Scope.DIRECTORY -> topLevelSuitesOf(project, location) { ScoutJasmine.findSpecFileCandidates(project, location) }
                Scope.FILE -> topLevelSuitesOf(project, location) { listOf(location) }
                Scope.TEST -> listOf(names)
            }
            return ScoutJasmineSpecSelection(paths, moduleDir.url)
        }

        /**
         * @return the failed specs of the given tests, null if none of them has a location
         */
        fun ofFailedTests(tests: List<AbstractTestProxy>, moduleUrl: String): ScoutJasmineSpecSelection? {
            val paths = tests
                .filter { it.isLeaf }
                .mapNotNull { test -> test.locationUrl?.let { ScoutJasmine.parseLocationPath(VirtualFileManager.extractPath(it)) }?.second }
                .distinct()
            if (paths.isEmpty()) return null
            return ScoutJasmineSpecSelection(paths, moduleUrl)
        }

        /**
         * @return the paths of the distinct top-level suites of the spec files, in the order of the files
         */
        private fun topLevelSuitesOf(project: Project, scope: VirtualFile, specFiles: () -> List<VirtualFile>): List<List<String>> {
            val suites = computeInReadAction(project) { specFiles().flatMap { ScoutJasmine.topLevelSuites(project, it) }.distinct() }
            if (suites.isEmpty()) throw ExecutionException(message("jasmine.no.specs.found", scope.presentableUrl))
            return suites.map { listOf(it) }
        }
    }
}
