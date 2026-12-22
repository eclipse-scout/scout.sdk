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
package org.eclipse.scout.sdk.s2i.jasmine

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.Urls

class ScoutJasmineFileFinderTest : BasePlatformTestCase() {

    private lateinit var m_finder: ScoutJasmineFileFinder

    override fun setUp() {
        super.setUp()
        myFixture.addFileToProject("module/package.json", """{"name": "@eclipse-scout/chart"}""")
        myFixture.addFileToProject("module/test/chart/ChartSpec.ts", "describe('Chart', () => {});")
        myFixture.addFileToProject("module/node_modules/@eclipse-scout/core/package.json", """{"name": "@eclipse-scout/core"}""")
        myFixture.addFileToProject("module/node_modules/@eclipse-scout/core/src/Widget.ts", "export class Widget {}")
        myFixture.addFileToProject("module/node_modules/jquery/dist/jquery.js", "")
        m_finder = ScoutJasmineFileFinder(ScoutJasmineSources(myFixture.findFileInTempDir("module")))
    }

    fun testFileOfModule() = assertMapping("webpack://@eclipse-scout/chart/test/chart/ChartSpec.ts", "module/test/chart/ChartSpec.ts")

    fun testFileOfDependency() = assertMapping("webpack://@eclipse-scout/core/src/Widget.ts", "module/node_modules/@eclipse-scout/core/src/Widget.ts")

    private fun assertMapping(url: String, path: String) {
        val file = myFixture.findFileInTempDir(path)
        assertEquals(file, findFile(url))
        assertEquals(file, findFile("$url?a1b2"))
        assertEquals(listOf(Urls.parseEncoded(url)), m_finder.getRemoteUrls(file))
    }

    fun testFileOfDependencyWithoutPackageJson() {
        assertEquals("jquery.js", findFile("webpack://jquery/dist/jquery.js")?.name)
    }

    fun testUnknownUrls() {
        assertNull(findFile("webpack://@unknown/package/src/A.ts"))
        assertNull(findFile("http://127.0.0.1:1234/__spec__/spec-bundle.js"))
    }

    fun testRemoteUrlOfFileOutsideOfPackages() {
        val file = myFixture.addFileToProject("other/Other.ts", "").virtualFile
        assertEquals(listOf(Urls.newFromVirtualFile(file)), m_finder.getRemoteUrls(file))
    }

    private fun findFile(url: String) = m_finder.findFile(Urls.parseEncoded(url)!!, project)
}
