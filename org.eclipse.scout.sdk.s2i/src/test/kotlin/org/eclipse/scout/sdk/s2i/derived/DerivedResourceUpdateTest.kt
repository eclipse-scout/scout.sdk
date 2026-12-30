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

import com.intellij.ide.highlighter.JavaFileType
import com.intellij.notification.Notification
import com.intellij.notification.Notifications
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.WriteAction
import com.intellij.openapi.editor.Document
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileDocumentSynchronizationVetoer
import com.intellij.openapi.progress.EmptyProgressIndicator
import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.ReadonlyStatusHandler
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.JavaPsiFacade
import com.intellij.psi.PsiClass
import com.intellij.psi.PsiJavaFile
import com.intellij.psi.PsiManager
import com.intellij.psi.search.FileTypeIndex
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.search.GlobalSearchScope.fileScope
import com.intellij.psi.search.GlobalSearchScope.projectScope
import com.intellij.psi.search.SearchScope
import com.intellij.testFramework.LoggedErrorProcessor
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.JavaCodeInsightFixtureTestCase
import com.intellij.testFramework.replaceService
import com.intellij.util.concurrency.AppExecutorUtil
import org.eclipse.scout.sdk.core.log.LogMessage
import org.eclipse.scout.sdk.core.log.SdkConsole
import org.eclipse.scout.sdk.core.s.derived.AbstractDerivedResourceHandler
import org.eclipse.scout.sdk.core.s.derived.IDerivedResourceHandler
import org.eclipse.scout.sdk.core.s.environment.IEnvironment
import org.eclipse.scout.sdk.core.s.environment.IFuture
import org.eclipse.scout.sdk.core.s.environment.IProgress
import org.eclipse.scout.sdk.core.s.environment.SdkFuture
import org.eclipse.scout.sdk.s2i.IdeaLogger
import org.eclipse.scout.sdk.s2i.derived.java.DerivedResourceInputWithIdea
import org.eclipse.scout.sdk.s2i.derived.java.JavaDependentSourceSearch
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment.Factory.computeInReadAction
import org.eclipse.scout.sdk.s2i.toScoutProgress
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * The handlers used in this test create a class "XData" for each class "X".
 */
class DerivedResourceUpdateTest : JavaCodeInsightFixtureTestCase() {

    private val m_executed = ConcurrentLinkedQueue<String>()
    private val m_notifications = ConcurrentLinkedQueue<String>()
    private val m_filesBeingWritten = ConcurrentHashMap.newKeySet<Path>()
    private val m_indicator by lazy { EmptyProgressIndicator() }

    override fun setUp() {
        super.setUp()
        SdkConsole.setConsoleSpi(IdeaLogger())
        ApplicationManager.getApplication().messageBus.connect(testRootDisposable).subscribe(Notifications.TOPIC, object : Notifications {
            override fun notify(notification: Notification) {
                m_notifications.add(notification.content)
            }
        })
    }

    override fun tearDown() {
        try {
            SdkConsole.setConsoleSpi(null)
        } finally {
            super.tearDown()
        }
    }

    fun testCreatesAndUpdatesFiles() {
        val a = addClass("A", "int a;")
        addClass("B", "int b;")
        val bData = addClass("BData", "int old;")
        runUpdate(projectScope(project))
        assertEquals("class AData { int a; }", contentOf(a, "AData"))
        assertEquals("class BData { int b; }", contentOf(bData, "BData"))
        assertTrue(m_filesBeingWritten.isEmpty())
        assertTrue(m_notifications.isEmpty())
    }

    fun testWhitespaceChangeIsNotWritten() {
        val a = addClass("A", "int a;")
        val aData = myFixture.addFileToProject("AData.java", "class   AData\n{ int a;\n }").virtualFile
        val stamp = aData.modificationStamp
        runUpdate(fileScope(project, a))
        assertEquals(listOf("A"), m_executed.toList())
        assertEquals(stamp, aData.modificationStamp)
    }

    fun testWhitespaceChangeOfOtherResourceIsWritten() {
        val a = addClass("A", "int a;")
        val yaml = myFixture.addFileToProject("a.yaml", "a:\nb: 1").virtualFile.toNioPath()
        runUpdate(fileScope(project, a), TestingFactory { _, env -> env.writeResource("a:\n  b: 1", yaml, null) })
        assertEquals("a:\n  b: 1", Files.readString(yaml).trim())
    }

