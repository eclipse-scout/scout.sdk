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

import com.intellij.ide.highlighter.JavaFileType
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiJavaFile
import com.intellij.psi.PsiManager
import com.intellij.psi.search.FileTypeIndex
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.search.SearchScope
import org.eclipse.scout.sdk.core.s.derived.IDerivedResourceHandler
import org.eclipse.scout.sdk.s2i.dataobject.DoConvenienceMethodsUpdateHandlerFactory.MAX_FILES_OF_SMALL_SCOPE
import org.eclipse.scout.sdk.s2i.derived.java.DerivedResourceInputWithIdea
import org.eclipse.scout.sdk.s2i.derived.java.JavaDerivedResourceHandlerFactory
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment.Factory.computeInReadAction
import org.eclipse.scout.sdk.s2i.resolveLocalPath

/**
 * Creates a handler for each file in the scope that contains data objects and for all files with subclasses of these data objects.
 */
internal object DoConvenienceMethodsUpdateHandlerFactory : JavaDerivedResourceHandlerFactory() {

    private const val MAX_FILES_OF_SMALL_SCOPE = 100
    private const val MAX_FILES_PER_READ_ACTION = 100

    /**
     * A file might contain a data object and a subclass of it. The methods of the subclass depend on the ones created for its super class.
     */
    override val isDependentOnOwnFiles get() = true

    override fun createHandlersFor(scope: SearchScope, project: Project, indicator: ProgressIndicator): Sequence<IDerivedResourceHandler> {
        val hierarchy = findFilesOfSmallScope(scope, project, indicator)
            ?.let { DataObjectHierarchy.search(it, project, indicator) }
            ?: DataObjectHierarchy.search(project, indicator)
        val filesInScope = hierarchy.files()
            .chunked(MAX_FILES_PER_READ_ACTION)
            .flatMap { files -> computeInReadAction(project, progress = indicator) { files.filter { it.isValid && scope.contains(it) } } }
        return createHandlers(filesInScope + hierarchy.subclassFilesOf(filesInScope), project, indicator)
    }

    /**
     * @return The Java files in the scope or null if there are more than [MAX_FILES_OF_SMALL_SCOPE].
     */
    private fun findFilesOfSmallScope(scope: SearchScope, project: Project, indicator: ProgressIndicator): List<VirtualFile>? {
        if (scope !is GlobalSearchScope) return null
        return computeInReadAction(project, progress = indicator) {
            val files = ArrayList<VirtualFile>()
            FileTypeIndex.processFiles(JavaFileType.INSTANCE, { files.add(it) && files.size <= MAX_FILES_OF_SMALL_SCOPE }, scope)
            files.takeIf { it.size <= MAX_FILES_OF_SMALL_SCOPE }
        }
    }

    private fun createHandlers(files: Collection<VirtualFile>, project: Project, indicator: ProgressIndicator): Sequence<IDerivedResourceHandler> = files.asSequence()
        .distinct()
        .mapNotNull { computeInReadAction(project, progress = indicator) { createHandler(it, project) } }

    private fun createHandler(file: VirtualFile, project: Project): IDerivedResourceHandler? {
        if (!file.isValid || !file.isWritable) return null
        val path = file.resolveLocalPath() ?: return null
        val types = (PsiManager.getInstance(project).findFile(file) as? PsiJavaFile)?.classes ?: return null
        val primaryType = types.firstOrNull { it.name == file.nameWithoutExtension } ?: types.firstOrNull() ?: return null
        return DoConvenienceMethodsUpdateHandler(DerivedResourceInputWithIdea(primaryType), path)
    }
}
