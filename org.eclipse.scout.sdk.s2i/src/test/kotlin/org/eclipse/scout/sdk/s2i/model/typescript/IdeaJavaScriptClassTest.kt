/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.model.typescript

import com.intellij.lang.javascript.psi.ecmal4.JSClass
import com.intellij.psi.util.PsiTreeUtil
import org.eclipse.scout.sdk.s2i.model.AbstractES6ClassTest

class IdeaJavaScriptClassTest : AbstractES6ClassTest("SomeClass", "javascript/moduleWithExternalImports") {

    override fun isOptionalPossible() = false

    override fun isGenericsPossible() = false

    fun testAnonymousDefaultClass() {
        val file = myFixture.addFileToProject("src/Anonymous.js", "export default class {}")
        val jsClass = PsiTreeUtil.findChildOfType(file, JSClass::class.java)!!
        val nodeModule = myIdeaNodeModule.spi() as IdeaNodeModule
        assertEquals("default", nodeModule.nodeElementFactory().createJavaScriptClass(jsClass).name())
    }
}