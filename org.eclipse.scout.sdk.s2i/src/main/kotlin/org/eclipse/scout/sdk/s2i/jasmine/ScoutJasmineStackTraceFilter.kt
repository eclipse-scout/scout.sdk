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

import com.intellij.execution.filters.Filter
import com.intellij.execution.filters.OpenFileHyperlinkInfo
import com.intellij.openapi.project.Project

/**
 * Links the source-mapped stack trace frames of the specs to the source files.
 * A frame references a file by the name of its npm package and the path within the package, e.g. `webpack://@eclipse-scout/core/src/widget/Widget.ts:12:5`.
 */
class ScoutJasmineStackTraceFilter(private val m_project: Project, private val m_sources: ScoutJasmineSources) : Filter {

    private companion object {
        /** groups: source URL, line, column */
        val FRAME_PATTERN = Regex("(" + Regex.escape(ScoutJasmine.WEBPACK_URL_PREFIX) + """[^\s:()]+):(\d+):(\d+)""")
    }

    override fun applyFilter(line: String, entireLength: Int): Filter.Result? {
        val lineStart = entireLength - line.length
        val items = FRAME_PATTERN.findAll(line).mapNotNull { match ->
            val (url, lineNumber, column) = match.destructured
            val file = m_sources.findFile(url) ?: return@mapNotNull null
            val hyperlink = OpenFileHyperlinkInfo(m_project, file, lineNumber.toInt() - 1, column.toInt() - 1)
            Filter.ResultItem(lineStart + match.range.first, lineStart + match.range.last + 1, hyperlink)
        }.toList()
        return if (items.isEmpty()) null else Filter.Result(items)
    }
}
