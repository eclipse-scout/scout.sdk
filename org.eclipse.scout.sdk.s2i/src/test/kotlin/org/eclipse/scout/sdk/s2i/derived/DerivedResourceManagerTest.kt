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
package org.eclipse.scout.sdk.s2i.derived

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.search.GlobalSearchScope.projectScope
import com.intellij.psi.search.SearchScope
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.JavaCodeInsightFixtureTestCase
import org.eclipse.scout.sdk.core.s.derived.IDerivedResourceHandler
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger

class DerivedResourceManagerTest : JavaCodeInsightFixtureTestCase() {

    private companion object {
        const val SILENT_TIME_MILLIS = 500L
    }

    private val m_executed = ConcurrentLinkedQueue<String>()
    private lateinit var m_manager: DerivedResourceManagerImplementor

    override fun setUp() {
        super.setUp()
        m_manager = DerivedResourceManagerImplementor(project, SILENT_TIME_MILLIS)
        Disposer.register(testRootDisposable, m_manager)
    }

    fun testRegisteredTypeIsUpdatedOnSave() {
        val source = myFixture.addFileToProject("a.txt", "a").virtualFile
        val other = myFixture.addFileToProject("b.xml", "<b/>").virtualFile
        val factory = TestingFactory(source)
        m_manager.addDerivedResourceHandlerFactory(factory)
        m_manager.start()

        // file without sources
        editAndSave(other)
        waitFor { factory.searches.get() == 1 }
        assertTrue(m_executed.isEmpty())

        // files saved within the same interval are updated together
        editAndSave(other)
        editAndSave(source)
        editAndSave(source)
        waitFor { m_executed.isNotEmpty() }
        val end = System.currentTimeMillis() + 2 * SILENT_TIME_MILLIS
        waitFor { System.currentTimeMillis() > end } // there must not be another update
        assertEquals(listOf("a.txt"), m_executed.toList())
        assertEquals(2, factory.searches.get())
    }

    fun testTypeIsUpdatedOnDemandWithoutRegistration() {
        val source = myFixture.addFileToProject("a.txt", "a").virtualFile
        val future = m_manager.scheduleUpdate(projectScope(project), TestingFactory(source), "Test", "Error")
        waitFor { future.isDone }
        assertEquals(listOf("a.txt"), m_executed.toList())
    }

    fun testOnlyOneUpdateOfSameTypeAtATime() {
        val source = myFixture.addFileToProject("a.txt", "a").virtualFile
        val numRunning = AtomicInteger()
        val maxRunning = AtomicInteger()
        val factory = TestingFactory(source) {
            maxRunning.accumulateAndGet(numRunning.incrementAndGet(), Math::max)
            Thread.sleep(200)
            numRunning.decrementAndGet()
        }
        val futures = List(3) { m_manager.scheduleUpdate(projectScope(project), factory, "Test", "Error") }
        waitFor { futures.all { it.isDone } }
        assertEquals(3, m_executed.size)
        assertEquals(1, maxRunning.get())
    }

    private fun waitFor(condition: () -> Boolean) = PlatformTestUtil.waitWithEventsDispatching("update not finished", condition, 20)

    private fun editAndSave(file: VirtualFile) {
        val documentManager = FileDocumentManager.getInstance()
        val document = documentManager.getDocument(file)!!
        WriteCommandAction.runWriteCommandAction(project) { document.insertString(document.textLength, " ") }
        documentManager.saveDocument(document)
    }

    private inner class TestingFactory(private vararg val m_files: VirtualFile, private val m_task: () -> Unit = {}) : DerivedResourceHandlerFactory {

        val searches = AtomicInteger()

        override fun createHandlersFor(scope: SearchScope, project: Project, indicator: ProgressIndicator) = sequenceOf(m_files).onEach { searches.incrementAndGet() }
            .flatMap { it.asSequence() }
            .filter { scope.contains(it) }
            .map { file ->
                IDerivedResourceHandler { _, _ ->
                    m_executed.add(file.name)
                    m_task()
                    emptyList()
                }
            }
    }
}
