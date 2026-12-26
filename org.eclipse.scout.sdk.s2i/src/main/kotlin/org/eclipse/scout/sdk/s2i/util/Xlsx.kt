/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.util

import org.apache.poi.ss.formula.BaseFormulaEvaluator
import org.apache.poi.ss.formula.ConditionalFormattingEvaluator
import org.apache.poi.ss.usermodel.*
import org.apache.poi.ss.util.WorkbookUtil
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.eclipse.scout.sdk.core.util.CoreUtils
import org.eclipse.scout.sdk.core.util.SdkException
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream


object Xlsx {

    /**
     * Exports the given table data into a xlsx file
     * @param tableData The data to export
     * @param sheetName The name of the sheet holding the data
     * @param file The file to export to
     */
    fun write(tableData: List<List<String?>>, sheetName: String, file: File) {
        XSSFWorkbook().use { wb ->
            wb.properties.coreProperties.creator = CoreUtils.getUsername()
            wb.properties.coreProperties.title = "Translation Export"
            wb.properties.extendedProperties.application = "Eclipse Scout Plugin for IntelliJ IDEA"
            val sheet = wb.createSheet(WorkbookUtil.createSafeSheetName(sheetName))
            for (rowIndex in tableData.indices) {
                val row = sheet.createRow(rowIndex)
                val rowData = tableData[rowIndex]
                for (colIndex in rowData.indices) {
                    row.createCell(colIndex)
                        .setCellValue(rowData[colIndex])
                }
            }

            BufferedOutputStream(FileOutputStream(file)).use {
                wb.write(it)
            }
        }
    }

    /**
     * Parses the first sheet of the given [File] and returns its cell values.
     * The list indices correspond to the row and column indices of the sheet. Missing rows are returned as empty lists, missing cells as null.
     * @param file The file to import
     * @return the table content of the first sheet of the workbook.
     * @throws SdkException if there is an error parsing the file.
     */
    fun parse(file: File): List<List<String?>> {
        try {
            WorkbookFactory.create(file, null, true).use {
                val sheets = it.sheetIterator()
                if (!sheets.hasNext()) {
                    return emptyList()
                }
                val formulaEvaluator = it.creationHelper.createFormulaEvaluator() as BaseFormulaEvaluator
                val cfEvaluator = ConditionalFormattingEvaluator(it, formulaEvaluator)
                return processFirstSheet(sheets.next(), formulaEvaluator, cfEvaluator)
            }
        } catch (e: Exception) {
            throw SdkException(e)
        }
    }

    private fun processFirstSheet(sheet: Sheet, formulaEvaluator: FormulaEvaluator, cfEvaluator: ConditionalFormattingEvaluator): List<List<String?>> {
        val formatter = DataFormatter()
        return (0..sheet.lastRowNum).map { rowIndex ->
            val row = sheet.getRow(rowIndex) ?: return@map emptyList()
            // lastCellNum is the index of the last cell plus one, or -1 if there are no cells
            (0 until row.lastCellNum).map { colIndex ->
                row.getCell(colIndex, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL)
                    ?.let { formatter.formatCellValue(it, formulaEvaluator, cfEvaluator) }
            }
        }
    }
}