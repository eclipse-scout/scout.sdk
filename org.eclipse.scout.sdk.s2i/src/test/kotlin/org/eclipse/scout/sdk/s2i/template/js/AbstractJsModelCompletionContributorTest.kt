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

import com.intellij.codeInsight.completion.CompletionType
import com.intellij.codeInsight.lookup.LookupElement
import com.intellij.codeInsight.lookup.impl.LookupImpl
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiFile
import com.intellij.testFramework.fixtures.JavaCodeInsightFixtureTestCase
import junit.framework.AssertionFailedError
import org.eclipse.scout.sdk.core.s.model.js.ScoutJsCoreConstants
import org.eclipse.scout.sdk.core.s.model.js.ScoutJsModel
import org.eclipse.scout.sdk.core.s.model.js.objects.IScoutJsObject
import org.eclipse.scout.sdk.core.s.model.js.prop.ScoutJsProperty
import org.eclipse.scout.sdk.core.s.model.js.prop.ScoutJsPropertySubType
import org.eclipse.scout.sdk.core.s.nls.query.TranslationPatterns
import org.eclipse.scout.sdk.core.testing.CoreTestingUtils.removeWhitespaceExceptBetweenWords
import org.eclipse.scout.sdk.core.typescript.TypeScriptTypes
import org.eclipse.scout.sdk.core.typescript.model.api.IES6Class
import org.eclipse.scout.sdk.core.util.Ensure
import org.eclipse.scout.sdk.s2i.model.js.JsModelManager
import org.eclipse.scout.sdk.s2i.template.TemplateHelper
import java.util.stream.Collectors.toSet

abstract class AbstractJsModelCompletionContributorTest : JavaCodeInsightFixtureTestCase() {

    companion object {
        const val NODE_MODULES_DIR = "node_modules"

        const val MODELS_DIR = "src/models"
        const val NAME_COMPLETION_FILE = "$MODELS_DIR/NameCompletion.js"
        const val NAME_COMPLETION_UNKNOWN_OBJECT_FILE = "$MODELS_DIR/NameCompletionUnknownObject.js"
        const val VALUE_COMPLETION_WIDGET_FILE = "$MODELS_DIR/ValueCompletionWidget.js"
        const val VALUE_COMPLETION_OBJECT_TYPE_FILE = "$MODELS_DIR/ValueCompletionObjectType.js"
        const val VALUE_COMPLETION_OBJECT_TYPE_STRING_LITERAL_FILE = "$MODELS_DIR/ValueCompletionObjectTypeStringLiteral.js"
        const val VALUE_COMPLETION_ENUM_FILE = "$MODELS_DIR/ValueCompletionEnum.js"
        const val VALUE_COMPLETION_WIDGET_ARRAY_FILE = "$MODELS_DIR/ValueCompletionWidgetArray.js"

        const val SCOUT_NAMESPACE = "scout"
        const val LAYER_NAMESPACE = "layer"
        const val PROJECT_NAMESPACE = "project"
        const val CONTRIBUTION_NAMESPACE = "contribution"

        const val SCOUT_MODULE_NAME = ScoutJsCoreConstants.SCOUT_JS_CORE_MODULE_NAME
        const val LAYER_MODULE_NAME = "@eclipse-scout/layer"

        const val SCOUT_WITHOUT_CLASS_REFERENCE_DIR = "scout_without_class_reference"

        const val WIDGET_STATE_NAME = "WidgetState"
        const val WIDGET_STATE_A = "A"
        const val WIDGET_STATE_B = "B"
        const val WIDGET_STATE_C = "C"

        const val STRING_FIELD_NAME = "StringField"
        const val FIELD_STYLE_NAME = "FieldStyle"
        const val FIELD_STYLE_CLASSIC = "CLASSIC"
        const val FIELD_STYLE_ALTERNATIVE = "ALTERNATIVE"

        const val STRING_FIELD_EX_NAME = "StringFieldEx"
        const val STRING_FIELD_EX_QUALIFIED_NAME = "$LAYER_NAMESPACE.$STRING_FIELD_EX_NAME"

        const val LABEL_PROPERTY_NAME = "label"
        const val STATE_PROPERTY_NAME = "state"
        const val CHILD_PROPERTY_NAME = "child"
        const val FIELD_STYLE_PROPERTY_NAME = "fieldStyle"
        const val SELECTED_TAB_PROPERTY_NAME = "selectedTab"
        const val FIELDS_PROPERTY_NAME = "fields"
        const val MAX_LENGTH_PROPERTY_NAME = "maxLength"
        const val MIN_LENGTH_PROPERTY_NAME = "minLength"
        const val VISIBLE_PROPERTY_NAME = "visible"
        const val NAME_PROPERTY_NAME = "name"
        const val ONLY_HERE_PROPERTY_NAME = "onlyHere"

        val STRING_FIELD_PROPERTY_NAMES = setOf(
            ScoutJsCoreConstants.PROPERTY_NAME_ID, ScoutJsCoreConstants.PROPERTY_NAME_OBJECT_TYPE, VISIBLE_PROPERTY_NAME, NAME_PROPERTY_NAME, FIELDS_PROPERTY_NAME, CHILD_PROPERTY_NAME,
            STATE_PROPERTY_NAME, LABEL_PROPERTY_NAME, ONLY_HERE_PROPERTY_NAME, MAX_LENGTH_PROPERTY_NAME, FIELD_STYLE_PROPERTY_NAME, SELECTED_TAB_PROPERTY_NAME
        )
    }

