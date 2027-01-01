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

import com.intellij.lang.javascript.evaluation.JSTypeEvaluationLocationProvider
import com.intellij.lang.javascript.psi.JSObjectLiteralExpression
import com.intellij.lang.javascript.psi.JSProperty
import com.intellij.openapi.project.DumbService
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiReferenceBase
import com.intellij.psi.impl.source.resolve.ResolveCache

/**
 * Refers to the declaration of a property in a Scout JS model (e.g. in the TableModel).
 *
 * It is not contributed to the PSI of the IDE. Otherwise, all usages in the models would be found as implementations of the declaration.
 */
internal class JsModelPropertyReference private constructor(property: JSProperty, name: PsiElement) : PsiReferenceBase<JSProperty>(property, name.textRangeInParent, true) {

    override fun resolve(): PsiElement? {
        if (DumbService.isDumb(element.project)) return null
        return ResolveCache.getInstance(element.project).resolveWithCaching(this, { reference, _ -> reference.findDeclaration() }, false, false)
    }

    override fun handleElementRename(newElementName: String): PsiElement = element.setName(newElementName)

    private fun findDeclaration(): PsiElement? {
        val modelObject = (element.parent as? JSObjectLiteralExpression)?.let { JsModelObject.of(it) }
        if (modelObject != null) return modelObject.findProperty(element.name ?: return null)
        return JSTypeEvaluationLocationProvider.withTypeEvaluationLocation(element) { JsModelCompletionHelper.findPropertyDeclaration(element) }
    }

    companion object {
        /**
         * @return A reference to the declaration of the property if the given element is the name of a property in an object literal.
         */
        fun of(name: PsiElement): JsModelPropertyReference? {
            val property = name.parent as? JSProperty ?: return null
            if (property.isShorthanded || property.nameIdentifier != name) return null
            return JsModelPropertyReference(property, name)
        }
    }
}
