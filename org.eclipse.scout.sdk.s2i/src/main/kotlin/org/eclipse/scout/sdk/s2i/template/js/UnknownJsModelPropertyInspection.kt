/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * AI Disclosure: This file was partially AI-generated.
 * The AI-generated portions are made available under CC0-1.0
 * and not subject to the project's licence.
 *
 * SPDX-License-Identifier: EPL-2.0 and CC0-1.0
 */
package org.eclipse.scout.sdk.s2i.template.js

import com.intellij.codeInspection.AddToInspectionOptionListFix
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.LocalQuickFix
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.codeInspection.options.OptPane
import com.intellij.lang.javascript.psi.JSElementVisitor
import com.intellij.lang.javascript.psi.JSObjectLiteralExpression
import com.intellij.psi.PsiElementVisitor
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message

/**
 * Reports properties in Scout JS models that are neither declared in the model nor in the class of the object.
 */
class UnknownJsModelPropertyInspection : LocalInspectionTool() {

    /**
     * Names of the properties not reported. Must be public so that it is stored in the inspection profile.
     */
    @JvmField
    var ignoredProperties: MutableList<String> = ArrayList()

    override fun getOptionsPane(): OptPane = OptPane.pane(OptPane.stringList("ignoredProperties", message("ignored.properties")))

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor = object : JSElementVisitor() {
        override fun visitJSObjectLiteralExpression(node: JSObjectLiteralExpression) {
            val modelObject = JsModelObject.of(node) ?: return
            val unknownProperties = node.properties.mapNotNull { property ->
                val name = property.name?.takeUnless { it in ignoredProperties || modelObject.findProperty(it) != null } ?: return@mapNotNull null
                property.nameIdentifier?.let { name to it }
            }
            if (unknownProperties.isEmpty() || !modelObject.isComplete()) return
            unknownProperties.forEach { (name, identifier) ->
                holder.registerProblem(identifier, message("unknown.property.x.in.y", name, modelObject.model.name.orEmpty()), ignoreFix(name))
            }
        }
    }

    private fun ignoreFix(name: String): LocalQuickFix =
        AddToInspectionOptionListFix(this, message("ignore.property.x", name), name) { it.ignoredProperties }
}
