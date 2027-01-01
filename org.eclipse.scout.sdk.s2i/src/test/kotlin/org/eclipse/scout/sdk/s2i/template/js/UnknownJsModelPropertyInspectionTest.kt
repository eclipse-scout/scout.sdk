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

import com.intellij.codeInspection.ex.InspectionProfileImpl
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.psi.PsiFile

class UnknownJsModelPropertyInspectionTest : AbstractJsModelPropertyTest() {

    private val m_inspection = UnknownJsModelPropertyInspection()

    override fun setUp() {
        super.setUp()
        myFixture.enableInspections(m_inspection)
    }

    fun testUnknownPropertiesAreReported() =
        assertReported(addModel("labell: 'a', fields: [{objectType: SmartField<string>, lookupCal: 'a'}, {objectType: 'StringField', maxLenght: 10}]"), "labell", "lookupCal", "maxLenght")

    fun testDeclaredPropertiesAreNotReported() =
        assertReported(addModel("id: 'a', fields: [{objectType: PasswordField, maxLength: 10, visible: true, widgetProperty: 'a', widgetAccessor: 'a', modelFunction: () => 'a'}]"))

    fun testMethodsAndStaticMembersOfWidgetAreReported() =
        assertReported(addModel("fields: [{objectType: PasswordField, widgetFunction: () => 1, constructor: 1, StaticProperty: 1}]"), "widgetFunction", "constructor", "StaticProperty")

    fun testModelExtendingClass() {
        myFixture.addFileToProject(
            "src/OtherField.ts", """
            import {FormField, FormFieldModel} from '@eclipse-scout/core';
            export class Base {
              static BaseStatic = 1;
              baseProperty: string;
              baseFunction() {
              }
            }
            export interface OtherFieldModel extends FormFieldModel, Base {
              otherFunction?(): string;
            }
            export class OtherField extends FormField {
              declare model: OtherFieldModel;
            }
            """.trimIndent()
        )
        val model = "import {OtherField} from './OtherField';\nexport default () => ({objectType: OtherField, baseProperty: 'a', otherFunction: () => 'a', baseFunction: () => 1, BaseStatic: 1});"
        assertReported(myFixture.addFileToProject("src/OtherModel.ts", model), "baseFunction", "BaseStatic")
    }

    fun testObjectsWithoutTypeScriptClassAreNotReported() {
        assertReported(addModel("fields: [{objectType: 'Unknown', custom: 1}, {objectType: StringField, gridDataHints: {custom: 1}}]"))
        assertReported(myFixture.addFileToProject("src/OtherModel.js", "import {JsField} from './JsField';\nexport default () => ({objectType: JsField, custom: 1});"))
    }

    fun testTypeScriptClassExtendingJavaScriptClass() {
        myFixture.addFileToProject(
            "src/OtherField.ts", """
            import {StringFieldModel} from '@eclipse-scout/core';
            import {JsField} from './JsField';
            export interface OtherFieldModel extends StringFieldModel {
              otherProperty?: string;
            }
            export class OtherField extends JsField {
              declare model: OtherFieldModel;
            }
            """.trimIndent()
        )
        val model = "import {OtherField} from './OtherField';\nexport default () => ({objectType: OtherField, otherProperty: 'a', jsProperty: 1, maxLength: 1, widgetProperty: 'a', custom: 1});"
        assertReported(myFixture.addFileToProject("src/OtherModel.ts", model), "custom")
    }

    fun testClassWithUnknownSuperClassIsNotReported() {
        myFixture.addFileToProject(
            "src/OtherField.ts", """
            import {Missing, MissingModel} from 'missing';
            export interface OtherFieldModel extends MissingModel {
            }
            export class OtherField extends Missing {
              declare model: OtherFieldModel;
            }
            """.trimIndent()
        )
        assertReported(myFixture.addFileToProject("src/OtherModel.ts", "import {OtherField} from './OtherField';\nexport default () => ({objectType: OtherField, custom: 1});"))
    }

    fun testIgnoreProperty() {
        val model = addModel("fields: [{objectType: StringField, custom: 1, other: 2}]")
        assertReported(model, "custom", "other")
        myFixture.editor.caretModel.moveToOffset(model.text.indexOf("custom"))
        InspectionProfileImpl.INIT_INSPECTIONS = true // otherwise the inspection cannot be changed in tests
        try {
            myFixture.launchAction(myFixture.findSingleIntention("Ignore property 'custom'"))
        } finally {
            InspectionProfileImpl.INIT_INSPECTIONS = false
        }
        assertReported(model, "other")
    }

    private fun assertReported(model: PsiFile, vararg propertyNames: String) {
        myFixture.openFileInEditor(model.virtualFile)
        val reported = myFixture.doHighlighting(HighlightSeverity.WARNING).filter { it.description?.contains("is not declared in") == true }.map { it.text }
        assertSameElements(reported, *propertyNames)
    }
}
