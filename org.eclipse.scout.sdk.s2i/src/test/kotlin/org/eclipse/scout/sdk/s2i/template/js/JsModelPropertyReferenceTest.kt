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

import com.intellij.codeInsight.TargetElementUtil
import com.intellij.codeInsight.navigation.actions.GotoDeclarationAction
import com.intellij.lang.javascript.psi.JSProperty
import com.intellij.lang.javascript.psi.JSPsiNamedElementBase
import com.intellij.lang.javascript.psi.ecmal4.JSClass
import com.intellij.lang.javascript.search.JSDefinitionsSearchExecutor
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiNamedElement
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.search.searches.ReferencesSearch
import com.intellij.psi.util.PsiTreeUtil

class JsModelPropertyReferenceTest : AbstractJsModelPropertyTest() {

    fun testClassReference() {
        val model = addModel("fields: [{objectType: StringField, maxLength: 10, label: 'a', visible: false}]")
        assertEquals("GroupBoxModel.fields", declarationOf("fields", model))
        assertEquals("StringFieldModel.maxLength", declarationOf("maxLength", model))
        assertEquals("FormFieldModel.label", declarationOf("label", model))
        assertEquals("WidgetModel.visible", declarationOf("visible", model))
    }

    fun testClassReferenceWithTypeArguments() =
        assertEquals("SmartFieldModel.lookupCall", declarationOf("lookupCall", addModel("fields: [{objectType: SmartField<string>, lookupCall: 'a'}]")))

    fun testClassWithoutOwnModel() =
        assertEquals("StringFieldModel.maxLength", declarationOf("maxLength", addModel("fields: [{objectType: PasswordField, maxLength: 10}]")))

    fun testObjectTypeAsString() {
        val model = addModel("fields: [{objectType: 'StringField', maxLength: 10}, {objectType: 'project.ProjectField', projectProperty: 'a'}]")
        assertEquals("StringFieldModel.maxLength", declarationOf("maxLength", model))
        assertEquals("ProjectFieldModel.projectProperty", declarationOf("projectProperty", model))
    }

    fun testObjectTypeAsStringInJavaScript() {
        val model = myFixture.addFileToProject("src/SomeModel.js", "export default () => ({objectType: 'GroupBox', fields: [{objectType: 'StringField', maxLength: 10}]});")
        assertEquals("GroupBoxModel.fields", declarationOf("fields", model))
        assertEquals("StringFieldModel.maxLength", declarationOf("maxLength", model))
    }

    fun testWithoutObjectType() {
        val model = addModel("fields: [{objectType: StringField, gridDataHints: {weightX: 1}}]")
        assertEquals("GridDataModel.weightX", declarationOf("weightX", model))
    }

    fun testJavaScriptClass() {
        val model = myFixture.addFileToProject("src/SomeModel.js", "import {JsField} from './JsField';\nexport default () => ({objectType: JsField, jsProperty: 10, maxLength: 20});")
        assertEquals("this.jsProperty", resolve("jsProperty", model)?.text)
        assertEquals("StringFieldModel.maxLength", declarationOf("maxLength", model))
        assertUsages(resolve("jsProperty", model)!!, model, "10")
    }

    fun testPropertyOnlyDeclaredInWidget() {
        val model = addModel("fields: [{objectType: StringField, widgetProperty: 'a', widgetAccessor: 'a', widgetFunction: () => 1, StaticProperty: 1}]")
        assertEquals("StringField.widgetProperty", declarationOf("widgetProperty", model))
        assertEquals("StringField.widgetAccessor", declarationOf("widgetAccessor", model))
        assertNull(resolve("widgetFunction", model))
        assertNull(resolve("StaticProperty", model))
    }

    fun testUnknownPropertyOrObjectType() {
        val model = addModel("fields: [{objectType: StringField, maxLenght: 10}, {objectType: 'Unknown', maxLength: 10}]")
        assertNull(resolve("maxLenght", model))
        assertNull(resolve("maxLength", model))
    }

