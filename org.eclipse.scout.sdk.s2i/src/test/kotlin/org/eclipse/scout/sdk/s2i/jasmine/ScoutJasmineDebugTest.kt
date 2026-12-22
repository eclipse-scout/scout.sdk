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

import com.intellij.execution.executors.DefaultDebugExecutor
import com.intellij.execution.executors.DefaultRunExecutor
import com.intellij.openapi.application.WriteAction
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.SystemInfo
import com.intellij.openapi.util.io.NioFiles
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

class ScoutJasmineDebugTest : BasePlatformTestCase() {

    private lateinit var m_moduleDir: VirtualFile
    private lateinit var m_sources: ScoutJasmineSources

    override fun setUp() {
        super.setUp()
        myFixture.addFileToProject("module/package.json", """{"name": "@eclipse-scout/chart"}""")
        myFixture.addFileToProject("module/test/chart/ChartSpec.ts", "describe('Chart', () => {});")
        myFixture.addFileToProject("module/node_modules/@eclipse-scout/core/src/Widget.ts", "export class Widget {}")
        myFixture.addFileToProject("module/node_modules/jquery/dist/jquery.js", "")
        m_moduleDir = myFixture.findFileInTempDir("module")
        m_sources = ScoutJasmineSources(m_moduleDir)
    }

    fun testSourcesOfPackages() {
        assertEquals("ChartSpec.ts", m_sources.findFile("webpack://@eclipse-scout/chart/test/chart/ChartSpec.ts")?.name)
        assertEquals("Widget.ts", m_sources.findFile("webpack://@eclipse-scout/core/src/Widget.ts")?.name)
        assertEquals("jquery.js", m_sources.findFile("webpack://jquery/dist/jquery.js")?.name)
        assertNull(m_sources.findFile("webpack://@eclipse-scout/chart/test/Missing.ts"))
        assertNull(m_sources.findFile("webpack://@unknown/package/src/A.ts"))
    }

    fun testSourcesOfTransitiveDependencies() {
        myFixture.addFileToProject("module/node_modules/@eclipse-scout/core/package.json", """{"name": "@eclipse-scout/core", "dependencies": {"@bsi/chat": "1"}, "devDependencies": {"@bsi/dev": "1"}}""")
        myFixture.addFileToProject("module/node_modules/@eclipse-scout/core/node_modules/@bsi/chat/package.json", """{"name": "@bsi/chat", "peerDependencies": {"@eclipse-scout/core": "1"}}""")
        myFixture.addFileToProject("module/node_modules/@eclipse-scout/core/node_modules/@bsi/chat/src/Chat.ts", "")
        myFixture.addFileToProject("module/node_modules/@eclipse-scout/core/node_modules/@bsi/dev/src/Dev.ts", "")
        val packageJson = myFixture.findFileInTempDir("module/package.json")
        WriteAction.runAndWait<IOException> { VfsUtil.saveText(packageJson, """{"name": "@eclipse-scout/chart", "devDependencies": {"@eclipse-scout/core": "1"}}""") }

        val sources = ScoutJasmineSources(m_moduleDir)
        val chat = sources.findFile("webpack://@bsi/chat/src/Chat.ts")!!
        assertEquals("webpack://@bsi/chat/src/Chat.ts", sources.findUrl(chat))
        assertNull(sources.findFile("webpack://@bsi/dev/src/Dev.ts"))
    }

    fun testSourcesInPnpmWorkspace() {
        val root = Files.createTempDirectory("scoutJasmine").toRealPath()
        try {
            write(root.resolve("chart/package.json"), """{"name": "@eclipse-scout/chart", "dependencies": {"@eclipse-scout/core": "1"}}""")
            write(root.resolve("core/package.json"), """{"name": "@eclipse-scout/core", "dependencies": {"jquery": "4"}}""")
            write(root.resolve("core/src/Widget.ts"), "")
            write(root.resolve("node_modules/.pnpm/jquery@4/node_modules/jquery/package.json"), """{"name": "jquery"}""")
            write(root.resolve("node_modules/.pnpm/jquery@4/node_modules/jquery/dist/jquery.js"), "")
            link(root.resolve("chart/node_modules/@eclipse-scout/core"), root.resolve("core"))
            link(root.resolve("core/node_modules/jquery"), root.resolve("node_modules/.pnpm/jquery@4/node_modules/jquery"))
            val rootDir = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(root)!!
            VfsUtil.markDirtyAndRefresh(false, true, true, rootDir)

            val sources = ScoutJasmineSources(rootDir.findChild("chart")!!)
            assertEquals(rootDir.findFileByRelativePath("core/src/Widget.ts"), sources.findFile("webpack://@eclipse-scout/core/src/Widget.ts"))
            assertEquals(rootDir.findFileByRelativePath("node_modules/.pnpm/jquery@4/node_modules/jquery/dist/jquery.js"), sources.findFile("webpack://jquery/dist/jquery.js"))
            assertEquals("webpack://@eclipse-scout/core/src/Widget.ts", sources.findUrl(rootDir.findFileByRelativePath("core/src/Widget.ts")!!))
            assertEquals("webpack://@eclipse-scout/core/src/Widget.ts", sources.findUrl(rootDir.findFileByRelativePath("chart/node_modules/@eclipse-scout/core/src/Widget.ts")!!))
        } finally {
            NioFiles.deleteRecursively(root)
        }
    }

    private fun write(file: Path, content: String) {
        Files.createDirectories(file.parent)
        Files.writeString(file, content)
    }

    /**
     * Links a directory like pnpm: with a junction on Windows, which requires no privileges, and with a symbolic link otherwise.
     */
    private fun link(link: Path, target: Path) {
        Files.createDirectories(link.parent)
        if (!SystemInfo.isWindows) {
            Files.createSymbolicLink(link, target)
            return
        }
        val process = ProcessBuilder("cmd", "/c", "mklink", "/J", link.toString(), target.toString()).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        assertEquals(output, 0, process.waitFor())
    }

    fun testVmConnectionOfCompatibleApi() {
        val connection = ScoutJasmineVmConnections.create(project)
        try {
            assertNull(connection.url)
        } finally {
            Disposer.dispose(connection)
        }
    }

    fun testDebugRunnerAcceptsScoutJasmineConfigurations() {
        val runner = ScoutJasmineDebugRunner()
        val configuration = ScoutJasmineRunConfiguration(project, scoutJasmineConfigurationType().factory, "test")
        assertTrue(runner.canRun(DefaultDebugExecutor.EXECUTOR_ID, configuration))
        assertFalse(runner.canRun(DefaultRunExecutor.EXECUTOR_ID, configuration))
    }
}
