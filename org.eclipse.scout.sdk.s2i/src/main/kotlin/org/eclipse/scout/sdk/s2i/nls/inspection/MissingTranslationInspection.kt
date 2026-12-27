/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.nls.inspection

import com.intellij.codeInspection.InspectionManager
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.LocalQuickFix
import com.intellij.codeInspection.ProblemDescriptor
import com.intellij.codeInspection.ProblemHighlightType
import com.intellij.openapi.module.Module
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiRecursiveElementWalkingVisitor
import org.eclipse.scout.sdk.core.log.SdkLog
import org.eclipse.scout.sdk.core.s.nls.ITranslation
import org.eclipse.scout.sdk.core.s.nls.Translations
import org.eclipse.scout.sdk.core.s.nls.manager.TranslationManager
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.eclipse.scout.sdk.s2i.containingModule
import org.eclipse.scout.sdk.s2i.moduleDirPath
import org.eclipse.scout.sdk.s2i.nls.TranslationLanguageSpec.Companion.translationDependencyScope
import org.eclipse.scout.sdk.s2i.nls.TranslationLanguageSpec.Companion.translationSpec
import org.eclipse.scout.sdk.s2i.nls.TranslationManagerCache.Companion.createCacheKey
import org.eclipse.scout.sdk.s2i.nls.TranslationManagerLoader.createManager
import org.eclipse.scout.sdk.s2i.nls.TranslationManagerLoader.uiTextKeys
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.stream.Collectors.toSet

open class MissingTranslationInspection : LocalInspectionTool() {

    private val m_cachedKeysByProject = ConcurrentHashMap<Project, MutableMap<Pair<Path, Translations.DependencyScope?>, KeysOfModule>>()

    override fun checkFile(file: PsiFile, manager: InspectionManager, isOnTheFly: Boolean): Array<ProblemDescriptor> {
        val nlsDependencyScope = file.translationDependencyScope() ?: return ProblemDescriptor.EMPTY_ARRAY
        try {
            val translationKeys = translationKeysIn(file).ifEmpty { return ProblemDescriptor.EMPTY_ARRAY }
            val module = file.containingModule(false) ?: return ProblemDescriptor.EMPTY_ARRAY
            return if (isOnTheFly) {
                val translationManager = createManager(module, nlsDependencyScope, true) ?: return ProblemDescriptor.EMPTY_ARRAY
                createProblems(translationKeys, translationManager::containsKey, uiTextKeys(module, nlsDependencyScope), manager, true)
            } else {
                // batch inspection run: create cache. Will be removed in cleanup function
                val cacheKey = createCacheKey(module.moduleDirPath(), nlsDependencyScope)
                val projectCache = m_cachedKeysByProject.computeIfAbsent(file.project) { ConcurrentHashMap() }
                val keys = projectCache[cacheKey]
                    ?: loadKeys(module, nlsDependencyScope).let { projectCache.putIfAbsent(cacheKey, it) ?: it } // not within computeIfAbsent: waiting threads could not be canceled
                if (keys.existing.isEmpty()) {
                    // there are no translations at all. it is no scout module
                    return ProblemDescriptor.EMPTY_ARRAY
                }
                createProblems(translationKeys, keys.existing::contains, keys.availableInUi, manager, false)
            }
        } catch (e: Exception) {
            SdkLog.error("Failed to check for missing translations in {}.", file, e)
            return ProblemDescriptor.EMPTY_ARRAY
        }
    }

    private fun loadKeys(module: Module, scope: Translations.DependencyScope) = createManager(module, scope)
        ?.let { KeysOfModule(keysOfManager(it), uiTextKeys(module, scope)) }
        ?: KeysOfModule(emptySet(), null) // do not use null because the ConcurrentHashMap does not store null values

    private fun keysOfManager(manager: TranslationManager): Set<String> = manager.allTranslations().map(ITranslation::key).collect(toSet())

    private fun translationKeysIn(file: PsiFile): List<Pair<PsiElement, String>> {
        val result = ArrayList<Pair<PsiElement, String>>()
        file.accept(object : PsiRecursiveElementWalkingVisitor() {
            override fun visitElement(element: PsiElement) {
                super.visitElement(element)
                element.translationSpec()?.resolveTranslationKey()?.let { result.add(element to it) }
            }
        })
        return result
    }

    private fun createProblems(translationKeys: List<Pair<PsiElement, String>>, isExisting: (String) -> Boolean, availableInUi: Set<String>?, manager: InspectionManager, isOnTheFly: Boolean): Array<ProblemDescriptor> =
        translationKeys.mapNotNull { (element, translationKey) ->
            if (!isExisting(translationKey)) {
                val quickFix = if (isOnTheFly) AddMissingTranslationQuickFix(translationKey) else null
                toProblemDescription(element, message("missing.translation.for.key.x", translationKey), quickFix, manager, isOnTheFly)
            } else if (availableInUi?.contains(translationKey) == false) {
                toProblemDescription(element, message("translation.x.not.in.ui.text.contributor", translationKey), null, manager, isOnTheFly)
            } else null
        }.toTypedArray()

    protected fun toProblemDescription(element: PsiElement, message: String, quickFix: LocalQuickFix?, manager: InspectionManager, isOnTheFly: Boolean): ProblemDescriptor =
        manager.createProblemDescriptor(element, message, quickFix, ProblemHighlightType.WARNING, isOnTheFly)

    override fun cleanup(project: Project) {
        m_cachedKeysByProject.remove(project)?.clear()
        super.cleanup(project)
    }

    /**
     * @property existing All keys having a translation.
     * @property availableInUi The keys available in the browser or null if there is no restriction.
     */
    private class KeysOfModule(val existing: Set<String>, val availableInUi: Set<String>?)
}