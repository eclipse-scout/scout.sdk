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
package org.eclipse.scout.sdk.s2i.classid

import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.IndexingTestUtil
import com.intellij.testFramework.PlatformTestUtil
import org.eclipse.scout.sdk.s2i.AbstractTestCaseWithRunningClasspathModule
import org.eclipse.scout.sdk.s2i.refreshTempDir
import java.nio.file.Files
import java.nio.file.Path

class ClassIdCacheExternalChangeTest : AbstractTestCaseWithRunningClasspathModule() {

    private lateinit var m_cache: ClassIdCacheImplementor

    override fun setUp() {
        super.setUp()
        IndexingTestUtil.waitUntilIndexesAreReady(project)
        m_cache = ClassIdCacheImplementor(project, 100)
        m_cache.setup()
        assertTrue(m_cache.isCacheReady())
    }

    override fun tearDown() {
        try {
            Disposer.dispose(m_cache)
        } finally {
            super.tearDown()
        }
    }

    fun testExternalChanges() {
        val dir = Files.createDirectories(Path.of(myFixture.tempDirPath, "pck", "inner"))
        writeClass(dir, "First", "1")
        writeClass(dir, "Second", "1")
        refreshTempDir(myFixture)
        waitFor("new files") { typesWithClassId("1") == setOf("pck.inner.First", "pck.inner.Second") }

        writeClass(dir, "Second", "changed")
        refreshTempDir(myFixture)
        waitFor("changed file") { typesWithClassId("1") == setOf("pck.inner.First") && typesWithClassId("changed") == setOf("pck.inner.Second") }

        Files.move(dir, dir.resolveSibling("renamed"))
        refreshTempDir(myFixture)
        waitFor("renamed directory") { m_cache.fileCache().keys.count { it.contains("/pck/renamed/") } == 2 && m_cache.fileCache().keys.none { it.contains("/pck/inner/") } }

        dir.resolveSibling("renamed").toFile().deleteRecursively()
        refreshTempDir(myFixture)
        waitFor("deleted directory") { m_cache.fileCache().keys.none { it.contains("/pck/") } }
    }

    private fun typesWithClassId(classId: String) = m_cache.usageByClassId()[classId].orEmpty().map { it.fqn }.toSet()

    private fun waitFor(message: String, condition: () -> Boolean) = PlatformTestUtil.waitWithEventsDispatching("Class ID cache not updated: $message", condition, 20)

    private fun writeClass(dir: Path, name: String, classId: String) =
        Files.writeString(dir.resolve("$name.java"), "package pck.inner;\n@org.eclipse.scout.rt.platform.classid.ClassId(\"$classId\")\npublic class $name {}\n")
}