    override fun getTestDataPath() = "src/test/resources/template/js"

    override fun setUp() {
        super.setUp()
        myFixture.copyDirectoryToProject("./${getDirectory()}", ".")
        getDependencies().forEach { myFixture.copyDirectoryToProject("./${it.first}", "./$NODE_MODULES_DIR/${it.second}") }
        myFixture.copyDirectoryToProject("./models", "./$MODELS_DIR")
    }

    protected abstract fun getDirectory(): String

    protected open fun getDependencies(): List<Pair<String /* dir name */, String /* module name */>> = listOf()

    protected open fun hasLayerModule() = false

    protected fun scoutJsModel() = JsModelManager.getOrCreateScoutJsModel(myFixture.module) ?: throw Ensure.newFail("ScoutJsModel for module {} not found.", myFixture.module)

    protected fun findScoutObject(scoutJsModel: ScoutJsModel, objectType: String): IScoutJsObject = scoutJsModel
        .findScoutObjects()
        .withObjectType(objectType)
        .withIncludeDependencies(true)
        .first()
        .orElseThrow()

    protected fun IScoutJsObject.property(name: String): ScoutJsProperty = properties()[name] ?: throw AssertionFailedError("Property '$name' not found in '${name()}'.")

    protected fun ScoutJsProperty.possibleValueNames(scoutJsModel: ScoutJsModel): Set<String> = computePossibleValues(scoutJsModel).map { it.name() }.collect(toSet())

