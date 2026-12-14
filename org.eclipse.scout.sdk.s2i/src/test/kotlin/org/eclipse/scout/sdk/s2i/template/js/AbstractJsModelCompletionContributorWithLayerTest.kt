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

import org.eclipse.scout.sdk.core.typescript.TypeScriptTypes
import java.util.stream.Collectors.toSet

/**
 * Tests for a module that has access to the layer module containing the StringFieldEx class.
 */
abstract class AbstractJsModelCompletionContributorWithLayerTest : AbstractJsModelCompletionContributorTest() {

    override fun hasLayerModule() = true

    fun testJsModelStringFieldEx() {
        val scoutJsModel = scoutJsModel()
        val stringFieldEx = findScoutObject(scoutJsModel, STRING_FIELD_EX_QUALIFIED_NAME)
        assertEquals(TypeScriptTypes._number, stringFieldEx.property(MIN_LENGTH_PROPERTY_NAME).type().dataType().orElseThrow().name()) // data type of a variable reference
        assertTrue(stringFieldEx.declaringClass().isInstanceOf(scoutJsModel.widgetClass()))
        assertEquals(STRING_FIELD_PROPERTY_NAMES + MIN_LENGTH_PROPERTY_NAME, stringFieldEx.findProperties().withSupers(true).stream().map { it.name() }.collect(toSet()))
    }

    fun testNameCompletionAdditionalWidgetInExistingArray_StringFieldEx() {
        doCompleteAssertContent(VALUE_COMPLETION_WIDGET_ARRAY_FILE, STRING_FIELD_EX_NAME, *getNameCompletionAdditionalWidgetInExistingArrayExpectedFileContents_StringFieldEx())
    }

    protected open fun getNameCompletionAdditionalWidgetInExistingArrayExpectedFileContents_StringFieldEx() =
        getNameCompletionAdditionalWidgetInExistingArrayExpectedFileContents(STRING_FIELD_EX_NAME, STRING_FIELD_EX_NAME, LAYER_MODULE_NAME)

    fun testValueCompletionObjectType_StringFieldEx() {
        doCompleteAssertContent(VALUE_COMPLETION_OBJECT_TYPE_FILE, STRING_FIELD_EX_NAME, *getValueCompletionObjectTypeExpectedFileContents_StringFieldEx())
    }

    protected open fun getValueCompletionObjectTypeExpectedFileContents_StringFieldEx() =
        getValueCompletionObjectTypeExpectedFileContents(STRING_FIELD_EX_QUALIFIED_NAME, STRING_FIELD_EX_NAME, LAYER_MODULE_NAME)

    fun testValueCompletionObjectTypeStringLiteral_StringFieldEx() {
        doCompleteAssertContent(VALUE_COMPLETION_OBJECT_TYPE_STRING_LITERAL_FILE, STRING_FIELD_EX_NAME, getValueCompletionObjectTypeStringLiteralExpectedFileContent(STRING_FIELD_EX_QUALIFIED_NAME))
    }

    fun testValueCompletionObjectTypeStringLiteral_StringFieldExQualifiedName() {
        doCompleteAssertContent(VALUE_COMPLETION_OBJECT_TYPE_STRING_LITERAL_FILE, STRING_FIELD_EX_QUALIFIED_NAME, getValueCompletionObjectTypeStringLiteralExpectedFileContent(STRING_FIELD_EX_QUALIFIED_NAME))
    }
}
