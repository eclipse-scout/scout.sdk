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
package org.eclipse.scout.sdk.s2i.model.js

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.fileEditor.FileDocumentManager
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

    private lateinit var m_moduleDir: Path

    override fun setUp() {
        super.setUp()
        m_moduleDir = Files.createDirectories(Path.of(myFixture.tempDirPath, "jsmodule"))
        Files.writeString(m_moduleDir.resolve("package.json"), """{"name": "test", "version": "1.0.0", "main": "src/index.js"}""")
        Files.createDirectories(m_moduleDir.resolve("src"))
        Files.writeString(m_moduleDir.resolve("src/index.js"), "export class First {}\nexport class Second {}\n")
        refreshTempDir(myFixture)
        project.getService(JsModelManager::class.java)
    }

    fun testUnsavedTopLevelRemoval() = assertModuleRemovedBy { editDocument("src/index.js", "export class Second {}\n", "", false) }

    fun testPackageJsonSaved() = assertModuleRemovedBy { editDocument("package.json", "1.0.0", "1.0.1", true) }

    fun testExternalContentChange() = assertModuleRemovedBy { Files.writeString(m_moduleDir.resolve("src/index.js"), "export class Changed {}\n") }

    fun testExternalRename() = assertModuleRemovedBy { Files.move(m_moduleDir.resolve("src"), m_moduleDir.resolve("renamed")) }

    fun testFileDeleted() = assertModuleRemovedBy { Files.delete(m_moduleDir.resolve("src/index.js")) }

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
            PlatformTestUtil.waitWithEventsDispatching("Change not processed", { processing.count == 0L }, 20)
            val access = ApplicationManager.getApplication().executeOnPooledThread { JsModelManager.getOrCreateNodeModuleAfterBufferedEvents(myFixture.module) }
            assertThrows(TimeoutException::class.java) { access.get(1, TimeUnit.SECONDS) }
            finishProcessing.countDown()
            PlatformTestUtil.waitWithEventsDispatching("Module not returned", { access.isDone }, 20)
            access.get()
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
            val access = { PlatformTestUtil.waitForFuture(ApplicationManager.getApplication().executeOnPooledThread<Any?> { JsModelManager.getOrCreateNodeModuleAfterBufferedEvents(myFixture.module) }, 20_000) }
            access()
            val newModule = nodeModule()
            assertNotSame(module, newModule)
            access()
            assertSame(newModule, nodeModule())
        } finally {
            NodeModulesProvider.removeProvider(cancelingProvider)
        }
    }

    fun testUpToDateModuleContainsLatestChanges() {
        val module = nodeModule()
        editDocument("src/index.js", "export class Second {}\n", "", false)
        assertSame(module, nodeModule()) // change not processed yet
        PlatformTestUtil.waitForFuture(ApplicationManager.getApplication().executeOnPooledThread { JsModelManager.getOrCreateNodeModuleAfterBufferedEvents(myFixture.module) }, 1_500)
        assertNotSame(module, nodeModule())
    }

    private fun assertModuleRemovedBy(change: () -> Unit) {
        val module = nodeModule()
        assertSame(module, nodeModule())
        change()
        refreshTempDir(myFixture)
        PlatformTestUtil.waitWithEventsDispatching("Node module still cached", { nodeModule() !== module }, 20)
    }

    private fun nodeModule() = NodeModulesProvider.createNodeModule(m_moduleDir, project).orElseThrow()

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
