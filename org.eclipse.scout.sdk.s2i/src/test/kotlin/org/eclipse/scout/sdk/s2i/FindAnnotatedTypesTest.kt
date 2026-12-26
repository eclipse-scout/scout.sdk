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

import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.search.LocalSearchScope
import com.intellij.psi.search.SearchScope
import com.intellij.testFramework.IndexingTestUtil

class FindAnnotatedTypesTest : AbstractTestCaseWithRunningClasspathModule() {

    override fun setUp() {
        super.setUp()
        myFixture.addClass("package other; public @interface ClassId { String value(); }")
        myFixture.addClass(
            """
            package pck;
            import org.eclipse.scout.rt.platform.classid.ClassId;
            @ClassId("1")
            public class First {
              @ClassId("2")
              @Deprecated
              public static class Inner { }
              public static class InnerWithoutAnnotation { }
              @Deprecated
              public static class InnerWithOtherAnnotation { }
            }
            """.trimIndent()
        )
        myFixture.addClass("package pck; @org.eclipse.scout.rt.platform.classid.ClassId(\"3\") public class Second<T> extends First { }")
        myFixture.addClass("package pck; @other.ClassId(\"4\") public class SameSimpleName { }")
        IndexingTestUtil.waitUntilIndexesAreReady(project)
    }

    fun testProjectScope() =
        assertEquals(setOf("pck.First", "pck.First.Inner", "pck.Second"), findTypesWithClassId(GlobalSearchScope.projectScope(project)))

    fun testFileScope() {
        val file = project.findTypesByName("pck.First").first().containingFile
        val expected = setOf("pck.First", "pck.First.Inner")
        assertEquals(expected, findTypesWithClassId(GlobalSearchScope.fileScope(file)))
        assertEquals(expected, findTypesWithClassId(LocalSearchScope(file)))
    }

    fun testLibraries() {
        val types = findTypesWithClassId(GlobalSearchScope.allScope(project))
        assertContainsElements(types, "pck.First", "org.eclipse.scout.rt.client.ui.accordion.AbstractAccordion")
    }

    private fun findTypesWithClassId(scope: SearchScope) =
        project.findAllTypesAnnotatedWith("org.eclipse.scout.rt.platform.classid.ClassId", scope).map { it.qualifiedName }.toSet()
}