    fun testWindowsLineSeparatorsArePreserved() {
        val a = addClass("A", "int a;")
        addClass("B", "int b;")
        val aData = addClass("AData", "")
        val bData = addClass("BData", "")
        val yaml = myFixture.addFileToProject("a.yaml", "").virtualFile
        WriteAction.run<RuntimeException> {
            aData.setBinaryContent("class AData {\r\n  int old;\r\n}\r\n".toByteArray())
            bData.setBinaryContent("class BData {\r\n  int b;\r\n}\r\n".toByteArray())
            yaml.setBinaryContent("a:\r\n  b: 1\r\n".toByteArray())
        }
        val stamp = bData.modificationStamp
        runUpdate(projectScope(project), TestingFactory { type, env ->
            createData(type, env)
            if (type == "A") {
                env.writeResource("class AData {\r\n  int a;\r\n}\r\n", aData.toNioPath(), null)
                env.writeResource("a:\r\n  b: 2\r\n", yaml.toNioPath(), null)
            }
        })
        assertEquals(m_notifications.toString(), 0, m_notifications.size)
        assertEquals("class AData {\r\n  int a;\r\n}", contentOf(a, "AData"))
        assertEquals("a:\r\n  b: 2", Files.readString(yaml.toNioPath()).trim())
        assertEquals(stamp, bData.modificationStamp)
    }

    fun testLargeUpdateDoesNotAffectIndependentFiles() {
        val files = (1..60).map { addClass("Item$it", "int i$it;") }
        addClass("B", "Item60Data item;")
        addClass("X", "int x;")
        val xData = addClass("XData", "int old;")
        runUpdate(GlobalSearchScope.filesScope(project, files))
        assertEquals("class Item1Data { int i1; }", contentOf(xData, "Item1Data"))
        assertEquals("class BData { Item60Data item; }", contentOf(xData, "BData"))
        assertEquals("class XData { int old; }", contentOf(xData, "XData"))
        assertFalse("X" in m_executed)
    }

    fun testDependentFilesAreUpdated() {
        val a = addClass("A", "int a;")
        addClass("AData", "int old;")
        addClass("B", "AData a;")
        addClass("C", "int c;")
        myFixture.addFileToProject("Sub.java", "class Sub extends A { int s; }")
        runUpdate(fileScope(project, a))
        assertEquals("A", m_executed.first())
        assertEquals(setOf("A", "B", "Sub"), m_executed.toSet())
        assertEquals("class BData { AData a; }", contentOf(a, "BData"))
        assertFalse(Files.exists(pathOf(a, "CData")))
    }

    fun testDependentFilesAreIgnoredIfNothingChanged() {
        val a = addClass("A", "int a;")
        addClass("AData", "int a;")
        addClass("B", "AData a;")
        runUpdate(fileScope(project, a))
        assertEquals(listOf("A"), m_executed.toList())
    }

    fun testFailureDoesNotStopOthers() {
        val a = addClass("A", "int a;")
        addClass("B", "int b;")
        runUpdate(projectScope(project)) { name, _ -> if (name == "A") throw IllegalStateException("expected") }
        assertEquals("class BData { int b; }", contentOf(a, "BData"))
        assertFalse(Files.exists(pathOf(a, "AData")))
        assertEquals(1, m_notifications.size)
        assertTrue(m_notifications.first(), m_notifications.first().contains("A"))
    }

    fun testFailedHandlerIsRepeated() {
        val a = addClass("A", "int a;")
        val count = AtomicInteger()
        runUpdate(fileScope(project, a)) { _, _ -> if (count.incrementAndGet() == 1) throw ProcessCanceledException() }
        assertEquals("class AData { int a; }", contentOf(a, "AData"))
        assertEquals(2, count.get())
        assertTrue(m_notifications.isEmpty())
    }

    fun testCancel() {
        val a = addClass("A", "int a;")
        addClass("B", "int b;")
        try {
            runUpdate(projectScope(project)) { _, _ -> m_indicator.cancel() }
            fail("update should have been canceled")
        } catch (_: ProcessCanceledException) {
            assertFalse(Files.exists(pathOf(a, "AData")))
            assertFalse(Files.exists(pathOf(a, "BData")))
        }
    }

