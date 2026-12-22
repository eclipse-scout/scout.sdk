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

import com.intellij.execution.ExecutionException
import com.intellij.execution.configurations.RuntimeConfigurationError
import com.intellij.execution.configurations.RuntimeConfigurationException
import com.intellij.execution.configurations.RuntimeConfigurationWarning
import com.intellij.execution.executors.DefaultRunExecutor
import com.intellij.execution.runners.ExecutionEnvironmentBuilder
import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.JDOMUtil
import com.intellij.openapi.util.io.NioFiles
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.eclipse.scout.sdk.s2i.jasmine.ScoutJasmineRunConfiguration.Scope
import org.jdom.Element
import java.nio.file.Files
import java.nio.file.Path

class ScoutJasmineRunConfigurationTest : BasePlatformTestCase() {

    private lateinit var m_root: Path
    private lateinit var m_moduleDir: Path
    private lateinit var m_specFile: Path

    override fun setUp() {
        super.setUp()
        m_root = Files.createTempDirectory("scoutJasmine")
        m_moduleDir = Files.createDirectories(m_root.resolve("module"))
        m_specFile = write(m_moduleDir.resolve("test/OuterSpec.ts"))
        write(m_moduleDir.resolve("test.config.js"))
        write(m_root.resolve("node_modules/@eclipse-scout/cli/bin/scout-scripts.js"))
        refresh()
    }

    private fun refresh() = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(m_root)!!.refresh(false, true)

    override fun tearDown() {
        try {
            NioFiles.deleteRecursively(m_root)
        } finally {
            super.tearDown()
        }
    }

    private fun write(file: Path): Path {
        Files.createDirectories(file.parent)
        return Files.writeString(file, "")
    }

    private fun configuration(scope: Scope = Scope.TEST) = ScoutJasmineRunConfiguration(project, scoutJasmineConfigurationType().factory, "test").apply {
        this.scope = scope
        workingDirectory = m_moduleDir.toString()
        testDirectory = m_moduleDir.resolve("test").toString()
        testFile = m_specFile.toString()
        testNames = listOf("Outer", "Inner")
    }

    fun testWriteAndReadExternal() {
        val names = listOf("Outer ", " Inner", "tab\t", "line\nbreak", """"quoted" \ <tag> & 'x'""", " ")
        val original = configuration(Scope.DIRECTORY).apply {
            testNames = names
            showBrowser = true
        }
        val written = Element("configuration")
        original.writeExternal(written)
        val element = JDOMUtil.load(JDOMUtil.write(written))

        val read = ScoutJasmineRunConfiguration(project, scoutJasmineConfigurationType().factory, "test")
        read.readExternal(element)
        assertEquals(Scope.DIRECTORY, read.scope)
        assertEquals(original.workingDirectory, read.workingDirectory)
        assertEquals(original.testDirectory, read.testDirectory)
        assertEquals(original.testFile, read.testFile)
        assertEquals(names, read.testNames)
        assertTrue(read.showBrowser)
    }

    fun testReadExternalDefaults() {
        val read = ScoutJasmineRunConfiguration(project, scoutJasmineConfigurationType().factory, "test")
        read.readExternal(Element("configuration"))
        assertEquals(Scope.TEST, read.scope)
        assertEquals("", read.workingDirectory)
        assertEquals("", read.testDirectory)
        assertEquals("", read.testFile)
        assertEmpty(read.testNames)
        assertFalse(read.showBrowser)
    }

