/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.nls.folding

import com.intellij.lang.ASTNode
import com.intellij.lang.folding.FoldingBuilderEx
import com.intellij.lang.folding.FoldingDescriptor
import com.intellij.openapi.editor.Document
import com.intellij.openapi.module.Module
import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiArrayType
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiExpression
import com.intellij.psi.PsiMethodCallExpression
import com.intellij.util.ConcurrencyUtil
import com.intellij.util.concurrency.AppExecutorUtil
import org.eclipse.scout.sdk.core.log.SdkLog
import org.eclipse.scout.sdk.core.s.nls.Translations.DependencyScope
import org.eclipse.scout.sdk.core.s.nls.manager.TranslationManager
import org.eclipse.scout.sdk.core.util.SdkException
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.translationStoreManagerCache
import org.eclipse.scout.sdk.s2i.containingModule
import org.eclipse.scout.sdk.s2i.controlFlowCause
import org.eclipse.scout.sdk.s2i.moduleDirPath
import org.eclipse.scout.sdk.s2i.nls.TranslationLanguageSpec.Companion.translationDependencyScope
import org.eclipse.scout.sdk.s2i.nls.TranslationManagerLoader
import org.eclipse.scout.sdk.s2i.settings.ScoutSettingsHelper
import java.util.concurrent.*
import java.util.regex.Matcher
import java.util.regex.Pattern

abstract class AbstractNlsFoldingBuilder : FoldingBuilderEx() {

    companion object {
        /**
         * Visible text content max length (without surrounding quotes)
         */
        const val FOLDING_MAX_LEN = 100

        /**
         * Visible placeholder text max length (without surrounding [PLACEHOLDER_START_CHAR] and [PLACEHOLDER_END_CHAR]
         */
        const val PLACEHOLDER_MAX_LEN = 60
        const val PLACEHOLDER_START_CHAR = '{'
        const val PLACEHOLDER_END_CHAR = '}'
        private val PLACEHOLDER_PATTERN = Pattern.compile("\\{(\\d{1,9})}")
    }

    override fun buildFoldRegions(root: PsiElement, document: Document, quick: Boolean): Array<FoldingDescriptor> {
        if (quick || !isFoldingOn()) {
            return emptyArray()
        }
        val start = System.currentTimeMillis()
        val scope = root.translationDependencyScope() ?: return emptyArray()
        val module = root.containingModule() ?: return emptyArray()
        val manager = getOrCreateManager(module, scope) ?: return emptyArray()
        val result = buildFoldRegions(root, manager).toTypedArray()
        SdkLog.debug("Folding region creation took {}ms.", System.currentTimeMillis() - start)
        return result
    }

    protected fun getOrCreateManager(module: Module, scope: DependencyScope): TranslationManager? {
        val cache = translationStoreManagerCache(module.project)
        val manager = cache.get(module.moduleDirPath(), scope)
        return manager ?: createManagerAsync(module, scope)
    }

    protected fun createManagerAsync(module: Module, scope: DependencyScope): TranslationManager? {
        val future = AppExecutorUtil.getAppExecutorService().submit(Callable {
            TranslationManagerLoader.createManager(module, scope, true)
        })

        return try {
            awaitCancelable(future)
        } catch (e: ProcessCanceledException) {
            throw e // folding computation canceled
        } catch (e: ExecutionException) {
            when (val controlFlow = e.controlFlowCause()) {
                null -> throw SdkException("Error loading translations for module '{}'.", module.name, e)
                is CancellationException -> null // only the loading has been canceled, not the folding computation
                else -> throw controlFlow
            }
        } catch (_: CancellationException) {
            null
        } catch (_: InterruptedException) {
            null
        } catch (_: TimeoutException) {
            null
        }
    }

    /**
     * Waits up to 2 seconds. Stops waiting as soon as the current folding computation is canceled (e.g. by a write action).
     */
    private fun awaitCancelable(future: Future<TranslationManager?>): TranslationManager? {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
        while (true) {
            ProgressManager.checkCanceled()
            try {
                return future.get(ConcurrencyUtil.DEFAULT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            } catch (e: TimeoutException) {
                if (System.nanoTime() >= deadline) throw e
            }
        }
    }

    abstract fun buildFoldRegions(root: PsiElement, manager: TranslationManager): List<FoldingDescriptor>

    override fun getPlaceholderText(node: ASTNode): String? = null

    override fun isCollapsedByDefault(node: ASTNode) = isFoldingOn()

    protected open fun createFoldingDescriptor(element: PsiElement, key: String, manager: TranslationManager): FoldingDescriptor? {
        val translation = manager.translation(key).orElse(null) ?: return null
        var text = translation.bestText(ScoutSettingsHelper.getTranslationLanguage(element.project)).orElse(null) ?: return null

        if (element is PsiMethodCallExpression) {
            val textArgs = messageArguments(element)
                .map { it.text }
                .map { PLACEHOLDER_START_CHAR + limitLength(it, PLACEHOLDER_MAX_LEN) + PLACEHOLDER_END_CHAR }
                .toTypedArray()
            if (textArgs.isNotEmpty()) {
                text = replacePlaceholders(text, textArgs)
            }
        }
        val prefixAndSuffix = textPrefixAndSuffix()
        return FoldingDescriptor(element.node, element.textRange, null, prefixAndSuffix + limitLength(text, FOLDING_MAX_LEN) + prefixAndSuffix, true, emptySet())
    }

    /**
     * @return The arguments that replace the placeholders of the text. These are the ones passed to the varargs parameter of the called method.
     */
    private fun messageArguments(call: PsiMethodCallExpression): List<PsiExpression> {
        val method = call.resolveMethod() ?: return emptyList()
        if (!method.isVarArgs) return emptyList()
        val messageArguments = call.argumentList.expressions.drop(method.parameterList.parametersCount - 1)
        if (messageArguments.singleOrNull()?.type is PsiArrayType) return emptyList() // the elements of the array are not known
        return messageArguments
    }

    protected open fun textPrefixAndSuffix(): String = "\""

    protected open fun replacePlaceholders(text: String, replacements: Array<String>): String = PLACEHOLDER_PATTERN.matcher(text).replaceAll {
        val index = Integer.parseInt(it.group(1))
        if (index >= 0 && index < replacements.size) {
            return@replaceAll Matcher.quoteReplacement(replacements[index])
        }
        PLACEHOLDER_START_CHAR + it.group(1) + PLACEHOLDER_END_CHAR
    }

    protected fun limitLength(text: String, maxLen: Int): String {
        if (text.length <= maxLen) return text
        val suffix = "..."
        return text.take(maxLen - suffix.length) + suffix
    }

    protected open fun isFoldingOn() = ScoutSettingsHelper.getCodeFoldingSettings().isCollapseTranslations()
}