    fun testCancelDoesNotWaitForPendingTasks() {
        val a = addClass("A", "int a;")
        val pendingTask = SdkFuture<Unit>()
        val factory = TestingFactory(m_futures = listOf(pendingTask)) { _, _ ->
            AppExecutorUtil.getAppScheduledExecutorService().schedule({ m_indicator.cancel() }, 200, TimeUnit.MILLISECONDS)
        }
        try {
            runUpdate(fileScope(project, a), factory)
            fail("update should have been canceled")
        } catch (_: ProcessCanceledException) {
            PlatformTestUtil.waitWithEventsDispatching("worker is still waiting for the task", { pendingTask.isCancelled }, 10)
        } finally {
            pendingTask.cancel(false)
        }
    }

    fun testErrorOfTaskIsReported() {
        val a = addClass("A", "int a;")
        val error = IOException("expected")
        val reportedErrors = ConcurrentLinkedQueue<Throwable>()
        SdkConsole.setConsoleSpi(object : IdeaLogger() {
            override fun println(msg: LogMessage) {
                msg.throwables().forEach { reportedErrors.add(it) }
                super.println(msg)
            }
        })
        runUpdate(fileScope(project, a), TestingFactory(m_futures = listOf(SdkFuture.completed<Unit>(null as Unit?, error))) { _, _ -> })
        assertEquals(listOf(error), reportedErrors.filterIsInstance<SdkFuture.CompositeException>().flatMap { it.exceptions() })
    }

    fun testUnsavedChangesAreNotLost() {
        val a = addClass("A", "int a;")
        val target = myFixture.addFileToProject("Target.java", "class Target { }").virtualFile
        val factory = TestingFactory { type, env ->
            m_executed.add(type)
            val existing = Files.readString(target.toNioPath())
            if (m_executed.size == 1) ApplicationManager.getApplication().invokeAndWait { edit(target, "class Target { int user; }") }
            env.writeResource(existing.replace("}", "int a; }"), target.toNioPath(), null)
        }
        runUpdate(fileScope(project, a), factory)
        assertEquals("class Target { int user; int a; }", contentOf(a, "Target"))
        assertEquals(2, m_executed.size)
        assertTrue(m_notifications.isEmpty())
    }

    fun testChangesOutsideTheIdeAreNotLost() {
        val a = addClass("A", "int a;")
        val target = myFixture.addFileToProject("Target.java", "class Target { }").virtualFile.toNioPath()
        val factory = TestingFactory { type, env ->
            m_executed.add(type)
            val existing = savedContent(target)!!
            if (m_executed.size == 1) Files.writeString(target, "class Target { int external; }")
            env.writeResource(existing.replace("}", "int a; }"), target, null)
        }
        runUpdate(fileScope(project, a), factory)
        assertEquals("class Target { int external; int a; }", contentOf(a, "Target"))
        assertEquals(2, m_executed.size)
        assertTrue(m_notifications.isEmpty())
    }

    fun testChangeAfterContentHasBeenCheckedIsNotLost() {
        val a = addClass("A", "int a;")
        val target = myFixture.addFileToProject("Target.java", "class Target { }").virtualFile
        val factory = TestingFactory { type, env ->
            m_executed.add(type)
            val existing = savedContent(target.toNioPath())!!
            (env as DerivedResourceEnvironment).requireContent(target.toNioPath(), existing)
            if (m_executed.size == 1) {
                ApplicationManager.getApplication().invokeAndWait {
                    edit(target, "class Target { int user; }")
                    FileDocumentManager.getInstance().saveAllDocuments()
                }
            }
            env.writeResource(existing.replace("}", "int a; }"), target.toNioPath(), null)
        }
        runUpdate(fileScope(project, a), factory)
        assertEquals("class Target { int user; int a; }", contentOf(a, "Target"))
        assertEquals(2, m_executed.size)
        assertTrue(m_notifications.isEmpty())
    }