    fun testJsModel() {
        val scoutJsModel = scoutJsModel()
        assertEquals(if (hasLayerModule()) 3 else 2, scoutJsModel.findScoutObjects().withIncludeDependencies(true).count())
        assertEquals(2, scoutJsModel.findScoutEnums().withIncludeDependencies(true).count())
        val scoutWidgetClass = scoutJsModel.widgetClass()
        assertNotNull(scoutWidgetClass)

        // Widget class
        val widget = findScoutObject(scoutJsModel, ScoutJsCoreConstants.CLASS_NAME_WIDGET)
        assertEquals(10, widget.properties().size)
        assertEquals(TypeScriptTypes._string, widget.property(ScoutJsCoreConstants.PROPERTY_NAME_ID).type().dataType().orElseThrow().name())
        val objectTypeProperty = widget.property(ScoutJsCoreConstants.PROPERTY_NAME_OBJECT_TYPE)
        assertTrue(objectTypeProperty.type().dataType().isEmpty)
        val visibleProperty = widget.property(VISIBLE_PROPERTY_NAME)
        assertEquals(TypeScriptTypes._boolean, visibleProperty.type().toString())
        assertEquals(TypeScriptTypes._string, widget.property(NAME_PROPERTY_NAME).type().toString())
        val fieldsType = widget.property(FIELDS_PROPERTY_NAME).type()
        assertEquals(ScoutJsCoreConstants.CLASS_NAME_WIDGET + "[]", fieldsType.displayName().orElseThrow())
        assertTrue(fieldsType.isChildModelSupported)
        assertTrue(fieldsType.isArray)
        val childProperty = widget.property(CHILD_PROPERTY_NAME)
        assertSame(scoutWidgetClass, childProperty.type().dataType().orElseThrow())
        val stateType = widget.property(STATE_PROPERTY_NAME).type()
        assertTrue(stateType.isEnumLike)
        assertEquals(WIDGET_STATE_NAME, stateType.toString())
        assertEquals("${TypeScriptTypes._string} (sub-type=${ScoutJsPropertySubType.TEXT_KEY})", widget.property(LABEL_PROPERTY_NAME).type().toString())
        assertEquals(TypeScriptTypes._string, widget.property(SELECTED_TAB_PROPERTY_NAME).type().dataType().orElseThrow().name())
        val onlyHereType = widget.property(ONLY_HERE_PROPERTY_NAME).type()
        assertSame(scoutWidgetClass, onlyHereType.dataType().orElseThrow())
        assertTrue(onlyHereType.isChildModelSupported)

        // Widget is recognized as Widget
        assertTrue(widget.declaringClass().isInstanceOf(scoutWidgetClass))
        assertTrue(scoutWidgetClass.isInstanceOf(widget.declaringClass()))
        assertSame(scoutWidgetClass, widget.declaringClass())

        // WidgetState enum
        val widgetStateEnum = stateType.scoutJsEnums().findFirst().orElseThrow()
        assertEquals(WIDGET_STATE_NAME, widgetStateEnum.name())
        assertEquals("${ScoutJsCoreConstants.CLASS_NAME_WIDGET}.$WIDGET_STATE_NAME", widgetStateEnum.referenceName())
        assertEquals(widget.declaringClass(), widgetStateEnum.topLevelReference())
        assertEquals(setOf(WIDGET_STATE_A, WIDGET_STATE_B, WIDGET_STATE_C), widgetStateEnum.constants().toSet())

        // StringField class
        val stringField = findScoutObject(scoutJsModel, STRING_FIELD_NAME)
        assertEquals(TypeScriptTypes._number, stringField.property(MAX_LENGTH_PROPERTY_NAME).type().toString()) // data type of a variable reference
        val fieldStyleType = stringField.property(FIELD_STYLE_PROPERTY_NAME).type()
        assertTrue(fieldStyleType.isEnumLike)
        assertEquals(FIELD_STYLE_NAME, fieldStyleType.toString())
        assertTrue(stringField.declaringClass().isInstanceOf(scoutWidgetClass))
        assertEquals(STRING_FIELD_PROPERTY_NAMES, stringField.findProperties().withSupers(true).stream().map { it.name() }.collect(toSet()))

        // possible values
        assertEquals(setOfNotNull(ScoutJsCoreConstants.CLASS_NAME_WIDGET, STRING_FIELD_NAME, if (hasLayerModule()) STRING_FIELD_EX_QUALIFIED_NAME else null), childProperty.possibleValueNames(scoutJsModel))
        assertEquals(setOf(true.toString(), false.toString()), visibleProperty.possibleValueNames(scoutJsModel))
        assertEquals(emptySet<String>(), objectTypeProperty.possibleValueNames(scoutJsModel))

        // StringField.FieldStyle enum
        val fieldStyleEnum = fieldStyleType.scoutJsEnums().findFirst().orElseThrow()
        assertEquals(FIELD_STYLE_NAME, fieldStyleEnum.name())
        assertEquals("$STRING_FIELD_NAME.$FIELD_STYLE_NAME", fieldStyleEnum.referenceName())
        assertEquals(stringField.declaringClass(), fieldStyleEnum.topLevelReference())
        assertEquals(setOf(FIELD_STYLE_CLASSIC, FIELD_STYLE_ALTERNATIVE), fieldStyleEnum.constants().toSet())
    }

    fun testNameCompletionWidget() {
        val widgetClass = scoutJsModel().widgetClass()
        val selectedElement = doCompleteAssertContent(NAME_COMPLETION_FILE, CHILD_PROPERTY_NAME, *getNameCompletionWidgetExpectedFileContents())
        val dataType = selectedProperty(selectedElement).type().dataType().orElseThrow() as IES6Class
        assertTrue(dataType.isInstanceOf(widgetClass))
    }

    protected open fun getNameCompletionWidgetExpectedFileContents() =
        arrayOf(", $CHILD_PROPERTY_NAME: { ${ScoutJsCoreConstants.PROPERTY_NAME_ID}: '${JsModelCompletionHelper.ID_DEFAULT_TEXT}', ${ScoutJsCoreConstants.PROPERTY_NAME_OBJECT_TYPE}:}")

