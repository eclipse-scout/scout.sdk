/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.classid

import com.intellij.openapi.project.Project
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock

class ClassIdCacheImplementorTest {

    @Test
    fun testUsageByClassId() {
        val cache = createCache(
            mapOf(
                "A.java" to mapOf("a" to "1", "b" to "2", "c" to "3"),
                "B.java" to mapOf("d" to "4", "e" to "2", "f" to "5")
            )
        )
        val usage = cache.usageByClassId()
        assertEquals(5, usage.size)
        assertEquals(listOf(ClassIdCache.ClassIdOccurrence("A.java", "a", "1")), usage["1"])
        assertEquals(setOf("b", "e"), usage.getValue("2").map { it.fqn }.toSet())
        assertEquals(listOf(ClassIdCache.ClassIdOccurrence("A.java", "c", "3")), usage["3"])
        assertEquals(listOf(ClassIdCache.ClassIdOccurrence("B.java", "d", "4")), usage["4"])

        assertEquals(1, cache.duplicates().size)
        assertEquals(1, cache.duplicates("A.java").size)
    }

    @Test
    fun testWithSameFqn() {
        val cache = createCache(
            mapOf(
                "A.java" to mapOf("a" to "1"),
                "B.java" to mapOf("a" to "1", "b" to "2", "c" to "3")
            )
        )
        val usage = cache.usageByClassId()
        assertEquals(3, usage.size)
        assertEquals(2, usage.getValue("1").size)

        val duplicates = cache.duplicates("A.java")
        assertEquals(1, duplicates.size)
        val occurrences = duplicates.getValue("1")
        assertEquals(listOf("a", "a"), occurrences.map { it.fqn })
        assertEquals(setOf("A.java", "B.java"), occurrences.map { it.path }.toSet())
    }

    @Test
    fun testRemoveFromCache() {
        val cache = createCache(
            mapOf(
                "/src/a/A.java" to mapOf("a" to "1"),
                "/src/a/b/B.java" to mapOf("b" to "2"),
                "/src/ab/C.java" to mapOf("c" to "3"),
                "/src/d/D.java" to mapOf("d" to "1")
            )
        )
        assertEquals(setOf("1"), cache.duplicates().keys)
        assertEquals(setOf("1"), cache.duplicates("/src/d/D.java").keys)
        assertEquals(0, cache.duplicates("/src/ab/C.java").size)
        cache.removeFromCache(listOf("/src/d"))
        assertEquals(0, cache.duplicates().size)
        cache.removeFromCache(listOf("/src/a"))
        assertEquals(setOf("/src/ab/C.java"), cache.fileCache().keys.toSet())
        cache.removeFromCache(listOf("/src/ab/C.java"))
        assertEquals(0, cache.fileCache().size)
    }

    private fun createCache(initialMap: Map<String /* file name */, Map<String /* fqn */, String /* classid */>>): ClassIdCacheImplementor {
        val cache = ClassIdCacheImplementor(mock(Project::class.java))
        initialMap.forEach { cache.fileCache()[it.key] = it.value.toMutableMap() }
        return cache
    }
}
