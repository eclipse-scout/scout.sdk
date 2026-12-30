/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.widgetmap

import com.intellij.lang.javascript.psi.JSFile
import com.intellij.lang.javascript.psi.ecmal4.JSClass
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiManager
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.search.PsiSearchHelper
import com.intellij.psi.search.UsageSearchContext
import com.intellij.psi.util.PsiTreeUtil
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment.Factory.computeInReadAction

/**
 * Searches the models whose WidgetMap might refer to a class. Must be called without read access.
 */
internal class WidgetMapUsageSearch(private val m_project: Project, private val m_indicator: ProgressIndicator) {

    private val m_usagesByName = HashMap<String, Usages>()

    /**
     * @return The model files that contain one of the [names] or the name of a subclass, or whose class does.
     */
    fun findModelsUsing(names: Collection<String>): Set<VirtualFile> {
        val models = LinkedHashSet<VirtualFile>()
        val visited = HashSet(names)
        val remaining = ArrayDeque(visited)
        while (remaining.isNotEmpty()) {
            val usages = m_usagesByName.computeIfAbsent(remaining.removeFirst()) { findUsages(it) }
            models.addAll(usages.models)
            usages.subclasses.filterTo(remaining) { visited.add(it) }
        }
        return models
    }

    private fun findUsages(name: String): Usages = computeInReadAction(m_project, progress = m_indicator) {
        val files = ArrayList<VirtualFile>()
        PsiSearchHelper.getInstance(m_project)
            .processCandidateFilesForText(GlobalSearchScope.projectScope(m_project), UsageSearchContext.ANY, true, name) { files.add(it) }
        val subclasses = files.asSequence()
            .mapNotNull { PsiManager.getInstance(m_project).findFile(it) as? JSFile }
            .flatMap { PsiTreeUtil.findChildrenOfType(it, JSClass::class.java) }
            .filter { clazz -> clazz.extendsList?.members.orEmpty().any { it.referenceText == name } }
            .mapNotNullTo(HashSet()) { it.name }
        Usages(files.mapNotNull { modelFileOf(it) }, subclasses)
    }

    private class Usages(val models: List<VirtualFile>, val subclasses: Set<String>)
}
