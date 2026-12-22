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

import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.options.SettingsEditor
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.openapi.util.io.FileUtil
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.dsl.listCellRenderer.textListCellRenderer
import com.intellij.util.ui.FormBuilder
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.eclipse.scout.sdk.s2i.jasmine.ScoutJasmineRunConfiguration.Scope
import javax.swing.JComponent

class ScoutJasmineRunConfigurationEditor(project: Project) : SettingsEditor<ScoutJasmineRunConfiguration>() {

    companion object {
        /**
         * @param text one description per line: a JSON string or, if it is not a valid one, the description itself
         */
        fun parseNames(text: String) = text.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { line -> line.takeIf { it.startsWith('"') }?.let { ScoutJasmine.fromJson("[$it]") }?.singleOrNull() ?: line }
    }

    private val m_scope = ComboBox(Scope.entries.toTypedArray()).apply {
        renderer = textListCellRenderer("") { message(it.textKey) }
        addItemListener { updateEnabled() }
    }
    private val m_workingDirectory = TextFieldWithBrowseButton().apply {
        addBrowseFolderListener(project, FileChooserDescriptorFactory.singleDir())
    }
    private val m_testDirectory = TextFieldWithBrowseButton().apply {
        addBrowseFolderListener(project, FileChooserDescriptorFactory.singleDir())
    }
    private val m_testFile = TextFieldWithBrowseButton().apply {
        addBrowseFolderListener(project, FileChooserDescriptorFactory.singleFile())
    }
    private val m_testNames = JBTextArea(4, 60)
    private val m_showBrowser = JBCheckBox(message("jasmine.show.browser"))

    override fun resetEditorFrom(configuration: ScoutJasmineRunConfiguration) {
        m_scope.item = configuration.scope
        m_workingDirectory.text = configuration.workingDirectory
        m_testDirectory.text = configuration.testDirectory
        m_testFile.text = configuration.testFile
        m_testNames.text = configuration.testNames.joinToString("\n") { ScoutJasmine.toJson(it) }
        m_showBrowser.isSelected = configuration.showBrowser
        updateEnabled()
    }

    override fun applyEditorTo(configuration: ScoutJasmineRunConfiguration) {
        configuration.scope = m_scope.item ?: Scope.TEST
        configuration.workingDirectory = path(m_workingDirectory)
        configuration.testDirectory = path(m_testDirectory)
        configuration.testFile = path(m_testFile)
        configuration.testNames = parseNames(m_testNames.text)
        configuration.showBrowser = m_showBrowser.isSelected
    }

    override fun createEditor(): JComponent = FormBuilder.createFormBuilder()
        .addLabeledComponent(message("jasmine.working.directory"), m_workingDirectory)
        .addLabeledComponent(message("jasmine.scope"), m_scope)
        .addLabeledComponent(message("jasmine.test.directory"), m_testDirectory)
        .addLabeledComponent(message("jasmine.test.file"), m_testFile)
        .addLabeledComponent(message("jasmine.test.names"), JBScrollPane(m_testNames), true)
        .addTooltip(message("jasmine.test.names.tooltip"))
        .addComponent(m_showBrowser)
        .addTooltip(message("jasmine.show.browser.tooltip"))
        .panel

    /** the file chooser returns system-dependent paths */
    private fun path(field: TextFieldWithBrowseButton) = FileUtil.toSystemIndependentName(field.text.trim())

    private fun updateEnabled() {
        val scope = m_scope.item
        m_testDirectory.isEnabled = scope == Scope.DIRECTORY
        m_testFile.isEnabled = scope == Scope.FILE || scope == Scope.TEST
        m_testNames.isEnabled = scope == Scope.TEST
    }
}
