/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.template.java

import com.intellij.codeInsight.completion.CompletionType
import com.intellij.codeInsight.lookup.impl.LookupImpl
import junit.framework.AssertionFailedError
import org.eclipse.scout.sdk.core.java.JavaTypes
import org.eclipse.scout.sdk.core.java.ecj.JavaEnvironmentWithEcjBuilder
import org.eclipse.scout.sdk.core.java.testing.SdkJavaAssertions
import org.eclipse.scout.sdk.core.s.classid.ClassIds
import org.eclipse.scout.sdk.s2i.AbstractTestCaseWithRunningClasspathModule
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.eclipse.scout.sdk.s2i.template.TemplateHelper

class TemplateTest : AbstractTestCaseWithRunningClasspathModule() {

    private var m_oldAutoCreateClassId: Boolean = false

    override fun getTestDataPath() = "src/test/resources/template/java"

    override fun setUp() {
        super.setUp()
        m_oldAutoCreateClassId = ClassIds.isAutomaticallyCreateClassIdAnnotation()
        ClassIds.setAutomaticallyCreateClassIdAnnotation(true)
    }

    override fun tearDown() {
        try {
            ClassIds.setAutomaticallyCreateClassIdAnnotation(m_oldAutoCreateClassId)
        } finally {
            super.tearDown()
        }
    }

    fun testCompletionStringField() = assertCompletion("TestForm", "StringField")

    fun testCompletionBigDecimalField() = assertCompletion("TestForm", "BigDecimalField")

    fun testCompletionBooleanField() = assertCompletion("TestForm", "BooleanField")

    fun testCompletionButton() = assertCompletion("TestForm", "Button")

    fun testCompletionCalendarField() = assertCompletion("TestForm", "CalendarField")

    fun testCompletionDateField() = assertCompletion("TestForm", "DateField")

    fun testCompletionFileChooserField() = assertCompletion("TestForm", "FileChooserField")

    fun testCompletionGroupBox() = assertCompletion("TestForm", "GroupBox")

    fun testCompletionHtmlField() = assertCompletion("TestForm", "HtmlField")

    fun testCompletionLabelField() = assertCompletion("TestForm", "LabelField")

    fun testCompletionListBox() = assertCompletion("TestForm", "ListBox")

    fun testCompletionProposalField() = assertCompletion("TestForm", "ProposalField")

    fun testCompletionSmartField() = assertCompletion("TestForm", "SmartField")

    fun testCompletionLongField() = assertCompletion("TestForm", "LongField")

    fun testCompletionRadioButtonGroup() = assertCompletion("TestForm", "RadioButtonGroup")

    fun testCompletionSequenceBox() = assertCompletion("TestForm", "SequenceBox")

    fun testCompletionTabBox() = assertCompletion("TestForm", "TabBox")

    fun testCompletionTableField() = assertCompletion("TestForm", "TableField")

    fun testCompletionTreeField() = assertCompletion("TestForm", "TreeField")

    fun testCompletionRadioButton() = assertCompletion("TestRadioButtonGroupForm", "RadioButton")

    fun testCompletionImageField() = assertCompletion("TestForm", "ImageField")

    fun testCompletionFileChooserButton() = assertCompletion("TestForm", "FileChooserButton")

    fun testCompletionTagField() = assertCompletion("TestForm", "TagField")

    fun testCompletionModeSelectorField() = assertCompletion("TestForm", "ModeSelectorField")

    fun testCompletionBrowserField() = assertCompletion("TestForm", "BrowserField")

    fun testCompletionTileField() = assertCompletion("TestForm", "TileField")

    fun testCompletionAccordionField() = assertCompletion("TestForm", "AccordionField")

    fun testCompletionMenu() = assertCompletion("TestRadioButtonGroupForm", "Menu")

    fun testCompletionMenuWithoutMenuTypes() = assertCompletion("TestForm", "Menu")

    fun testCompletionKeyStroke() = assertCompletion("TestForm", "KeyStroke")

    fun testCompletionCode() = assertCompletion("TestCodeType", "Code")

    fun testCompletionFormHandler() = assertCompletion("TestFormExtension", "FormHandler")

    fun testCompletionColumn() = assertCompletion("TestTableFieldForm", "Column")

    fun testCompletionTile() = assertCompletion("TestTileFieldForm", "Tile")

    fun testCompletionGroup() = assertCompletion("TestAccordionFieldForm", "Group")

    fun testCompletionExtension() {
        val source = doCompletion("TestFormExtension", message("template.Extension")) // the owner must be entered by the user
        assertTrue(source, source.contains("class MyExtension extends AbstractExtension<"))
        assertTrue(source, source.contains("import org.eclipse.scout.rt.shared.extension.AbstractExtension;"))
    }

    private fun assertCompletion(testClassName: String, templateName: String) =
        assertNoCompileErrors(testClassName, doCompletion(testClassName, message("template.$templateName")))

    private fun doCompletion(testClassName: String, finishLookupName: String): String {
        val psiFile = myFixture.configureByFile(testClassName + JavaTypes.JAVA_FILE_SUFFIX)
        myFixture.complete(CompletionType.BASIC, 1)
        val lookupElementToSelect = myFixture.lookupElements
            ?.filter { it.getUserData(TemplateHelper.SCOUT_LOOKUP_ELEMENT_MARKER) ?: false }
            ?.firstOrNull { it.lookupString == finishLookupName }
            ?: throw AssertionFailedError("No LookupElement with name '$finishLookupName' found in completion list.")
        val lookup = myFixture.lookup as LookupImpl
        lookup.finishLookup('\n', lookupElementToSelect)
        return psiFile.text
    }

    private fun assertNoCompileErrors(simpleName: String, source: String) {
        // exclude IntelliJ jars as these are not required
        JavaEnvironmentWithEcjBuilder.create()
            .withoutScoutSdk()
            .excludeIfContains("/xml-apis/xml-apis/") // because also present in the JRE
            .excludeIfContains("/org.eclipse.scout.sdk/org.eclipse.scout.sdk.s2i/") // exclude s2i
            .excludeIfContains("/.gradle/caches/") // exclude IJ
            .accept {
                SdkJavaAssertions.assertNoCompileErrors(it, source, null, simpleName)
            }
    }
}