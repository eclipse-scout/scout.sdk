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
package org.eclipse.scout.sdk.s2i.model.typescript

import com.intellij.lang.javascript.psi.JSReferenceExpression
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class IdeaNodeModulesInventoryTest : BasePlatformTestCase() {

    private val m_modules by lazy { IdeaNodeModules(project) }

    fun testInvalidPackageJson() {
        listOf("{\"name\": \"a\", ", "[]", "").forEachIndexed { index, content ->
            val packageJson = myFixture.addFileToProject("module$index/package.json", content).virtualFile
            val module = m_modules.create(packageJson.parent)!!
            assertEquals("unknown", module.api().packageJson().name())
            assertTrue(module.packageJson().dependencies().isEmpty())
        }
    }

    fun testNewNestedPackageJson() {
        myFixture.addFileToProject("outer/package.json", "{\"name\": \"outer\"}")
        val file = myFixture.addFileToProject("outer/inner/a.js", "export class A {}")
        assertEquals("outer", m_modules.findContainingModule(file)?.packageJson()?.getString("name"))

        val packageJson = myFixture.addFileToProject("outer/inner/package.json", "{\"name\": \"inner\"}").virtualFile
        m_modules.remove(packageJson.parent)
        assertEquals("inner", m_modules.findContainingModule(file)?.packageJson()?.getString("name"))
    }

    fun testRemoveIgnoresDirectoriesWithSamePrefix() {
        val packageJson = myFixture.addFileToProject("foo/package.json", "{\"name\": \"foo\"}").virtualFile
        val sibling = myFixture.addFileToProject("foo-bar/a.js", "").virtualFile
        val module = m_modules.create(packageJson.parent)!!
        assertEquals(emptySet<IdeaNodeModule>(), m_modules.remove(sibling))
        assertEquals(setOf(module), m_modules.remove(packageJson))
    }

    fun testCyclicReferences() {
        myFixture.addFileToProject("cycle/package.json", "{\"name\": \"cycle\"}")
        val file = myFixture.addFileToProject("cycle/a.js", "export class A { static x = A.y; static y = A.x; }")
        val reference = PsiTreeUtil.findChildrenOfType(file, JSReferenceExpression::class.java).first { it.text == "A.y" }
        assertNull(m_modules.findContainingModule(file)!!.resolveReferenceTarget(reference))
    }
}
