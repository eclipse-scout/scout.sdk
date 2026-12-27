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

import com.intellij.codeInsight.intention.preview.IntentionPreviewInfo
import com.intellij.codeInspection.BatchQuickFix
import com.intellij.codeInspection.CommonProblemDescriptor
import com.intellij.codeInspection.LocalQuickFix
import com.intellij.codeInspection.ProblemDescriptor
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import org.eclipse.scout.sdk.core.s.nls.ITranslationStore
import org.eclipse.scout.sdk.core.s.nls.Translations
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment.Factory.callInIdeaEnvironment
import org.eclipse.scout.sdk.s2i.environment.reportErrors
import java.util.stream.Stream

class RemoveUnusedTranslationQuickFix(val key: String, val store: ITranslationStore) : LocalQuickFix, BatchQuickFix {

    private val m_familyName = message("remove.unused.translation")
    private val m_name = message("remove.unused.translation.x", key)

    override fun startInWriteAction() = false

    override fun getFamilyName() = m_familyName

    override fun getName() = m_name

    override fun applyFix(project: Project, descriptor: ProblemDescriptor) {
        removeTranslations(project, m_name, listOf(this))
    }

    override fun applyFix(project: Project, descriptors: Array<out CommonProblemDescriptor>, psiElementsToIgnore: List<PsiElement>, refreshViews: Runnable?) {
        val fixes = descriptors.flatMap { it.fixes.orEmpty().toList() }.filterIsInstance<RemoveUnusedTranslationQuickFix>()
        removeTranslations(project, m_familyName, fixes).thenRun {
            ApplicationManager.getApplication().invokeLater({ refreshViews?.run() }, project.disposed)
        }
    }

    override fun generatePreview(project: Project, previewDescriptor: ProblemDescriptor): IntentionPreviewInfo = IntentionPreviewInfo.EMPTY

    /**
     * Removes the translations of all fixes in one background task.
     */
    private fun removeTranslations(project: Project, title: String, fixes: List<RemoveUnusedTranslationQuickFix>) = callInIdeaEnvironment(project, title) { env, progress ->
        val keysByStore = fixes.groupBy({ it.store }, { it.key })
        progress.init(keysByStore.size * 2, title)
        keysByStore.forEach { (store, keys) ->
            val singleStoreManager = Translations.createManager(Stream.of(store)).orElse(null) ?: return@forEach
            singleStoreManager.reload(env, progress.newChild(1)) // in case the filesystem changed since the inspection was executed
            singleStoreManager.removeTranslations(keys.stream())
            singleStoreManager.flush(env, progress.newChild(1))
        }
    }.reportErrors(message("error.saving.translations"))
}