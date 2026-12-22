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

import com.intellij.execution.filters.OpenFileHyperlinkInfo
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class ScoutJasmineStackTraceFilterTest : BasePlatformTestCase() {

    private lateinit var m_filter: ScoutJasmineStackTraceFilter

    override fun setUp() {
        super.setUp()
        myFixture.addFileToProject("module/package.json", """{"name": "@eclipse-scout/chart"}""")
        myFixture.addFileToProject("module/test/chart/ChartSpec.ts", "describe('Chart', () => {\n  it('works', () => {\n    expect(1).toBe(2);\n  });\n});")
        myFixture.addFileToProject("module/node_modules/@eclipse-scout/core/src/Widget.ts", "export class Widget {\n}")
        val moduleDir = myFixture.findFileInTempDir("module")
        m_filter = ScoutJasmineStackTraceFilter(project, ScoutJasmineSources(moduleDir))
    }

    fun testFrameOfModule() {
        val line = "    at UserContext.<anonymous> (webpack://@eclipse-scout/chart/test/chart/ChartSpec.ts:3:15)\n"
        val prefix = "Expected 1 to be 2.\n"
        val item = m_filter.applyFilter(line, prefix.length + line.length)!!.resultItems.single()

        val linkText = "webpack://@eclipse-scout/chart/test/chart/ChartSpec.ts:3:15"
        assertEquals(prefix.length + line.indexOf(linkText), item.highlightStartOffset)
        assertEquals(prefix.length + line.indexOf(linkText) + linkText.length, item.highlightEndOffset)

        val descriptor = (item.hyperlinkInfo as OpenFileHyperlinkInfo).descriptor!!
        assertEquals("ChartSpec.ts", descriptor.file.name)
        val document = FileDocumentManager.getInstance().getDocument(descriptor.file)!!
        assertEquals(document.getLineStartOffset(2) + 14, descriptor.offset)
    }

    fun testFrameOfDependency() {
        val line = "    at Widget.init (webpack://@eclipse-scout/core/src/Widget.ts:2:1)"
        val item = m_filter.applyFilter(line, line.length)!!.resultItems.single()
        assertEquals("Widget.ts", (item.hyperlinkInfo as OpenFileHyperlinkInfo).descriptor!!.file.name)
    }

    fun testUnknownFrames() {
        assertNull(m_filter.applyFilter("    at <Jasmine>", 16))
        assertNull(m_filter.applyFilter("    at f (webpack://@unknown/package/src/A.ts:1:1)", 49))
        assertNull(m_filter.applyFilter("    at f (webpack://@eclipse-scout/chart/test/Missing.ts:1:1)", 59))
    }
}
