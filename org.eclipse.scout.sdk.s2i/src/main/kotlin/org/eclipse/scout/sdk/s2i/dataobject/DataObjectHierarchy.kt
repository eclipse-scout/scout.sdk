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
package org.eclipse.scout.sdk.s2i.dataobject

import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiClass
import com.intellij.psi.PsiJavaFile
import com.intellij.psi.PsiManager
import com.intellij.psi.search.GlobalSearchScope.allScope
import com.intellij.psi.search.GlobalSearchScope.projectScope
import com.intellij.psi.util.InheritanceUtil
import org.eclipse.scout.sdk.core.s.java.apidef.ScoutApi
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment.Factory.computeInReadAction
import org.eclipse.scout.sdk.s2i.findTypesByName
import org.eclipse.scout.sdk.s2i.newSubTypeHierarchy

/**
 * The source files of a project containing data objects together with their inheritance relations.
 */
internal class DataObjectHierarchy private constructor(private val m_directSubclassFiles: Map<VirtualFile, Set<VirtualFile>>) {

    companion object {
        /**
         * Searches all data objects of the project.
         *
         * Must be called without read access so that the search makes progress even if it is interrupted by write actions.
         */
        fun search(project: Project, indicator: ProgressIndicator? = null): DataObjectHierarchy =
            searchSubclasses(dataObjectInterfaces().flatMap { project.findTypesByName(it) }, project, indicator)

        /**
         * Searches the data objects in the given [files] and all their subclasses.
         *
         * Must be called without read access so that the search makes progress even if it is interrupted by write actions.
         */
        fun search(files: Collection<VirtualFile>, project: Project, indicator: ProgressIndicator? = null): DataObjectHierarchy =
            searchSubclasses(files.flatMap { file -> computeInReadAction(project, progress = indicator) { dataObjectsIn(file, project) } }, project, indicator)

        private fun dataObjectInterfaces() = ScoutApi.allKnown().map { it.IDoEntity().fqn() }.distinct().toList()

        private fun dataObjectsIn(file: VirtualFile, project: Project): List<PsiClass> {
            if (!file.isValid) return emptyList()
            val types = (PsiManager.getInstance(project).findFile(file) as? PsiJavaFile)?.classes ?: return emptyList()
            val interfaces = dataObjectInterfaces()
            return types.asSequence()
                .flatMap { withInnerClasses(it) }
                .filter { type -> interfaces.any { InheritanceUtil.isInheritor(type, it) } }
                .toList()
        }

        private fun withInnerClasses(type: PsiClass): Sequence<PsiClass> = sequenceOf(type) + type.innerClasses.asSequence().flatMap { withInnerClasses(it) }

        private fun searchSubclasses(rootTypes: Collection<PsiClass>, project: Project, indicator: ProgressIndicator?): DataObjectHierarchy {
            val sourceScope = projectScope(project)
            val directSubclassFiles = HashMap<VirtualFile, MutableSet<VirtualFile>>()
            val visited = HashSet(rootTypes)
            val toVisit = ArrayDeque(rootTypes)
            while (toVisit.isNotEmpty()) {
                indicator?.checkCanceled()
                val type = toVisit.removeFirst()
                val (file, subclasses) = computeInReadAction(project, progress = indicator) {
                    if (!type.isValid) return@computeInReadAction null to emptyMap()
                    type.containingFile?.virtualFile?.takeIf { sourceScope.contains(it) } to type.newSubTypeHierarchy(allScope(project), checkDeep = false, includeAnonymous = false, includeRoot = false)
                        .findAll()
                        .associateWith { it.containingFile?.virtualFile }
                }
                subclasses.keys.filterTo(toVisit) { visited.add(it) } // also classes of libraries because they might have subclasses in the project
                if (file == null) continue
                subclasses.values.filterNotNullTo(directSubclassFiles.computeIfAbsent(file) { LinkedHashSet() })
            }
            return DataObjectHierarchy(directSubclassFiles)
        }
    }

    fun files(): Set<VirtualFile> = m_directSubclassFiles.keys

    /**
     * @return All files containing a direct or indirect subclass of a class in the given [files]. Includes a given file only if it contains such a subclass as well.
     */
    fun subclassFilesOf(files: Collection<VirtualFile>): Set<VirtualFile> {
        val result = LinkedHashSet<VirtualFile>()
        val toVisit = ArrayDeque(files)
        while (toVisit.isNotEmpty()) {
            m_directSubclassFiles[toVisit.removeFirst()].orEmpty().filter { it in m_directSubclassFiles }.filterTo(toVisit) { result.add(it) }
        }
        return result
    }
}
