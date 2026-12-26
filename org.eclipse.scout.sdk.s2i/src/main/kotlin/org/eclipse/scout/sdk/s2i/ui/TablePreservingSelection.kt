/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.ui

import javax.swing.JTable
import javax.swing.JViewport
import javax.swing.RowSorter
import javax.swing.SortOrder
import javax.swing.event.TableModelEvent
import javax.swing.table.TableColumn
import javax.swing.table.TableModel

/**
 * A [JTable] which tries to preserve selection, column width and sort order when the table data or structure changes.
 */
open class TablePreservingSelection(model: TableModel, private val m_indexToRowMapper: (Int) -> Any) : JTable(model) {

    private var m_selectionListenerArmed = true
    private val m_selectedRows = ArrayList<Any>()
    var tableColumnsChangedCallback: ((TableModelEvent?) -> Unit)? = null
    var columnWidthSupplier: ((TableColumn) -> Int)? = null
        set(value) {
            if (value != null) {
                (0 until columnModel.columnCount)
                    .map { columnModel.getColumn(it) }
                    .forEach { it.preferredWidth = value(it) }
            }
            field = value
        }

    init {
        selectionModel.addListSelectionListener { backupRowSelection() }
    }

    override fun tableChanged(e: TableModelEvent?) {
        @Suppress("SENSELESS_COMPARISON")
        if (m_selectedRows != null) { // may be null during constructor execution
            val isTableDataChanged = e?.lastRow == Int.MAX_VALUE
            val isTableStructureChanged = e == null || e.firstRow == TableModelEvent.HEADER_ROW
            if (isTableStructureChanged || isTableDataChanged) {
                runPreservingSelectionAndSorting {
                    super.tableChanged(e)
                    tableColumnsChangedCallback?.invoke(e)
                }
                return
            }
        }

        super.tableChanged(e)
    }

    private fun runPreservingSelectionAndSorting(runnable: () -> Unit) {
        val selectedHeaders = backupColumnSelection()
        val columnWidths = backupColumnWidths()
        val sorting = backupSortOrder()

        withoutSelectionBackup(runnable)

        // restore sorting before the selection otherwise the view-model-index map in the JTable is wrong
        restoreSortOrder(sorting)

        restoreColumnWidth(columnWidths)

        // compute new indices
        val newRowIndices = modelIndicesOf(m_selectedRows)
            .map { convertRowIndexToView(it) }
            .filter { it >= 0 } // rows hidden by the filter have no view index
        val newColIndices = selectedHeaders
                .mapNotNull { findColumnWithHeaderValue(it) }
                .map { it.modelIndex }
                .map { convertColumnIndexToView(it) }

        restoreSelection(newRowIndices, newColIndices)
        revealSelection(newRowIndices, newColIndices)
    }

    private fun withoutSelectionBackup(runnable: () -> Unit) {
        m_selectionListenerArmed = false
        try {
            runnable()
        } finally {
            m_selectionListenerArmed = true
        }
    }

    private fun modelIndicesOf(rows: List<Any>): List<Int> {
        if (rows.isEmpty()) return emptyList()
        val indexByRow = HashMap<Any, Int>()
        (0 until model.rowCount).forEach { indexByRow.putIfAbsent(m_indexToRowMapper(it), it) }
        return rows.mapNotNull { indexByRow[it] }
    }

    fun scrollToSelection() {
        revealSelection(selectedRows.toList(), selectedColumns.toList())
    }

    private fun backupSortOrder() = rowSorter.sortKeys
            .associate { columnModel.getColumn(it.column).headerValue to it.sortOrder }

    private fun backupColumnSelection() = selectedColumns
            .map { columnModel.getColumn(it).headerValue }

    private fun backupColumnWidths() = (0 until columnModel.columnCount)
        .map { columnModel.getColumn(it) }
        .associate { it.headerValue to it.preferredWidth }

    private fun restoreColumnWidth(columnWidths: Map<Any, Int>) =
            (0 until columnModel.columnCount)
                    .map { columnModel.getColumn(it) }
                    .map { col -> (columnWidths[col.headerValue] ?: columnWidthSupplier?.invoke(col))?.let { col.preferredWidth = it } }

    private fun revealSelection(rowIndices: List<Int>, colIndices: List<Int>) {
        if (rowIndices.isEmpty() || colIndices.isEmpty()) {
            return // nothing to reveal
        }

        val viewport = parent as JViewport
        val rect = getCellRect(rowIndices[0], colIndices[0], true)
        val viewRect = viewport.viewRect

        rect.setLocation(rect.x - viewRect.x, rect.y - viewRect.y)
        var centerY = (viewRect.height - rect.height) / 2
        if (rect.y < centerY) {
            centerY = -centerY
        }
        rect.translate(0, centerY)
        viewport.scrollRectToVisible(rect)
    }

    private fun restoreSortOrder(sorting: Map<Any, SortOrder>) {
        rowSorter.sortKeys = sorting.entries
                .associate { findColumnWithHeaderValue(it.key) to it.value }
                .filter { it.key != null }
                .map { RowSorter.SortKey(it.key!!.modelIndex, it.value) }
    }

    private fun restoreSelection(rowIndices: List<Int>, colIndices: List<Int>) {
        colIndices.forEach { addColumnSelectionInterval(it, it) }
        if (rowIndices.isEmpty()) return
        withoutSelectionBackup {
            rowIndices.forEach { addRowSelectionInterval(it, it) }
        }
        backupRowSelection()
    }

    private fun findColumnWithHeaderValue(headerValue: Any): TableColumn? {
        for (i in 0 until columnCount) {
            val column = columnModel.getColumn(i)
            if (column.headerValue == headerValue) {
                return column
            }
        }
        return null
    }

    private fun backupRowSelection() {
        if (!m_selectionListenerArmed) {
            return
        }
        m_selectedRows.clear()
        m_selectedRows.addAll(
            selectedRows
                .map { convertRowIndexToModel(it) }
                .map { m_indexToRowMapper(it) })
    }
}