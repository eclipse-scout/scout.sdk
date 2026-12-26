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
package org.eclipse.scout.sdk.s2i.ui

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import javax.swing.JScrollPane
import javax.swing.RowFilter
import javax.swing.table.DefaultTableModel
import javax.swing.table.TableModel
import javax.swing.table.TableRowSorter

class TablePreservingSelectionTest {

    private val m_columns = arrayOf<Any>("Key", "Text")
    private val m_model = DefaultTableModel(arrayOf(arrayOf<Any>("k1", "a"), arrayOf<Any>("k2", "b")), m_columns)
    private val m_table = TablePreservingSelection(m_model) { m_model.getValueAt(it, 0) }

    init {
        JScrollPane(m_table)
        val sorter = TableRowSorter<TableModel>(m_model)
        sorter.rowFilter = object : RowFilter<TableModel, Int>() {
            override fun include(entry: Entry<out TableModel, out Int>) = entry.getStringValue(1) != "hidden"
        }
        m_table.rowSorter = sorter
        m_table.cellSelectionEnabled = true
        m_table.setRowSelectionInterval(1, 1)
        m_table.setColumnSelectionInterval(0, 0)
    }

    @Test
    fun testSelectedRowIsMoved() {
        m_model.setDataVector(arrayOf(arrayOf<Any>("k0", "a"), arrayOf<Any>("k1", "a"), arrayOf<Any>("k2", "b")), m_columns)
        assertArrayEquals(intArrayOf(2), m_table.selectedRows)
    }

    @Test
    fun testSelectedRowIsHiddenByFilter() {
        m_model.setDataVector(arrayOf(arrayOf<Any>("k1", "a"), arrayOf<Any>("k2", "hidden")), m_columns)
        assertEquals(1, m_table.rowCount)
        assertEquals(0, m_table.selectedRowCount)
    }

    @Test
    fun testMultipleSelectedRowsArePreservedRepeatedly() {
        m_table.setRowSelectionInterval(0, 1)
        m_model.setDataVector(arrayOf(arrayOf<Any>("k2", "b"), arrayOf<Any>("k0", "a"), arrayOf<Any>("k1", "a")), m_columns)
        assertArrayEquals(intArrayOf(0, 2), m_table.selectedRows)
        m_model.setDataVector(arrayOf(arrayOf<Any>("k0", "a"), arrayOf<Any>("k1", "a"), arrayOf<Any>("k2", "b")), m_columns)
        assertArrayEquals(intArrayOf(1, 2), m_table.selectedRows)
    }

    @Test
    fun testSelectionIsBackedUpAfterRestore() {
        m_table.setRowSelectionInterval(0, 1)
        m_model.setDataVector(arrayOf(arrayOf<Any>("k2", "b")), m_columns)
        assertArrayEquals(intArrayOf(0), m_table.selectedRows)
        m_model.setDataVector(arrayOf(arrayOf<Any>("k1", "a"), arrayOf<Any>("k2", "b")), m_columns)
        assertArrayEquals(intArrayOf(1), m_table.selectedRows)
    }
}
