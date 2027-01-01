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

import com.intellij.codeInsight.completion.CompletionType
import com.intellij.codeInsight.lookup.impl.LookupImpl
import com.intellij.codeInsight.template.impl.TemplateManagerImpl

/**
 * Completion of properties whose data type is a union of different kinds of values.
 */
class JsModelUnionCompletionTest : AbstractJsModelPropertyTest() {

    override fun setUp() {
        super.setUp()
        myFixture.addFileToProject(
            "src/Node.ts", """
            import {FormField, ObjectOrChildModel, Widget, WidgetModel} from '@eclipse-scout/core';
            export interface NodeModel extends WidgetModel {
              info?: boolean | ObjectOrChildModel<FormField>;
              stateOrField?: 'auto' | 'manual' | ObjectOrChildModel<FormField>;
              mode?: boolean | 'auto' | 'manual';
            }
            export class Node extends Widget {
              declare model: NodeModel;
            }
            """.trimIndent()
        )
        TemplateManagerImpl.setTemplateTesting(testRootDisposable)
    }

    fun testNameOfBooleanOrChildModel() = assertCompletion("inf<caret>", "info", "info: false")

    fun testNameOfEnumOrChildModel() = assertCompletion("stateOr<caret>", "stateOrField", "stateOrField:")

    fun testNameOfBooleanOrEnum() = assertCompletion("mod<caret>", "mode", "mode:")

    fun testBooleanValueOfChildModelProperty() = assertCompletion("info: <caret>", "true", "info: true")

    fun testEnumValueOfChildModelProperty() = assertCompletion("stateOrField: <caret>", "manual", "stateOrField: 'manual'")

    fun testEnumValueOfBooleanProperty() = assertCompletion("mode: <caret>", "manual", "mode: 'manual'")

    fun testObjectValueOfBooleanProperty() = assertCompletion("info: <caret>", "StringField", "info: {id: 'MyId', objectType: StringField}")

    fun testObjectValueOfEnumProperty() = assertCompletion("stateOrField: <caret>", "StringField", "stateOrField: {id: 'MyId', objectType: StringField}")

    private fun assertCompletion(source: String, selectedName: String, expected: String) {
        val file = myFixture.addFileToProject("src/NodeTestModel.ts", "import {Node} from './Node';\nexport default () => ({objectType: Node, ${source.replace("<caret>", "")}});")
        myFixture.openFileInEditor(file.virtualFile)
        myFixture.editor.caretModel.moveToOffset(file.text.indexOf("objectType: Node, ") + "objectType: Node, ".length + source.indexOf("<caret>"))
        myFixture.complete(CompletionType.BASIC, 1)
        if ("$selectedName:" !in myFixture.editor.document.text) { // a single matching name is inserted directly
            val elements = myFixture.lookupElements.orEmpty()
            val selected = elements.firstOrNull { it.getUserData(JsModelCompletionHelper.SELECTED_ELEMENT) != null && selectedName in it.allLookupStrings }
            assertNotNull("'$selectedName' not found in ${elements.map { it.lookupString }}", selected)
            (myFixture.lookup as LookupImpl).finishLookup('\t', selected)
        }
        val actual = myFixture.editor.document.text.substringAfter("objectType: Node, ").substringBeforeLast("})")
        assertEquals(clean(expected), clean(actual))
    }

    private fun clean(source: String) = source.replace(Regex("\\s+"), "").replace('"', '\'').removeSuffix(",")
}
