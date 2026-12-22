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
package org.eclipse.scout.sdk.s2i.jasmine

import com.intellij.execution.lineMarker.RunLineMarkerContributor
import com.intellij.lang.javascript.psi.JSCallExpression
import com.intellij.lang.javascript.psi.JSReferenceExpression
import com.intellij.psi.PsiElement

/**
 * Shows the run icon at the name of each describe() and it() in the spec files of Scout modules.
 */
class ScoutJasmineRunLineMarkerContributor : RunLineMarkerContributor() {

    override fun getInfo(element: PsiElement): Info? {
        if (element.firstChild != null) return null // leaf elements only
        val reference = element.parent as? JSReferenceExpression ?: return null
        if (reference.qualifier != null || reference.referenceNameElement != element || reference.referenceName !in ScoutJasmine.JASMINE_FUNCTIONS) return null
        val call = reference.parent as? JSCallExpression ?: return null
        if (call.methodExpression != reference) return null

        val target = ScoutJasmine.findSpecTarget(element) ?: return null
        if (target.callExpression != call) return null
        return withExecutorActions(icon(target))
    }

    private fun icon(target: ScoutJasmine.SpecTarget) =
        getTestStateIcon(ScoutJasmine.locationUrl(target.moduleDir.url, target.names), target.callExpression.project, target.suite)
}