    fun testOutdatedBaseContentIsRejected() {
        val a = addClass("A", "int a;")
        val target = myFixture.addFileToProject("Target.java", "class Target { }").virtualFile.toNioPath()
        val factory = TestingFactory { type, env ->
            m_executed.add(type)
            val base = if (m_executed.size == 1) "class Target { int old; }" else savedContent(target)!!
            (env as DerivedResourceEnvironment).requireContent(target, base)
            env.writeResource(base.replace("}", "int a; }"), target, null)
        }
        runUpdate(fileScope(project, a), factory)
        assertEquals("class Target { int a; }", contentOf(a, "Target"))
        assertEquals(2, m_executed.size)
    }

    fun testFilesAreDeleted() {
        val a = addClass("A", "int a;")
        val obsolete = myFixture.addFileToProject("Obsolete.java", "class Obsolete { }").virtualFile.toNioPath()
        runUpdate(fileScope(project, a), TestingFactory { type, env ->
            env.deleteIfExists(obsolete)
            createData(type, env)
        })
        assertFalse(Files.exists(obsolete))
        assertEquals("class AData { int a; }", contentOf(a, "AData"))
        assertTrue(m_notifications.isEmpty())
    }

    fun testDependentFilesAreUpdatedIfFileIsSavedLater() {
        val a = addClass("A", "int a;")
        val aData = addClass("AData", "int old;")
        addClass("B", "AData a;")
        val count = AtomicInteger()
        FileDocumentSynchronizationVetoer.EP_NAME.point.registerExtension(object : FileDocumentSynchronizationVetoer() {
            override fun maySaveDocument(document: Document, isSaveExplicit: Boolean) =
                FileDocumentManager.getInstance().getFile(document) != aData || count.incrementAndGet() > 1
        }, testRootDisposable)
        runUpdate(fileScope(project, a))
        assertTrue(count.get() > 1)
        assertEquals("class AData { int a; }", contentOf(a, "AData"))
        assertEquals("class BData { AData a; }", contentOf(a, "BData"))
        assertTrue(m_notifications.isEmpty())
    }

    fun testReadOnlyFileDoesNotPreventOthers() {
        val a = addClass("A", "int a;")
        addClass("B", "int b;")
        val aData = addClass("AData", "int old;")
        WriteAction.runAndWait<RuntimeException> { aData.isWritable = false }
        try {
            runUpdate(projectScope(project))
        } finally {
            WriteAction.runAndWait<RuntimeException> { aData.isWritable = true }
        }
        assertEquals("class BData { int b; }", contentOf(a, "BData"))
        assertEquals("class AData { int old; }", contentOf(a, "AData"))
        assertTrue(m_notifications.any { it.contains("Error updating 1 ") })
    }

    fun testUserIsAskedOnceForReadOnlyFiles() {
        val a = addClass("A", "int a;")
        ('B'..'M').forEach { addClass("$it", "int i;") }
        val readOnlyFiles = listOf(addClass("AData", "int old;"), addClass("MData", "int old;"))
        val requests = ArrayList<Set<VirtualFile>>()
        project.replaceService(ReadonlyStatusHandler::class.java, object : ReadonlyStatusHandler() {
            override fun ensureFilesWritable(files: Collection<VirtualFile>): OperationStatus {
                val declined = files.filter { it in readOnlyFiles }
                if (declined.isNotEmpty()) requests.add(declined.toSet())
                return object : OperationStatus() {
                    override fun getReadonlyFiles() = declined.toTypedArray()
                    override fun hasReadonlyFiles() = declined.isNotEmpty()
                    override fun getReadonlyFilesMessage() = ""
                }
            }
        }, testRootDisposable)
        runUpdate(projectScope(project))
        assertEquals(listOf(readOnlyFiles.toSet()), requests)
        assertEquals("class AData { int old; }", contentOf(a, "AData"))
        ('B'..'L').forEach { assertEquals("class ${it}Data { int i; }", contentOf(a, "${it}Data")) }
        assertTrue(m_notifications.any { it.contains("Error updating 2 ") })
    }

