/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.environment

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.vfs.ReadonlyStatusHandler
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.replaceService
import java.nio.file.Files
import java.nio.file.Path

class TransactionManagerTest : BasePlatformTestCase() {

    fun testReplacement() {
        val mgr = TransactionManager(project)

        val member0 = TestingMember(Path.of("test.java"))
        mgr.register(member0)
        assertEquals(1, mgr.size())

        mgr.register(TestingMember(Path.of("test.java"), false))
        assertEquals(2, mgr.size())

        mgr.register(TestingMember(Path.of("test2.java")))
        assertEquals(3, mgr.size())

        mgr.register(TestingMember(Path.of("test3.java")))
        assertEquals(4, mgr.size())

        val member1 = TestingMember(Path.of("test.java"))
        mgr.register(member1) // replaces the first and the second item
        assertEquals(3, mgr.size())
        val members = mgr.members()
        assertEquals(0, members.count { it === member0 })
        assertEquals(1, members.count { it === member1 })

        // member1 is stored at the location of the replaced member
        assertSame(member1, members.first())
    }

    fun testFilesAreMadeWritableOutsideWriteAction() {
        val file = Files.createTempFile("sdk", ".txt")
        try {
            val handler = TestingReadonlyStatusHandler()
            project.replaceService(ReadonlyStatusHandler::class.java, handler, testRootDisposable)
            var committed = false
            TransactionManager.callInNewTransaction(project) {
                TransactionManager.current().register(object : TransactionMember {
                    override fun file() = file

                    override fun commit(progress: IdeaProgress): Boolean {
                        committed = ApplicationManager.getApplication().isWriteAccessAllowed
                        return true
                    }
                })
            }
            assertEquals(listOf(false), handler.writeAccessOnCalls)
            assertTrue(committed)
        } finally {
            Files.delete(file)
        }
    }

    fun testCommitCondition() {
        val file = Path.of("test.java")
        for (accept in listOf(true, false)) {
            val member = TestingMember(file)
            val checkedFiles = ArrayList<Path>()
            TransactionManager.callInNewTransaction(project) {
                TransactionManager.current().addCommitCondition { checkedFiles.addAll(it); accept }
                TransactionManager.current().register(member)
            }
            assertEquals(listOf(file), checkedFiles)
            assertEquals(accept, member.committed)
        }
    }

    private class TestingReadonlyStatusHandler : ReadonlyStatusHandler() {
        val writeAccessOnCalls = ArrayList<Boolean>()

        override fun ensureFilesWritable(files: Collection<VirtualFile>): OperationStatus {
            writeAccessOnCalls.add(ApplicationManager.getApplication().isWriteAccessAllowed)
            return object : OperationStatus() {
                override fun getReadonlyFiles() = VirtualFile.EMPTY_ARRAY

                override fun hasReadonlyFiles() = false

                override fun getReadonlyFilesMessage() = ""
            }
        }
    }

    private class TestingMember(val file: Path, val replaces: Boolean = true) : TransactionMember {
        var committed = false

        override fun file() = file

        override fun commit(progress: IdeaProgress): Boolean {
            committed = true
            return true
        }

        override fun replaces(member: TransactionMember) = replaces
    }
}
