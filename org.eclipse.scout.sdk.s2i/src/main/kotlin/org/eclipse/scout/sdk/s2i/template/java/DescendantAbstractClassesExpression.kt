/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.template.java

import com.intellij.codeInsight.completion.JavaPsiClassReferenceElement
import com.intellij.codeInsight.lookup.LookupElement
import com.intellij.codeInsight.template.Expression
import com.intellij.codeInsight.template.ExpressionContext
import com.intellij.codeInsight.template.Result
import com.intellij.codeInsight.template.TextResult
import com.intellij.openapi.module.Module
import com.intellij.psi.PsiClass
import com.intellij.psi.PsiModifier
import com.intellij.psi.SmartPointerManager
import com.intellij.psi.SmartPsiElementPointer
import com.intellij.psi.search.GlobalSearchScope.moduleWithDependenciesAndLibrariesScope
import org.eclipse.scout.sdk.s2i.findTypeByName
import org.eclipse.scout.sdk.s2i.newSubTypeHierarchy

/**
 * Template expression offering the given classes. The first class is the default.
 * @param m_classes The classes as returned by [findDescendants].
 * @param m_defaultFqn The fully qualified name to use if there is no class.
 */
class DescendantAbstractClassesExpression(private val m_classes: List<SmartPsiElementPointer<PsiClass>>, private val m_defaultFqn: String) : Expression() {

    companion object {
        /**
         * Searches all abstract subclasses of a class. This may take some time and requires a read action.
         * @return The class with name [defaultFqn] (if existing) followed by all other abstract subclasses of the class with name [baseFqn].
         */
        fun findDescendants(module: Module, baseFqn: String, defaultFqn: String): List<SmartPsiElementPointer<PsiClass>> {
            val baseClass = module.findTypeByName(baseFqn) ?: return emptyList()
            val descendants = baseClass.newSubTypeHierarchy(moduleWithDependenciesAndLibrariesScope(module, true), checkDeep = true, includeAnonymous = false, includeRoot = false)
                .filter { !it.isInterface }
                .filter { it.hasModifierProperty(PsiModifier.ABSTRACT) }
                .filter { it.qualifiedName != defaultFqn }
            val pointerManager = SmartPointerManager.getInstance(module.project)
            return (listOfNotNull(module.findTypeByName(defaultFqn)) + descendants).map { pointerManager.createSmartPsiElementPointer(it) }
        }
    }

    override fun calculateResult(context: ExpressionContext?): Result =
        m_classes.firstNotNullOfOrNull { it.element }
            ?.let { PsiExpressionEnumMacro.PsiElementResult(it, it.qualifiedName ?: "") }
            ?: TextResult(m_defaultFqn)

    override fun calculateLookupItems(context: ExpressionContext?): Array<LookupElement> =
        m_classes.mapNotNull { it.element }
            .map { JavaPsiClassReferenceElement(it) }
            .toTypedArray()
}