    fun testDifferentContentForSameFileIsReported() {
        val a = addClass("A", "Target t;")
        addClass("B", "Target t;")
        val factory = TestingFactory { type, env -> env.writeResource("class Target { int from$type; } // A B", pathOf(a, "Target"), null) }
        val assertReported: (SearchScope) -> Unit = { scope ->
            m_notifications.clear()
            runUpdate(scope, factory)
            assertEquals(m_notifications.toString(), 1, m_notifications.size)
            val message = m_notifications.first()
            assertTrue(message, message.contains("Target.java") && message.contains("A, B"))
        }
        assertReported(projectScope(project)) // new file
        assertReported(projectScope(project)) // existing file

        edit(a.parent.findChild("Target.java")!!, "class Target { int fromB; } // A B")
        assertReported(fileScope(project, a)) // only one of the classes
        assertEquals("class Target { int fromA; } // A B", contentOf(a, "Target")) // of the saved class
    }

    fun testDifferentContentIsWrittenAfterConflict() {
        val a = addClass("A", "int a;")
        addClass("B", "int b;")
        val target = myFixture.addFileToProject("Target.java", "class Target { }").virtualFile
        val count = AtomicInteger()
        runUpdate(projectScope(project), TestingFactory { type, env ->
            env.writeResource("class Target { int from$type; }", target.toNioPath(), null)
            if (count.incrementAndGet() == 1) ApplicationManager.getApplication().invokeAndWait { edit(target, "class Target { int user; }") }
        })
        val content = contentOf(a, "Target")
        assertTrue(content, content.contains("int fromA;") || content.contains("int fromB;"))
        assertEquals(m_notifications.toString(), 1, m_notifications.size)
        assertTrue(m_notifications.first(), m_notifications.first().contains("A, B"))
    }

    fun testSameContentForSameFileIsNotReported() {
        val a = addClass("A", "int a;")
        addClass("B", "int b;")
        runUpdate(projectScope(project), TestingFactory { _, env -> env.writeResource("class Target { }", pathOf(a, "Target"), null) })
        assertEquals("class Target { }", contentOf(a, "Target"))
        assertTrue(m_notifications.isEmpty())
    }

    fun testTemporaryDifferentContentIsNotReported() {
        val a = addClass("A", "int a;")
        addClass("B", "int b;")
        val count = AtomicInteger()
        runUpdate(projectScope(project), TestingFactory { _, env ->
            val content = if (count.incrementAndGet() == 1) "old" else "current"
            env.writeResource("class Target { int $content; }", pathOf(a, "Target"), null)
        })
        assertEquals("class Target { int current; }", contentOf(a, "Target"))
        assertTrue(m_notifications.isEmpty())
    }

    fun testFileAsSource() {
        val a = myFixture.addFileToProject("a.txt", "a").virtualFile
        val b = myFixture.addFileToProject("b.txt", "b").virtualFile
        val factory = object : DerivedResourceHandlerFactory {
            override fun createHandlersFor(scope: SearchScope, project: Project, indicator: ProgressIndicator) =
                sequenceOf(a, a, b) // the same source twice
                    .filter { scope.contains(it) }
                    .map { FileHandler(it) }
        }
        runUpdate(projectScope(project), factory)
        // a fails and is repeated, b is deleted and therefore not repeated
        assertEquals(mapOf("a.txt" to 3, "b.txt" to 1), m_executed.groupingBy { it }.eachCount())
    }

    /**
     * Each file "x.txt" contains the name of another file. "x.out" contains the names of all files reached.
     */
    fun testCustomDependentSourceSearch() {
        val files = mapOf("a" to "", "b" to "a", "c" to "b", "d" to "").map { (name, content) -> myFixture.addFileToProject("$name.txt", content).virtualFile }
        val searches = AtomicInteger()
        val factory = PathFactory(files, searches)
        runUpdate(fileScope(project, files[0]), factory)
        assertEquals(listOf("a", "b", "c"), m_executed.toList())
        assertEquals("c b a", Files.readString(files[0].parent.toNioPath().resolve("c.out")))
        assertEquals(3, searches.get())

        // nothing changed
        m_executed.clear()
        runUpdate(fileScope(project, files[0]), factory)
        assertEquals(listOf("a"), m_executed.toList())
        assertEquals(3, searches.get())

        // the search is executed once per round for all factories using it
        Files.list(files[0].parent.toNioPath()).use { paths -> paths.filter { it.toString().endsWith(".out") }.forEach { Files.delete(it) } }
        files[0].parent.refresh(false, true)
        searches.set(0)
        runUpdate(fileScope(project, files[0]), factory, object : DerivedResourceHandlerFactory by factory {})
        assertEquals(3, searches.get())
    }

