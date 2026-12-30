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
package org.eclipse.scout.sdk.s2i.derived.java

import com.intellij.ide.highlighter.JavaFileType
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.refreshAndFindVirtualFileOrDirectory
import com.intellij.psi.PsiClass
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.search.PsiSearchHelper
import com.intellij.psi.search.searches.ClassInheritorsSearch
import org.eclipse.scout.sdk.core.s.derived.IDerivedResourceHandler
import org.eclipse.scout.sdk.s2i.derived.DependentSourceSearch
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment.Factory.computeInReadAction
import java.nio.file.Path
import kotlin.io.path.nameWithoutExtension
import kotlin.jvm.optionals.getOrNull

/**
 * Finds the Java files that depend on changed files.
 *
 * A file depends on a changed file if
 * 1. it is the changed file itself
 * 2. it contains the name of the changed file or of one of its source types
 * 3. it contains a subclass of a source type.
 */
object JavaDependentSourceSearch : DependentSourceSearch {

    override fun search(changedFiles: Map<Path, Collection<IDerivedResourceHandler>>, project: Project, indicator: ProgressIndicator): Map<VirtualFile, Set<Path>> {
        val changedFilesByName = HashMap<String, MutableSet<Path>>()
        val changedFilesByType = HashMap<PsiClass, MutableSet<Path>>()
        val result = HashMap<VirtualFile, MutableSet<Path>>()
        changedFiles.forEach { (changedFile, handlers) ->
            changedFile.refreshAndFindVirtualFileOrDirectory()?.let { result.add(it, setOf(changedFile)) }
            changedFilesByName.add(changedFile.nameWithoutExtension, setOf(changedFile))
            val sourceTypes = handlers.mapNotNull { (it.source().getOrNull() as? DerivedResourceInputWithIdea)?.type }
            readAction(project, indicator) { sourceTypes.filter { it.isValid }.map { it.name to it.withInnerClasses().toList() } }.forEach { (name, typeWithInnerClasses) ->
                name?.let { changedFilesByName.add(it, setOf(changedFile)) }
                typeWithInnerClasses.forEach { changedFilesByType.add(it, setOf(changedFile)) }
            }
        }

        changedFilesByName.forEach { (name, files) -> filesWithWord(name, project, indicator).forEach { result.add(it, files) } }
        changedFilesByType.forEach { (type, files) -> filesWithSubclassOf(type, project, indicator).forEach { result.add(it, files) } }
        return result
    }

    private fun filesWithWord(word: String, project: Project, indicator: ProgressIndicator): Set<VirtualFile> = readAction(project, indicator) {
        val javaScope = GlobalSearchScope.getScopeRestrictedByFileTypes(GlobalSearchScope.projectScope(project), JavaFileType.INSTANCE)
        val files = HashSet<VirtualFile>()
        PsiSearchHelper.getInstance(project).processAllFilesWithWord(word, javaScope, { files.add(it.virtualFile); true }, true)
        files
    }

    private fun filesWithSubclassOf(type: PsiClass, project: Project, indicator: ProgressIndicator): Set<VirtualFile> = readAction(project, indicator) {
        if (!type.isValid) return@readAction emptySet()
        ClassInheritorsSearch.search(type, GlobalSearchScope.projectScope(project), true).findAll().mapNotNullTo(HashSet()) { it.containingFile?.virtualFile }
    }

    private fun <T> readAction(project: Project, indicator: ProgressIndicator, task: () -> T): T {
        indicator.checkCanceled()
        return computeInReadAction(project) { task() }
    }

    private fun PsiClass.withInnerClasses(): Sequence<PsiClass> = sequenceOf(this) + innerClasses.asSequence().flatMap { it.withInnerClasses() }

    private fun <K> MutableMap<K, MutableSet<Path>>.add(key: K, files: Set<Path>) = computeIfAbsent(key) { HashSet() }.addAll(files)
}
