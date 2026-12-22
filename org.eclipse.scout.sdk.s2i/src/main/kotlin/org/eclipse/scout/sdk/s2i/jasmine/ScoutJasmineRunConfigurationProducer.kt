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

import com.intellij.execution.actions.ConfigurationContext
import com.intellij.execution.actions.LazyRunConfigurationProducer
import com.intellij.lang.javascript.psi.JSFile
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.openapi.util.Ref
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiDirectory
import com.intellij.psi.PsiElement
import org.eclipse.scout.sdk.s2i.jasmine.ScoutJasmineRunConfiguration.Scope
import org.jetbrains.jps.model.java.JavaModuleSourceRootTypes

/**
 * Creates run configurations for a suite or spec, a spec file, a directory of a module or a module directory.
 */
class ScoutJasmineRunConfigurationProducer : LazyRunConfigurationProducer<ScoutJasmineRunConfiguration>() {

    override fun getConfigurationFactory() = scoutJasmineConfigurationType().factory

    override fun setupConfigurationFromContext(configuration: ScoutJasmineRunConfiguration, context: ConfigurationContext, sourceElement: Ref<PsiElement>): Boolean {
        val target = findTarget(context.psiLocation) ?: return false
        configuration.scope = target.scope
        configuration.workingDirectory = target.moduleDir.path
        configuration.testDirectory = target.directory?.path.orEmpty()
        configuration.testFile = target.file?.path.orEmpty()
        configuration.testNames = target.names
        configuration.setGeneratedName()
        sourceElement.set(target.element)
        return true
    }

    override fun isConfigurationFromContext(configuration: ScoutJasmineRunConfiguration, context: ConfigurationContext): Boolean {
        val target = findTarget(context.psiLocation) ?: return false
        return configuration.scope == target.scope
                && configuration.workingDirectory == target.moduleDir.path
                && when (target.scope) {
            Scope.MODULE -> true
            Scope.DIRECTORY -> configuration.testDirectory == target.directory?.path
            Scope.FILE -> configuration.testFile == target.file?.path
            Scope.TEST -> configuration.testFile == target.file?.path && configuration.testNames == target.names
        }
    }

    private fun findTarget(element: PsiElement?): Target? {
        if (element is PsiDirectory) {
            val dir = element.virtualFile
            val moduleDir = ScoutJasmine.findTestModuleDir(dir) ?: return null
            return when {
                dir == moduleDir -> Target(Scope.MODULE, moduleDir, element)
                isInJavaSourceRoot(element.project, dir, moduleDir) -> null
                else -> Target(Scope.DIRECTORY, moduleDir, element, directory = dir)
            }
        }

        val jsFile = element?.containingFile as? JSFile ?: return null
        ScoutJasmine.findSpecTarget(element)?.let { return Target(Scope.TEST, it.moduleDir, it.callExpression, file = it.file, names = it.names) }
        val file = jsFile.virtualFile?.takeIf { ScoutJasmine.topLevelSuites(jsFile.project, it).isNotEmpty() } ?: return null
        val moduleDir = ScoutJasmine.findTestModuleDir(file) ?: return null
        return Target(Scope.FILE, moduleDir, jsFile, file = file)
    }

    /**
     * @return true if the directory belongs to a Java source root below the module directory, e.g. `src/main/java`
     */
    private fun isInJavaSourceRoot(project: Project, dir: VirtualFile, moduleDir: VirtualFile): Boolean {
        val index = ProjectFileIndex.getInstance(project)
        val sourceRoot = index.getSourceRootForFile(dir) ?: return false
        return VfsUtilCore.isAncestor(moduleDir, sourceRoot, true) && index.isUnderSourceRootOfType(dir, JavaModuleSourceRootTypes.SOURCES)
    }

    private data class Target(
        val scope: Scope,
        val moduleDir: VirtualFile,
        val element: PsiElement,
        val directory: VirtualFile? = null,
        val file: VirtualFile? = null,
        val names: List<String> = emptyList()
    )
}
