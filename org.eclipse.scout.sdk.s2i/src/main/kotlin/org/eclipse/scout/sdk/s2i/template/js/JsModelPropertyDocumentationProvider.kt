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
import org.eclipse.scout.sdk.s2i.template.js.JsModelCompletionHelper.toPsi

class JsModelPropertyDocumentationProvider : AbstractDocumentationProvider() {

    override fun getCustomDocumentationElement(editor: Editor, file: PsiFile, contextElement: PsiElement?, targetOffset: Int): PsiElement? {
        val element = contextElement ?: return null
        if (isReferenceInValue(element)) return null // show the documentation of the referenced element
        return JsModelPropertyReference.of(element)?.resolve() ?: JsModelCompletionHelper.findPropertyDeclaration(element)
    }

    override fun getDocumentationElementForLookupItem(psiManager: PsiManager, lookupObject: Any?, elementUnderCursor: PsiElement?): PsiElement? {
        val jsNameLookupElement = lookupObject as? JsModelCompletionHelper.JsNameLookupElement ?: return null
        return jsNameLookupElement.scoutJsProperty.toPsi()
    }

    private fun isReferenceInValue(element: PsiElement): Boolean {
        val value = PsiTreeUtil.getParentOfType(element, JSProperty::class.java, false)?.value ?: return false
        val reference = PsiTreeUtil.getParentOfType(element, JSReferenceExpression::class.java, false) ?: return false
        return PsiTreeUtil.isAncestor(value, reference, false)
    }
}
