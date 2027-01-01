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

import com.intellij.codeInsight.navigation.actions.GotoDeclarationHandler
import com.intellij.lang.javascript.frameworks.JSFrameworkSpecificHandler
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiElement

/**
 * Uses the declaration of the property at the caret as target if a property in a Scout JS model is selected.
 */
class JsModelPropertyTargetHandler : GotoDeclarationHandler, JSFrameworkSpecificHandler {

    /**
     * Go to declaration
     */
    override fun getGotoDeclarationTargets(sourceElement: PsiElement?, offset: Int, editor: Editor?): Array<PsiElement>? =
        sourceElement?.let { JsModelPropertyReference.of(it) }?.resolve()?.let { arrayOf(it) }

    /**
     * Other actions, e.g. rename or find usages
     */
    override fun adjustTargetElement(editor: Editor?, offset: Int, flags: Int, targetElement: PsiElement): PsiElement {
        val file = editor?.let { PsiDocumentManager.getInstance(targetElement.project).getPsiFile(it.document) } ?: return targetElement
        return sequenceOf(offset, offset - 1) // the caret might be at the end of the name
            .firstNotNullOfOrNull { file.findElementAt(it)?.let { name -> JsModelPropertyReference.of(name) }?.resolve() }
            ?: targetElement
    }
}
