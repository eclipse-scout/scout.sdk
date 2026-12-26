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
package org.eclipse.scout.sdk.s2i

import com.intellij.psi.PsiClass
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiIdentifier
import com.intellij.psi.util.PsiTreeUtil
import org.eclipse.scout.sdk.s2i.util.ApiHelper

class FindEnclosingClassTest : AbstractTestCaseWithRunningClasspathModule() {

    override fun setUp() {
        super.setUp()
        myFixture.addClass("public class MyForm extends org.eclipse.scout.rt.client.ui.form.AbstractForm {}")
        myFixture.addClass("public class MyGenericForm<T> extends org.eclipse.scout.rt.client.ui.form.AbstractForm {}")
    }

    fun testClassItself() = assertEnclosingForm("OtherForm", "class Other<caret>Form extends AbstractForm {}")

    fun testSkipsClassesOfOtherType() = assertEnclosingForm("OtherForm", "class OtherForm extends AbstractForm { class Inner { int m_<caret>field; } }")

    fun testNoMatchingClass() = assertEnclosingForm(null, "class Outer { class In<caret>ner {} }")

    fun testExtensionOwner() = assertEnclosingForm("MyForm", extension("MyForm"))

    fun testGenericExtensionOwner() = assertEnclosingForm("MyGenericForm", extension("MyGenericForm<String>"))

    fun testExtensionOwnerNotAccepted() = assertEnclosingForm(null, extension("MyForm"), false)

    fun testTypeParameterAsExtensionOwner() =
        assertEnclosingForm(null, "abstract class MyExtension<OWNER extends AbstractForm> extends AbstractFormExtension<OWNER> { MyExtension(OWNER owner) { super(owner); } class In<caret>ner {} }")

    fun testElementOutsideOfFile() {
        val directory = configure("class Any<caret>Class {}").containingFile.containingDirectory
        assertNull(directory.findEnclosingClass(FORM_FQN, scoutApi(), true))
    }

    private fun extension(owner: String) =
        "class MyExtension extends AbstractFormExtension<$owner> { MyExtension($owner owner) { super(owner); } class In<caret>ner {} }"

    private fun assertEnclosingForm(expectedName: String?, source: String, acceptExtensionOwner: Boolean = true) {
        val element = configure(source)
        assertEquals(expectedName, element.findEnclosingClass(FORM_FQN, scoutApi(), acceptExtensionOwner)?.name)
    }

    private fun configure(source: String): PsiElement {
        myFixture.configureByText(
            "Source.java", """
            import org.eclipse.scout.rt.client.extension.ui.form.AbstractFormExtension;
            import org.eclipse.scout.rt.client.ui.form.AbstractForm;

            $source
            """.trimIndent()
        )
        myFixture.checkHighlighting(false, false, false)
        val element = myFixture.file.findElementAt(myFixture.caretOffset)!!
        assertInstanceOf(element, PsiIdentifier::class.java)
        assertNotNull(PsiTreeUtil.getParentOfType(element, PsiClass::class.java))
        return element
    }

    private fun scoutApi() = ApiHelper.requireScoutApiFor(myFixture.file)

    companion object {
        private const val FORM_FQN = "org.eclipse.scout.rt.client.ui.form.IForm"
    }
}
