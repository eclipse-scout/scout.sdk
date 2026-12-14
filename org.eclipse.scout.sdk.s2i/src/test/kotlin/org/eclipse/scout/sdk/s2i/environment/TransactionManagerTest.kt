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

import com.intellij.testFramework.fixtures.BasePlatformTestCase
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

    private class TestingMember(val file: Path, val replaces: Boolean = true) : TransactionMember {
        override fun file() = file

        override fun commit(progress: IdeaProgress) = true

        override fun replaces(member: TransactionMember) = replaces
    }
}
