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

import com.intellij.execution.Location
import com.intellij.execution.PsiLocation
import com.intellij.execution.testframework.sm.runner.SMTestLocator
import com.intellij.javascript.testFramework.JsTestSelector
import com.intellij.javascript.testFramework.jasmine.JasmineFileStructureBuilder
import com.intellij.lang.javascript.psi.JSFile
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.psi.PsiManager
import com.intellij.psi.search.GlobalSearchScope

/**
 * Resolves the location hints of the reporter script: a JSON array of the module directory URL and the descriptions of the suites and the spec.
 * The suite or spec is searched in the spec files of the module having its top-level suite.
 */
object ScoutJasmineTestLocator : SMTestLocator {

    override fun getLocation(protocol: String, path: String, project: Project, scope: GlobalSearchScope): List<Location<*>> {
        if (protocol != ScoutJasmine.LOCATION_PROTOCOL || DumbService.isDumb(project)) return emptyList()
        val (moduleUrl, names) = ScoutJasmine.parseLocationPath(path) ?: return emptyList()
        val moduleDir = VirtualFileManager.getInstance().findFileByUrl(moduleUrl)?.takeIf { it.isDirectory } ?: return emptyList()
        val psiManager = PsiManager.getInstance(project)
        return ScoutJasmine.findSpecFilesWithTopLevelSuite(project, moduleDir, names.first()).mapNotNull { file ->
            val jsFile = psiManager.findFile(file) as? JSFile ?: return@mapNotNull null
            val structure = JasmineFileStructureBuilder.getInstance().fetchCachedTestFileStructure(jsFile)
            val element = structure.findPsiElement(JsTestSelector(names.dropLast(1), names.last()))
                ?: structure.findPsiElement(JsTestSelector(names, true))
                ?: return@mapNotNull null
            PsiLocation(element)
        }
    }
}
