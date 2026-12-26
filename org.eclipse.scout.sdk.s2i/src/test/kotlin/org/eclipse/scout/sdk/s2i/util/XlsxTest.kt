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
package org.eclipse.scout.sdk.s2i.util

import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.outputStream

class XlsxTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun testWriteAndParse() {
        val file = tempDir.resolve("test.xlsx").toFile()
        val data = listOf(listOf("key", "default"), listOf("a", "text a"))
        Xlsx.write(data, "sheet", file)
        assertEquals(data, Xlsx.parse(file))
    }

    @Test
    fun testCellsAndRowsKeepTheirIndex() {
        val file = tempDir.resolve("test.xlsx")
        XSSFWorkbook().use { wb ->
            val sheet = wb.createSheet()
            val header = sheet.createRow(1)
            header.createCell(0).setCellValue("key")
            header.createCell(1).setCellValue("default")
            sheet.createRow(2) // row without cells
            sheet.createRow(4).createCell(1).setCellValue("text without key")
            file.outputStream().use { wb.write(it) }
        }
        assertEquals(listOf(emptyList(), listOf("key", "default"), emptyList(), emptyList(), listOf(null, "text without key")), Xlsx.parse(file.toFile()))
    }
}