    fun testCheckConfiguration() {
        // valid: at most the warning about a missing Node.js interpreter, depending on the test environment
        Scope.entries.forEach { scope ->
            val e = runCatching { configuration(scope).checkConfiguration() }.exceptionOrNull()
            if (e != null) {
                assertSame(RuntimeConfigurationWarning::class.java, e.javaClass)
                assertEquals(message("jasmine.no.node.interpreter"), e.localizedMessage)
            }
        }

        assertCheck(configuration().apply { workingDirectory = m_root.resolve("missing").toString() }, RuntimeConfigurationError::class.java, "jasmine.invalid.working.directory")
        assertCheck(configuration(Scope.DIRECTORY).apply { testDirectory = "" }, RuntimeConfigurationError::class.java, "jasmine.invalid.test.directory")
        assertCheck(configuration(Scope.FILE).apply { testFile = m_moduleDir.resolve("test/Missing.ts").toString() }, RuntimeConfigurationError::class.java, "jasmine.invalid.test.file")
        assertCheck(configuration().apply { testNames = emptyList() }, RuntimeConfigurationError::class.java, "jasmine.invalid.test.names")

        val outside = write(m_root.resolve("other/OtherSpec.ts"))
        val nested = write(m_moduleDir.resolve("nested/NestedSpec.ts"))
        write(m_moduleDir.resolve("nested/test.config.js"))
        val dependency = write(m_moduleDir.resolve("node_modules/pkg/PkgSpec.ts"))
        refresh()
        assertCheck(configuration(Scope.FILE).apply { testFile = outside.toString() }, RuntimeConfigurationError::class.java, "jasmine.outside.working.directory")
        assertCheck(configuration(Scope.DIRECTORY).apply { testDirectory = outside.parent.toString() }, RuntimeConfigurationError::class.java, "jasmine.outside.working.directory")
        assertCheck(configuration(Scope.FILE).apply { testFile = m_moduleDir.resolve("../other/OtherSpec.ts").toString() }, RuntimeConfigurationError::class.java, "jasmine.outside.working.directory")
        assertCheck(configuration(Scope.FILE).apply { testFile = nested.toString() }, RuntimeConfigurationError::class.java, "jasmine.outside.working.directory")
        assertCheck(configuration(Scope.DIRECTORY).apply { testDirectory = nested.parent.toString() }, RuntimeConfigurationError::class.java, "jasmine.outside.working.directory")
        assertCheck(configuration(Scope.FILE).apply { testFile = dependency.toString() }, RuntimeConfigurationError::class.java, "jasmine.outside.working.directory")
        assertCheck(configuration(Scope.MODULE).apply { workingDirectory = m_moduleDir.resolve("test").toString() }, RuntimeConfigurationError::class.java, "jasmine.no.test.config")
    }

    fun testSelectionOfConfiguration() {
        assertEquals(listOf(listOf("Outer", "Inner")), ScoutJasmineSpecSelection.of(configuration()).paths)
        val e = runCatching { ScoutJasmineSpecSelection.of(configuration().apply { testNames = emptyList() }) }.exceptionOrNull()
        assertInstanceOf(e, ExecutionException::class.java)
        assertEquals(message("jasmine.invalid.test.names"), e!!.message)
    }

    fun testExecuteWithoutProcess() {
        val environment = ExecutionEnvironmentBuilder(project, DefaultRunExecutor.getRunExecutorInstance()).runProfile(configuration()).build()
        val exceptions = listOf(ExecutionException("no specs"), ProcessCanceledException())
        exceptions.forEach { expected ->
            val state = ScoutJasmineRunProfileState(configuration(), environment) { throw expected }
            assertSame(expected, runCatching { state.execute(environment.executor, environment.runner) }.exceptionOrNull())
        }
    }

    fun testEditor() {
        val names = listOf("Outer\nsecond line", """a\nb \ c""", """"quoted" 'x'""", " spaces ", "Inner")
        val original = configuration().apply {
            testNames = names
            showBrowser = true
        }
        val editor = ScoutJasmineRunConfigurationEditor(project)
        try {
            editor.resetFrom(original)
            val edited = configuration(Scope.MODULE)
            editor.applyTo(edited)
            assertEquals(Scope.TEST, edited.scope)
            assertEquals(names, edited.testNames)
            assertTrue(edited.showBrowser)

            editor.resetFrom(original.apply {
                testFile = """C:\dev\module\test\OuterSpec.ts"""
                showBrowser = false
            })
            editor.applyTo(edited)
            assertFalse(edited.showBrowser)
            assertEquals("C:/dev/module/test/OuterSpec.ts", edited.testFile)
        } finally {
            Disposer.dispose(editor)
        }
    }

    fun testParseNames() {
        val text = """
            Outer suite
              "Inner\nsuite "

            "quoted" text
            C:\new
            "a", "b"
            null
        """.trimIndent()
        assertEquals(listOf("Outer suite", "Inner\nsuite ", "\"quoted\" text", "C:\\new", "\"a\", \"b\"", "null"), ScoutJasmineRunConfigurationEditor.parseNames(text))
        assertEmpty(ScoutJasmineRunConfigurationEditor.parseNames(" \n"))
    }

    fun testCheckConfigurationWithoutScoutCli() {
        NioFiles.deleteRecursively(m_root.resolve("node_modules"))
        refresh()
        assertCheck(configuration(), RuntimeConfigurationError::class.java, "jasmine.scout.cli.not.found", m_moduleDir.toString())
    }

    private fun assertCheck(configuration: ScoutJasmineRunConfiguration, expected: Class<out RuntimeConfigurationException>, textKey: String, vararg params: Any) {
        val e = runCatching { configuration.checkConfiguration() }.exceptionOrNull()
        assertSame(expected, e?.javaClass)
        assertEquals(message(textKey, *params), e?.localizedMessage)
    }
}
