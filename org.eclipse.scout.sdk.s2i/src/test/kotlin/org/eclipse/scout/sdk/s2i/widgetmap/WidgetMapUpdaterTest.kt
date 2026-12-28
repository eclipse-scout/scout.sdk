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
package org.eclipse.scout.sdk.s2i.widgetmap

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.search.GlobalSearchScope
import org.eclipse.scout.sdk.s2i.environment.IdeaProgress

class WidgetMapUpdaterTest : AbstractWidgetMapTest("models/additionalTypeBeforeModelWithoutMarkerComment") {

    fun testInvalidModelIsSkipped() {
        val otherModel = myFixture.copyFileToProject("$modelPath/${modelFileName()}", "${modelTargetPath()}/OtherFormModel.ts")
        val updates = WidgetMapUpdater.createUpdateInfos(GlobalSearchScope.filesScope(project, listOf(myModelFile, otherModel)), project, IdeaProgress.empty())
        assertEquals(setOf(modelFileName(), "OtherFormModel.ts"), updates.map { it.modelFileName }.toSet())

        val changed = updates.first()
        val document = PsiDocumentManager.getInstance(project).getDocument(changed.modelFunction.containingFile)!!
        WriteCommandAction.runWriteCommandAction(project) {
            document.setText("")
            PsiDocumentManager.getInstance(project).commitDocument(document)
        }
        assertFalse(changed.modelFunction.isValid)

        WidgetMapUpdater.writeUpdates(updates, project, IdeaProgress.empty())
        val marker = WidgetMapUpdater.generatedWidgetMapsMarkerComment("\n")
        val updated = listOf(myModelFile, otherModel).filter { psiManager.findFile(it)!!.text.contains(marker) }.map { it.name }
        assertEquals(listOf(updates.last().modelFileName), updated)
    }
}