    fun testNameCompletionWidgetArray() {
        val selectedElement = doCompleteAssertContent(NAME_COMPLETION_FILE, FIELDS_PROPERTY_NAME, *getNameCompletionWidgetArrayExpectedFileContents())
        val type = selectedProperty(selectedElement).type()
        assertEquals("${ScoutJsCoreConstants.CLASS_NAME_WIDGET}[]", type.dataType().orElseThrow().name())
        assertTrue(type.isArray)
    }

    protected open fun getNameCompletionWidgetArrayExpectedFileContents() =
        arrayOf(", $FIELDS_PROPERTY_NAME: [{ ${ScoutJsCoreConstants.PROPERTY_NAME_ID}: '${JsModelCompletionHelper.ID_DEFAULT_TEXT}', ${ScoutJsCoreConstants.PROPERTY_NAME_OBJECT_TYPE}:}]")

    fun testNameCompletionAdditionalWidgetInExistingArray_StringField() {
        doCompleteAssertContent(VALUE_COMPLETION_WIDGET_ARRAY_FILE, STRING_FIELD_NAME, *getNameCompletionAdditionalWidgetInExistingArrayExpectedFileContents_StringField())
    }

    protected fun getImportFileContent(importName: String?, importModule: String?): String? {
        importName ?: return null
        importModule ?: return null
        return "import {$importName} from '$importModule';"
    }

    protected open fun getNameCompletionAdditionalWidgetInExistingArrayExpectedFileContents(objectType: String, importName: String? = null, importModule: String? = null) =
        arrayOf(
            "$FIELDS_PROPERTY_NAME: [{${ScoutJsCoreConstants.PROPERTY_NAME_ID}: 'FirstInnerField',${ScoutJsCoreConstants.PROPERTY_NAME_OBJECT_TYPE}:'${ScoutJsCoreConstants.CLASS_NAME_WIDGET}'}," + // the existing widget in the array
                    "{${ScoutJsCoreConstants.PROPERTY_NAME_ID}: '${JsModelCompletionHelper.ID_DEFAULT_TEXT}',${ScoutJsCoreConstants.PROPERTY_NAME_OBJECT_TYPE}:$objectType}]",  // the inserted widget at the end of the array
            getImportFileContent(importName, importModule)
        )

    protected open fun getNameCompletionAdditionalWidgetInExistingArrayExpectedFileContents_StringField() =
        getNameCompletionAdditionalWidgetInExistingArrayExpectedFileContents(STRING_FIELD_NAME, STRING_FIELD_NAME, SCOUT_MODULE_NAME)

    fun testNameCompletionNumeric() {
        val selectedElement = doCompleteAssertContent(NAME_COMPLETION_FILE, MAX_LENGTH_PROPERTY_NAME, ", $MAX_LENGTH_PROPERTY_NAME: ")
        assertEquals(TypeScriptTypes._number, selectedProperty(selectedElement).type().dataType().orElseThrow().name())
    }

    fun testNameCompletionTextKey() {
        val expectedFileContent = ", $LABEL_PROPERTY_NAME: '${TranslationPatterns.JsModelTextKeyPattern.MODEL_TEXT_KEY_PREFIX}${TranslationPatterns.JsModelTextKeyPattern.MODEL_TEXT_KEY_SUFFIX}'"
        val selectedElement = doCompleteAssertContent(NAME_COMPLETION_FILE, LABEL_PROPERTY_NAME, expectedFileContent)
        val type = selectedProperty(selectedElement).type()
        assertEquals(TypeScriptTypes._string, type.dataType().orElseThrow().name())
        assertEquals(ScoutJsPropertySubType.TEXT_KEY, type.subType())
    }

    fun testNameCompletionUnknownObject() {
        myFixture.configureByFile(NAME_COMPLETION_UNKNOWN_OBJECT_FILE)

        // on an empty object (no objectType) no completion should be done by Scout.
        // it must not be a Scout object! Ensure there are several options (defaults from IDE).
        assertTrue(computeLookupElements().size > 2)
    }

    fun testValueCompletionWidget() {
        doCompleteAssertContent(VALUE_COMPLETION_WIDGET_FILE, STRING_FIELD_NAME, *getValueCompletionWidgetExpectedFileContents())
    }

    protected open fun getValueCompletionWidgetExpectedFileContents() =
        arrayOf(
            "$ONLY_HERE_PROPERTY_NAME: { ${ScoutJsCoreConstants.PROPERTY_NAME_ID}: '${JsModelCompletionHelper.ID_DEFAULT_TEXT}', ${ScoutJsCoreConstants.PROPERTY_NAME_OBJECT_TYPE}: $STRING_FIELD_NAME }",
            getImportFileContent(STRING_FIELD_NAME, SCOUT_MODULE_NAME)
        )