    private inner class PathFactory(private val m_files: List<VirtualFile>, private val m_searches: AtomicInteger) : DerivedResourceHandlerFactory {

        override val dependentSourceSearch = object : DependentSourceSearch {
            override fun search(changedFiles: Map<Path, Collection<IDerivedResourceHandler>>, project: Project, indicator: ProgressIndicator): Map<VirtualFile, Set<Path>> {
                m_searches.incrementAndGet()
                val pathByName = changedFiles.keys.associateBy { it.fileName.toString().removeSuffix(".out") }
                return m_files
                    .mapNotNull { file -> pathByName[Files.readString(file.toNioPath())]?.let { file to setOf(it) } }
                    .toMap()
            }
        }

        override fun createHandlersFor(scope: SearchScope, project: Project, indicator: ProgressIndicator) = m_files.asSequence()
            .filter { scope.contains(it) }
            .map { PathHandler(it) }
    }

    private inner class PathHandler(private val m_file: VirtualFile) : IDerivedResourceHandler {
        override fun source(): Optional<Any> = Optional.of(FileDerivedResourceSource(m_file, module))

        override fun apply(env: IEnvironment, progress: IProgress): Collection<IFuture<*>> {
            val name = m_file.nameWithoutExtension
            m_executed.add(name)
            val dir = m_file.parent.toNioPath()
            val used = dir.resolve("${Files.readString(m_file.toNioPath())}.out")
            val content = if (Files.exists(used)) "$name ${Files.readString(used)}" else name
            return listOf(env.writeResourceAsync(content, dir.resolve("$name.out"), progress))
        }
    }

    private inner class FileHandler(private val m_file: VirtualFile) : IDerivedResourceHandler {
        override fun source(): Optional<Any> = Optional.of(FileDerivedResourceSource(m_file, module))

        override fun apply(env: IEnvironment, progress: IProgress): Collection<IFuture<*>> {
            m_executed.add(m_file.name)
            if (m_file.name == "b.txt") {
                ApplicationManager.getApplication().invokeAndWait { WriteAction.run<IOException> { m_file.delete(this) } }
            }
            throw IllegalStateException("test exception")
        }
    }

    fun testCompletionHandlerIsExecutedAtTheEndUntilNothingChanges() {
        val a = addClass("A", "int a;")
        addClass("B", "int b;")
        val completion = IDerivedResourceHandler { env, _ ->
            m_executed.add("completion")
            assertTrue(Files.exists(pathOf(a, "AData")) && Files.exists(pathOf(a, "BData")))
            env.writeResource("class Schema { }", pathOf(a, "Schema"), null)
            emptyList()
        }
        runUpdate(projectScope(project), TestingFactory(completion) { type, env -> createData(type, env) })
        assertEquals(listOf("completion", "completion"), m_executed.toList().takeLast(2))
        assertEquals(2, m_executed.count { it == "completion" })
        assertEquals("class Schema { }", contentOf(a, "Schema"))
    }

    fun testCompletionHandlerIsInformedOnceAfterFailure() {
        addClass("A", "int a;")
        val completion = TestingCompletionHandler { throw IllegalStateException("test exception") }
        runUpdate(projectScope(project), TestingFactory(completion) { type, env -> createData(type, env) })
        assertEquals(listOf("completion", "completion", "completion", "completed"), m_executed.toList().takeLast(4))
        assertEquals(1, m_executed.count { it == "completed" })
    }

    fun testCompletionHandlerIsNotInformedIfCanceled() {
        addClass("A", "int a;")
        val completion = TestingCompletionHandler { m_indicator.cancel() }
        assertThrows(ProcessCanceledException::class.java) {
            runUpdate(projectScope(project), TestingFactory(completion) { type, env -> createData(type, env) })
        }
        assertFalse("completed" in m_executed)
    }

    private fun createData(type: String, env: IEnvironment) {
        m_executed.add(type)
        val body = computeInReadAction(project) {
            val psi = JavaPsiFacade.getInstance(project).findClass(type, projectScope(project))!!
            psi.text.substring(psi.text.indexOf('{'))
        }
        env.writeResource("class ${type}Data $body", pathOf(sourceFile(type), "${type}Data"), null)
    }

