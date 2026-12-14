/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.settings

import org.eclipse.scout.sdk.core.s.java.apidef.ScoutApi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name

class EcjCompilerTest {

    /**
     * Ensures the available jars match the list of supported ecj versions.
     */
    @Test
    fun testCompilerJarPresent() {
        val expectedFiles = ScoutApi.allKnown()
            .map { it.ecjVersion() }
            .distinct()
            .sorted()
            .map { "ecj-$it.jar" }
            .toList()
        val actualFiles = Path.of("src/main/resources/ecj")
            .listDirectoryEntries()
            .filter { it.extension == "jar" }
            .map { it.name }
            .sorted()
        assertEquals(expectedFiles, actualFiles)
    }
}