    fun testValueCompletionObjectType_Widget() {
        doCompleteAssertContent(VALUE_COMPLETION_OBJECT_TYPE_FILE, ScoutJsCoreConstants.CLASS_NAME_WIDGET, *getValueCompletionObjectTypeExpectedFileContents_Widget())
    }

    protected open fun getValueCompletionObjectTypeExpectedFileContents(objectType: String, importName: String? = null, importModule: String? = null) =
        arrayOf("${ScoutJsCoreConstants.PROPERTY_NAME_OBJECT_TYPE}: $objectType ", getImportFileContent(importName, importModule))

    protected open fun getValueCompletionObjectTypeExpectedFileContents_Widget() =
        getValueCompletionObjectTypeExpectedFileContents(ScoutJsCoreConstants.CLASS_NAME_WIDGET, ScoutJsCoreConstants.CLASS_NAME_WIDGET, SCOUT_MODULE_NAME)

    fun testValueCompletionObjectTypeStringLiteral_Widget() {
        doCompleteAssertContent(VALUE_COMPLETION_OBJECT_TYPE_STRING_LITERAL_FILE, ScoutJsCoreConstants.CLASS_NAME_WIDGET, getValueCompletionObjectTypeStringLiteralExpectedFileContent(ScoutJsCoreConstants.CLASS_NAME_WIDGET))
    }

    protected fun getValueCompletionObjectTypeStringLiteralExpectedFileContent(objectType: String) = "${ScoutJsCoreConstants.PROPERTY_NAME_OBJECT_TYPE}: '$objectType' "

    fun testValueCompletionEnum() {
        doCompleteAssertContent(VALUE_COMPLETION_ENUM_FILE, WIDGET_STATE_B, *getValueCompletionEnumExpectedFileContents())
    }

    protected open fun getValueCompletionEnumExpectedFileContents() =
        arrayOf("$STATE_PROPERTY_NAME: ${ScoutJsCoreConstants.CLASS_NAME_WIDGET}.$WIDGET_STATE_NAME.$WIDGET_STATE_B ", getImportFileContent(ScoutJsCoreConstants.CLASS_NAME_WIDGET, SCOUT_MODULE_NAME))

    private fun selectedProperty(selectedElement: JsModelCompletionHelper.ScoutJsModelLookupElement?) =
        (selectedElement as? JsModelCompletionHelper.JsNameLookupElement)?.scoutJsProperty ?: throw AssertionFailedError("No property selected: $selectedElement")

    protected fun doCompleteAssertContent(filePath: String, finishLookupName: String, vararg expectedFileContent: String?): JsModelCompletionHelper.ScoutJsModelLookupElement? {
        val (file, modelElement) = doCompletion(filePath, finishLookupName)
        PsiDocumentManager.getInstance(file.project).commitAllDocuments()
        val fileContent = file.text
        val cleanFunc = { it: String -> removeWhitespaceExceptBetweenWords(it).replace('\"', '\'') }
        val fileContentClean = cleanFunc(fileContent)
        expectedFileContent
            .filterNotNull()
            .forEach {
                assertTrue("expected '$it' not found in:\n$fileContent", fileContentClean.contains(cleanFunc(it)))
            }
        return modelElement
    }

    private fun doCompletion(filePath: String, finishLookupName: String): Pair<PsiFile, JsModelCompletionHelper.ScoutJsModelLookupElement?> {
        val psiFile = myFixture.configureByFile(filePath)
        val lookupElements = computeLookupElements()
        val lookupElementToSelect = lookupElements
            .filter { it.getUserData(TemplateHelper.SCOUT_LOOKUP_ELEMENT_MARKER) ?: false }
            .firstOrNull { it.allLookupStrings.contains(finishLookupName) }
            ?: throw AssertionFailedError("No LookupElement with name '$finishLookupName' found in completion list. Available names: " + lookupElements.map { it.lookupString })
        val modelElement = lookupElementToSelect.getUserData(JsModelCompletionHelper.SELECTED_ELEMENT)
        val lookup = myFixture.lookup as LookupImpl
        lookup.finishLookup('\t', lookupElementToSelect)
        return psiFile to modelElement
    }

    private fun computeLookupElements(): List<LookupElement> {
        myFixture.complete(CompletionType.BASIC, 1)
        return myFixture.lookupElements?.asList() ?: emptyList()
    }
}