    fun testFindUsages() {
        val model = addModel("fields: [{objectType: StringField, maxLength: 10}, {objectType: 'StringField', maxLength: 20}, {objectType: SmartField, maxLength: 30}]")
        assertUsages(resolve("maxLength", model)!!, model, "10", "20")
    }

    fun testTargetAtCaret() {
        val model = addModel("fields: [{objectType: StringField, maxLength: 10}]")
        myFixture.openFileInEditor(model.virtualFile)
        val declaration = resolve("maxLength", model)
        val start = model.text.indexOf("maxLength")
        listOf(start, start + 3, start + "maxLength".length).forEach {
            myFixture.editor.caretModel.moveToOffset(it)
            assertSame(declaration, TargetElementUtil.findTargetElement(myFixture.editor, TargetElementUtil.getInstance().allAccepted))
            assertSameElements(GotoDeclarationAction.findAllTargetElements(project, myFixture.editor, it).asList(), declaration)
        }
    }

    fun testModelsAreNoImplementations() {
        val model = addModel("fields: [{objectType: StringField, maxLength: 10}]")
        val implementations = JSDefinitionsSearchExecutor.query(resolve("maxLength", model)!!, JSPsiNamedElementBase::class.java).findAll()
        assertEmpty(implementations.filter { it.containingFile == model })
    }

    fun testRename() {
        val model = addModel("fields: [{objectType: StringField, maxLength: 10}, {objectType: 'StringField', maxLength: 20}, {objectType: SmartField, maxLength: 30}]")
        val declaration = resolve("maxLength", model)!!
        myFixture.renameElement(declaration, "maxChars")
        assertTrue(model.text, model.text.contains("{objectType: StringField, maxChars: 10}, {objectType: 'StringField', maxChars: 20}, {objectType: SmartField, maxLength: 30}"))
        assertEquals("maxChars?: number", declaration.text)
    }

    fun testRenameInClassImplementingItsModel() {
        val widget = myFixture.addFileToProject(
            "src/OtherField.ts", """
            import {FormField, FormFieldModel} from '@eclipse-scout/core';
            export interface OtherFieldModel extends FormFieldModel {
              size?: number;
            }
            export class OtherField extends FormField implements OtherFieldModel {
              declare model: OtherFieldModel;
              size: number;
              constructor() {
                super();
                this.size = 1;
              }
            }
            """.trimIndent()
        )
        val model = myFixture.addFileToProject("src/OtherModel.ts", "import {OtherField} from './OtherField';\nexport default () => ({objectType: OtherField, size: 10});")
        myFixture.renameElement(resolve("size", model)!!, "length")
        assertTrue(model.text, model.text.contains("length: 10"))
        assertTrue(widget.text, widget.text.contains("length?: number;"))
        assertTrue(widget.text, widget.text.contains("length: number;"))
        assertTrue(widget.text, widget.text.contains("this.length = 1;"))
    }

    /**
     * Asserts that the declaration is used by exactly the properties having the given values.
     */
    private fun assertUsages(declaration: PsiElement, model: PsiFile, vararg values: String) {
        val usages = ReferencesSearch.search(declaration, GlobalSearchScope.projectScope(project)).findAll()
            .map { it.element }
            .filter { it.containingFile == model }
            .map { (it as JSProperty).value?.text }
        assertSameElements(usages, *values)
    }

    /**
     * @return The declaration the property is resolved to in the form 'ModelName.propertyName' or `null` if there is no such declaration.
     */
    private fun declarationOf(propertyName: String, model: PsiFile): String? {
        val declaration = resolve(propertyName, model) as? PsiNamedElement ?: return null
        return "${PsiTreeUtil.getContextOfType(declaration, JSClass::class.java)?.name}.${declaration.name}"
    }

    private fun resolve(propertyName: String, model: PsiFile): PsiElement? = PsiTreeUtil.findChildrenOfType(model, JSProperty::class.java)
        .first { it.name == propertyName }
        .let { JsModelPropertyReference.of(it.nameIdentifier!!)!!.resolve() }
}
