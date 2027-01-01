/*
 * Copyright (c) 2010, 2027 BSI Business Systems Integration AG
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
package org.eclipse.scout.sdk.s2i.model.js

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.diagnostic.ControlFlowException
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.project.IndexNotReadyException
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.psi.PsiDocumentManager
import com.intellij.testFramework.PlatformTestUtil
import org.eclipse.scout.sdk.core.typescript.model.api.NodeModulesProvider
import org.eclipse.scout.sdk.core.typescript.model.spi.NodeModuleSpi
import org.eclipse.scout.sdk.core.typescript.model.spi.NodeModulesProviderSpi
import org.eclipse.scout.sdk.s2i.AbstractTestCaseWithRunningClasspathModule
import org.eclipse.scout.sdk.s2i.refreshTempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

class JsModelManagerTest : AbstractTestCaseWithRunningClasspathModule() {

    private companion object {
        const val WIDGET_SOURCE = """
            export class Widget {
              static State = {
                OPEN: 1
              };
              constructor() {
                this.text = null;
              }
              _init() {
                this.resolveTextKeys(['text']);
              }
              render() {
                this.title = 'a';
              }
            }
            """
    }

    private lateinit var m_moduleDir: Path

    override fun setUp() {
        super.setUp()
        m_moduleDir = Files.createDirectories(Path.of(myFixture.tempDirPath, "jsmodule"))
        Files.writeString(m_moduleDir.resolve("package.json"), """{"name": "test", "version": "1.0.0", "main": "src/index.js"}""")
        Files.createDirectories(m_moduleDir.resolve("src"))
        Files.writeString(m_moduleDir.resolve("src/index.js"), "export class First {}\nexport class Second {}\n")
        Files.writeString(m_moduleDir.resolve("src/Widget.js"), WIDGET_SOURCE)
        refreshTempDir(myFixture)
        project.getService(JsModelManager::class.java)
    }

    fun testUnsavedTopLevelRemoval() = assertModuleRemovedBy { editDocument("src/index.js", "export class Second {}\n", "", false) }

    fun testConstructorChange() {
        assertModuleRemovedBy { editWidget("this.text = null;", "this.text = null;\nthis.label = null;") }
        assertModuleRemovedBy { editWidget("this.label = null;", "this.label = 'a';") }
        assertModuleRemovedBy { editWidget("this.label = 'a';", "") }
    }

    fun testEnumChange() {
        assertModuleRemovedBy { editWidget("OPEN: 1", "OPEN: 1,\nCLOSED: 2") }
        assertModuleRemovedBy { editWidget("CLOSED: 2", "CLOSED: 3") }
    }

    fun testTextKeyChange() = assertModuleRemovedBy { editWidget("['text']", "['text', 'label']") }

    fun testOtherChangesAreIgnored() {
        val module = nodeModule()
        editWidget("this.title = 'a';", "this.title = 'b';\nthis.other = {a: 1};")
        editWidget("  constructor", "\n\n  constructor")
        editWidget("this.text = null;", "this.text = null; // comment")
        processBufferedEvents()
        assertSame(module, nodeModule())
    }

    fun testPackageJsonSaved() = assertModuleRemovedBy { editDocument("package.json", "1.0.0", "1.0.1", true) }

    fun testExternalContentChange() = assertModuleRemovedBy(true) { Files.writeString(m_moduleDir.resolve("src/index.js"), "export class Changed {}\n") }

    fun testExternalRename() = assertModuleRemovedBy { Files.move(m_moduleDir.resolve("src"), m_moduleDir.resolve("renamed")) }

    fun testFileDeleted() = assertModuleRemovedBy { Files.delete(m_moduleDir.resolve("src/index.js")) }

    fun testControlFlowIsNotHandledAsLoadError() {
        val controlFlow = object : RuntimeException(), ControlFlowException {}
        listOf(ProcessCanceledException(), controlFlow, IndexNotReadyException.create()).forEach { expected ->
            val thrown = runCatching { JsModelManager.handleJsModelLoadError(expected, "test") }.exceptionOrNull()
            assertSame(expected, thrown)
        }
    }

    fun testUpToDateModuleWaitsForChangesBeingProcessed() {
        val processing = CountDownLatch(1)
        val finishProcessing = CountDownLatch(1)
        val blockingProvider = object : NodeModulesProviderSpi {
            override fun create(nodeModuleDir: Path): Optional<NodeModuleSpi> = Optional.empty()
            override fun remove(changedPath: Path): Set<NodeModuleSpi> {
                processing.countDown()
                finishProcessing.await(30, TimeUnit.SECONDS)
                return emptySet()
            }

            override fun clear(): Set<NodeModuleSpi> = emptySet()
        }
        NodeModulesProvider.registerProvider(blockingProvider, blockingProvider)
        try {
            nodeModule()
            editDocument("src/index.js", "export class Second {}\n", "", false)
            val processingAccess = accessAfterBufferedEvents()
            PlatformTestUtil.waitWithEventsDispatching("Change not processed", { processing.count == 0L }, 20)
            val waitingAccess = accessAfterBufferedEvents()
            assertThrows(TimeoutException::class.java) { waitingAccess.get(300, TimeUnit.MILLISECONDS) }
            finishProcessing.countDown()
            PlatformTestUtil.waitForFuture(processingAccess, 20_000)
            PlatformTestUtil.waitForFuture(waitingAccess, 20_000)
        } finally {
            finishProcessing.countDown()
            NodeModulesProvider.removeProvider(blockingProvider)
        }
    }

    fun testAllModulesAreRemovedOnceIfProcessingIsCanceled() {
        val cancelingProvider = object : NodeModulesProviderSpi {
            override fun create(nodeModuleDir: Path): Optional<NodeModuleSpi> = Optional.empty()
            override fun remove(changedPath: Path): Set<NodeModuleSpi> = throw ProcessCanceledException()
            override fun clear(): Set<NodeModuleSpi> = emptySet()
        }
        val module = nodeModule()
        NodeModulesProvider.registerProvider(cancelingProvider, cancelingProvider)
        try {
            editDocument("src/index.js", "export class Second {}\n", "", false)
            processBufferedEvents()
            val newModule = nodeModule()
            assertNotSame(module, newModule)
            processBufferedEvents()
            assertSame(newModule, nodeModule())
        } finally {
            NodeModulesProvider.removeProvider(cancelingProvider)
        }
    }

    fun testUpToDateModuleContainsLatestChanges() {
        val module = nodeModule()
        editDocument("src/index.js", "export class Second {}\n", "", false)
        processBufferedEvents()
        assertNotSame(module, nodeModule())
    }

    private fun accessAfterBufferedEvents() = ApplicationManager.getApplication().executeOnPooledThread<Any?> { JsModelManager.getOrCreateNodeModuleAfterBufferedEvents(myFixture.module) }

    private fun processBufferedEvents() = PlatformTestUtil.waitForFuture(accessAfterBufferedEvents(), 20_000)

    /**
     * @param waitForDelayedProcessing Specifies if the change is processed by the delayed processor. Otherwise, it is processed immediately.
     */
    private fun assertModuleRemovedBy(waitForDelayedProcessing: Boolean = false, change: () -> Unit) {
        val module = nodeModule()
        assertSame(module, nodeModule())
        change()
        refreshTempDir(myFixture)
        if (waitForDelayedProcessing) {
            PlatformTestUtil.waitWithEventsDispatching("Node module still cached", { nodeModule() !== module }, 20)
        } else {
            processBufferedEvents()
            assertNotSame(module, nodeModule())
        }
    }

    private fun nodeModule() = NodeModulesProvider.createNodeModule(m_moduleDir, project).orElseThrow()

    private fun editWidget(old: String, new: String) = editDocument("src/Widget.js", old, new, false)

    @Suppress("UsePropertyAccessSyntax")
    private fun editDocument(path: String, old: String, new: String, save: Boolean) {
        val file = LocalFileSystem.getInstance().findFileByNioFile(m_moduleDir.resolve(path)) ?: throw AssertionError("File $path not found")
        assertNotNull(psiManager.findFile(file)?.node?.firstChildNode) // load PSI
        val documentManager = FileDocumentManager.getInstance()
        val document = documentManager.getDocument(file) ?: throw AssertionError("No document for $path")
        WriteCommandAction.runWriteCommandAction(project) {
            document.setText(document.text.replace(old, new))
            PsiDocumentManager.getInstance(project).commitDocument(document)
        }
        if (save) documentManager.saveDocument(document)
    }
}
