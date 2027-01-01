/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.template.js

import com.intellij.lang.javascript.psi.JSDefinitionExpression
import com.intellij.lang.javascript.psi.JSField
import com.intellij.lang.javascript.psi.JSFunction
import com.intellij.lang.javascript.psi.JSProperty
import com.intellij.openapi.application.QueryExecutorBase
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiReference
import com.intellij.psi.search.RequestResultProcessor
import com.intellij.psi.search.UsageSearchContext
import com.intellij.psi.search.searches.ReferencesSearch
import com.intellij.util.Processor

/**
 * Finds the usages of a property declaration in Scout JS models. The IDE only finds the ones for which it knows no other declaration (e.g. an index signature).
 */
class JsModelPropertyReferencesSearch : QueryExecutorBase<PsiReference, ReferencesSearch.SearchParameters>(true) {

    override fun processQuery(queryParameters: ReferencesSearch.SearchParameters, consumer: Processor<in PsiReference>) {
        val declaration = queryParameters.elementToSearch
        val name = when (declaration) {
            is JSField -> declaration.name
            is JSDefinitionExpression -> declaration.name
            is JSFunction -> declaration.name
            else -> null
        }
        if (name.isNullOrEmpty()) return
        queryParameters.optimizer.searchWord(name, queryParameters.effectiveSearchScope, UsageSearchContext.ANY, true, declaration, ModelPropertyProcessor(declaration))
    }

    private class ModelPropertyProcessor(private val m_declaration: PsiElement) : RequestResultProcessor(m_declaration) {
        override fun processTextOccurrence(element: PsiElement, offsetInElement: Int, consumer: Processor<in PsiReference>): Boolean {
            val property = element.parent as? JSProperty ?: return true
            val reference = JsModelPropertyReference.of(element)?.takeIf { it.isReferenceTo(m_declaration) } ?: return true
            return property.references.any { it.isReferenceTo(m_declaration) } /* already found by the IDE */ || consumer.process(reference)
        }
    }
}
