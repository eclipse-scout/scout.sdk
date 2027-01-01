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

import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.codeInsight.daemon.LineMarkerProviderDescriptor
import com.intellij.codeInsight.navigation.NavigationGutterIconBuilder
import com.intellij.icons.AllIcons
import com.intellij.lang.javascript.evaluation.JSTypeEvaluationLocationProvider
import com.intellij.lang.javascript.psi.JSDefinitionExpression
import com.intellij.lang.javascript.psi.JSObjectLiteralExpression
import com.intellij.lang.javascript.psi.JSProperty
import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiElement
import org.eclipse.scout.sdk.core.s.model.js.ScoutJsCoreConstants
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.eclipse.scout.sdk.s2i.template.js.JsModelCompletionHelper.toPsi

private val EXCLUDED_PROPERTIES = setOf(ScoutJsCoreConstants.PROPERTY_NAME_ID, ScoutJsCoreConstants.PROPERTY_NAME_OBJECT_TYPE) // are part of almost all objects

/**
 * Shows a gutter icon for the properties of Scout JS models to navigate to the corresponding field of the widget (e.g. from `columns` to `Table.columns`).
 */
class JsModelPropertyLineMarkerProvider : LineMarkerProviderDescriptor() {

    override fun getName() = message("scout.js.widget.property")

    override fun getIcon() = AllIcons.Gutter.ImplementedMethod

    override fun getLineMarkerInfo(element: PsiElement): LineMarkerInfo<*>? = null // see collectSlowLineMarkers

    override fun collectSlowLineMarkers(elements: List<PsiElement>, result: MutableCollection<in LineMarkerInfo<*>>) {
        val objectsByLiteral = HashMap<JSObjectLiteralExpression, JsModelObject?>()
        elements.forEach { element ->
            ProgressManager.checkCanceled()
            val property = element.parent as? JSProperty ?: return@forEach
            val name = property.name?.takeUnless { it in EXCLUDED_PROPERTIES } ?: return@forEach
            if (property.nameIdentifier != element) return@forEach
            val literal = property.parent as? JSObjectLiteralExpression ?: return@forEach
            if (literal !in objectsByLiteral) objectsByLiteral[literal] = JsModelObject.of(literal)
            val (widgetProperty, widgetName) = findWidgetProperty(property, name, objectsByLiteral[literal]) ?: return@forEach
            result.add(
                NavigationGutterIconBuilder.create(icon)
                    .setTargets(widgetProperty)
                    .setTooltipText(message("go.to.property.x.of.y", name, widgetName))
                    .createLineMarkerInfo(element)
            )
        }
    }

    /**
     * @return The declaration of the property in the widget and the name of the widget.
     */
    private fun findWidgetProperty(property: JSProperty, name: String, modelObject: JsModelObject?): Pair<PsiElement, String>? {
        if (modelObject != null) return modelObject.findWidgetProperty(name)?.let { it to modelObject.widget.name.orEmpty() }

        // JavaScript widget or object without objectType
        val scoutJsProperty = JSTypeEvaluationLocationProvider.withTypeEvaluationLocation(property) { JsModelCompletionHelper.findScoutJsProperty(property) } ?: return null
        val widget = scoutJsProperty.scoutJsObject()
        val declaration = scoutJsProperty.toPsi() as? JSDefinitionExpression // e.g. this.myProperty = 1;
            ?: JsModelObject.classOf(widget)?.let { JsModelObject.findMember(it, name) }
            ?: return null
        return declaration to widget.name()
    }
}
