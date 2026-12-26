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

import org.eclipse.scout.sdk.core.s.model.js.ScoutJsCoreConstants

class ScoutJsModelCompletionContributorTest : AbstractJsModelCompletionContributorTest() {

    override fun getDirectory(): String = SCOUT_NAMESPACE

    override fun getNameCompletionAdditionalWidgetInExistingArrayExpectedFileContents_StringField() = getNameCompletionAdditionalWidgetInExistingArrayExpectedFileContents(STRING_FIELD_NAME, STRING_FIELD_NAME, "../index")

    override fun getValueCompletionWidgetExpectedFileContents() =
        arrayOf(
            "$ONLY_HERE_PROPERTY_NAME: { ${ScoutJsCoreConstants.PROPERTY_NAME_ID}: '${JsModelCompletionHelper.ID_DEFAULT_TEXT}', ${ScoutJsCoreConstants.PROPERTY_NAME_OBJECT_TYPE}: $STRING_FIELD_NAME }",
            getImportFileContent(STRING_FIELD_NAME, "../index")
        )

    override fun getValueCompletionObjectTypeExpectedFileContents_Widget() = getValueCompletionObjectTypeExpectedFileContents(ScoutJsCoreConstants.CLASS_NAME_WIDGET, ScoutJsCoreConstants.CLASS_NAME_WIDGET, "../index")

    override fun getValueCompletionEnumExpectedFileContents() =
        arrayOf("$STATE_PROPERTY_NAME: ${ScoutJsCoreConstants.CLASS_NAME_WIDGET}.$WIDGET_STATE_NAME.$WIDGET_STATE_B ", getImportFileContent(ScoutJsCoreConstants.CLASS_NAME_WIDGET, "../index"))

    fun testPropertyDocumentation() {
        val src = "import {StringField} from '../index';\nexport default () => ({objectType: StringField, visible: true, label: StringField.name});\n"
        myFixture.openFileInEditor(myFixture.addFileToProject("$MODELS_DIR/Documentation.js", src).virtualFile)

        fun documentationElementAt(text: String): String? {
            val offset = src.lastIndexOf(text)
            return JsModelPropertyDocumentationProvider().getCustomDocumentationElement(myFixture.editor, myFixture.file, myFixture.file.findElementAt(offset), offset)?.text
        }

        assertEquals("this.label", documentationElementAt("label:"))
        assertEquals("this.visible", documentationElementAt("true"))
        assertNull(documentationElementAt("StringField.name"))
        assertNull(documentationElementAt("StringField,"))
    }
}
