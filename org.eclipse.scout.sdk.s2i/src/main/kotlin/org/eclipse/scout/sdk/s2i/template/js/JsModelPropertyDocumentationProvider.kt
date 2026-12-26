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

import com.intellij.lang.documentation.AbstractDocumentationProvider
import com.intellij.lang.javascript.psi.JSProperty
import com.intellij.lang.javascript.psi.JSReferenceExpression
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.psi.util.PsiTreeUtil
import org.eclipse.scout.sdk.core.s.model.js.prop.ScoutJsProperty
import org.eclipse.scout.sdk.s2i.model.typescript.IdeaJavaScriptAssignmentExpressionAsField
import org.eclipse.scout.sdk.s2i.model.typescript.IdeaJavaScriptField

class JsModelPropertyDocumentationProvider : AbstractDocumentationProvider() {

    override fun getCustomDocumentationElement(editor: Editor, file: PsiFile, contextElement: PsiElement?, targetOffset: Int): PsiElement? {
        val element = contextElement ?: return null
        if (isReferenceInValue(element)) return null // show the documentation of the referenced element
        val info = JsModelCompletionHelper.getPropertyValueInfo(element, "") ?: return null
        val scoutObject = info.declaringScoutObjectByObjectType() ?: return null
        val property = scoutObject
            .findProperties()
            .withSupers(true)
            .withName(info.propertyName)
            .first().orElse(null) ?: return null
        return propertyToPsi(property)
    }

    override fun getDocumentationElementForLookupItem(psiManager: PsiManager, lookupObject: Any?, elementUnderCursor: PsiElement?): PsiElement? {
        val jsNameLookupElement = lookupObject as? JsModelCompletionHelper.JsNameLookupElement ?: return null
        return propertyToPsi(jsNameLookupElement.scoutJsProperty)
    }

    private fun isReferenceInValue(element: PsiElement): Boolean {
        val value = PsiTreeUtil.getParentOfType(element, JSProperty::class.java, false)?.value ?: return false
        val reference = PsiTreeUtil.getParentOfType(element, JSReferenceExpression::class.java, false) ?: return false
        return PsiTreeUtil.isAncestor(value, reference, false)
    }

    private fun propertyToPsi(property: ScoutJsProperty): PsiElement? = when (val spi = property.field().spi()) {
        is IdeaJavaScriptField -> spi.javaScriptField
        is IdeaJavaScriptAssignmentExpressionAsField -> spi.javaScriptAssignmentExpression.definitionExpression
        else -> null
    }
}