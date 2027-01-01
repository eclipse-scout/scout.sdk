/*
 * Copyright (c) 2010, 2027 BSI Business Systems Integration AG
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

import com.intellij.psi.PsiFile

class JsModelPropertyLineMarkerProviderTest : AbstractJsModelPropertyTest() {

    fun testWidgetProperty() =
        assertTargets(
            addModel("id: 'a', fields: [\n{objectType: StringField,\nmaxLength: 10,\nlabel: 'a',\nwidgetProperty: 'a',\nwidgetFunction: () => 1,\nStaticProperty: 1}]"),
            "'maxLength' of StringField",
            "'widgetProperty' of StringField"
        ) // label is not declared in the widget, functions and static members are no properties

    fun testWithoutObjectType() =
        assertTargets(addModel("fields: [\n{objectType: StringField,\ngridDataHints: {\nweightX: 1,\ncustom: 1}}]"), "'weightX' of GridData")

    fun testJavaScriptWidget() =
        assertTargets(
            myFixture.addFileToProject("src/OtherModel.ts", "import {JsField} from './JsField';\nexport default () => ({\nobjectType: JsField,\njsProperty: 10,\nmaxLength: 20});"),
            "'jsProperty' of JsField", "'maxLength' of StringField"
        )

    private fun assertTargets(model: PsiFile, vararg expected: String) {
        myFixture.openFileInEditor(model.virtualFile)
        val tooltips = myFixture.findAllGutters().mapNotNull { it.tooltipText }.filter { it.contains("Go to property") }
        assertEquals(tooltips.toString(), expected.size, tooltips.size)
        expected.forEach { text -> assertTrue(tooltips.toString(), tooltips.any { it.contains(text) }) }
    }
}