    private inner class TestingCompletionHandler(private val m_task: () -> Unit) : IDerivedResourceHandler {
        override fun apply(env: IEnvironment, progress: IProgress): Collection<IFuture<*>> {
            m_executed.add("completion")
            m_task()
            return emptyList()
        }

        override fun updateCompleted() {
            m_executed.add("completed")
        }
    }

    private fun sourceFile(type: String) = computeInReadAction(project) {
        JavaPsiFacade.getInstance(project).findClass(type, projectScope(project))!!.containingFile.virtualFile
    }

    private fun addClass(name: String, body: String): VirtualFile = myFixture.addFileToProject("$name.java", "class $name { $body }").virtualFile

    private fun pathOf(sibling: VirtualFile, type: String): Path = sibling.parent.toNioPath().resolve("$type.java")

    private fun contentOf(sibling: VirtualFile, type: String) = Files.readString(pathOf(sibling, type)).trim()

    private fun edit(file: VirtualFile, content: String) = WriteAction.run<RuntimeException> {
        @Suppress("UsePropertyAccessSyntax")
        FileDocumentManager.getInstance().getDocument(file)!!.setText(content)
    }

    private fun runUpdate(scope: SearchScope, beforeWrite: (String, IEnvironment) -> Unit) = runUpdate(scope, TestingFactory { type, env ->
        beforeWrite(type, env)
        createData(type, env)
    })

    private fun runUpdate(scope: SearchScope, vararg factories: DerivedResourceHandlerFactory = arrayOf(TestingFactory { type, env -> createData(type, env) })) {
        FileDocumentManager.getInstance().saveAllDocuments()
        LoggedErrorProcessor.executeWith<RuntimeException>(object : LoggedErrorProcessor() {
            override fun processError(category: String, message: String, details: Array<out String>, t: Throwable?): Set<Action> = Action.NONE
            override fun processWarn(category: String, message: String, t: Throwable?) = false
        }) {
            var error: Throwable? = null
            val future = ApplicationManager.getApplication().executeOnPooledThread {
                try {
                    ProgressManager.getInstance().runProcess({
                        DerivedResourceUpdate(project, "Test", factories.toList(), m_indicator.toScoutProgress(), m_filesBeingWritten).run(scope)
                    }, m_indicator)
                } catch (e: Throwable) {
                    error = e
                }
            }
            PlatformTestUtil.waitForFuture(future, 60_000)
            PlatformTestUtil.dispatchAllInvocationEventsInIdeEventQueue() // deliver notifications
            error?.let { throw it }
        }
    }

    /**
     * Creates handlers for all classes whose name consists of one letter or is "Sub" or "Item" with a number.
     */
    private class TestingFactory(
        private val m_completion: IDerivedResourceHandler? = null,
        private val m_futures: Collection<IFuture<*>> = emptyList(),
        private val m_task: (String, IEnvironment) -> Unit
    ) : DerivedResourceHandlerFactory {

        override val dependentSourceSearch: DependentSourceSearch get() = JavaDependentSourceSearch

        override fun createHandlersFor(scope: SearchScope, project: Project, indicator: ProgressIndicator): Sequence<IDerivedResourceHandler> =
            computeInReadAction(project) {
                FileTypeIndex.getFiles(JavaFileType.INSTANCE, scope as GlobalSearchScope)
                    .mapNotNull { PsiManager.getInstance(project).findFile(it) as? PsiJavaFile }
                    .flatMap { it.classes.asList() }
                    .filter { it.name!!.matches(Regex(".|Sub|Item\\d+")) }
                    .map { TestingHandler(it, m_completion, m_futures, m_task) }
            }.asSequence()
    }

    private class TestingHandler(
        type: PsiClass,
        private val m_completion: IDerivedResourceHandler?,
        private val m_futures: Collection<IFuture<*>>,
        private val m_task: (String, IEnvironment) -> Unit
    ) : AbstractDerivedResourceHandler(DerivedResourceInputWithIdea(type)) {

        private val m_name = type.name!!

        override fun execute(env: IEnvironment, progress: IProgress?): Collection<IFuture<*>> {
            m_task(m_name, env)
            return m_futures
        }

        override fun completionHandler(): Optional<IDerivedResourceHandler> = Optional.ofNullable(m_completion)

        override fun toString() = m_name
    }
}
