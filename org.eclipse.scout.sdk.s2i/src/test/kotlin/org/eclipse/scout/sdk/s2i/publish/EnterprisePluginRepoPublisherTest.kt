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
package org.eclipse.scout.sdk.s2i.publish

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.nio.file.Path

class EnterprisePluginRepoPublisherTest {

    @Test
    fun testIsOldBlockMapFile() {
        assertOldBlockMapFile(true, "my.plugin-1.0.zip.blockmap.zip")
        assertOldBlockMapFile(true, "my.plugin-1.0.zip.hash.json")
        assertOldBlockMapFile(true, "my.plugin.zip.hash.json")
        assertOldBlockMapFile(false, "my.plugin-2.0.zip.blockmap.zip")
        assertOldBlockMapFile(false, "my.plugin-1.0.zip")
        assertOldBlockMapFile(false, "my.plugin.other-1.0.zip.hash.json")
        assertOldBlockMapFile(false, "my.plugin-other-1.0.zip.hash.json")
    }

    private fun assertOldBlockMapFile(expected: Boolean, fileName: String) {
        val publisher = EnterprisePluginRepoPublisher(Path.of("my.plugin-2.0.zip"), Path.of("repo"), null)
        assertEquals(expected, publisher.isOldBlockMapFile(Path.of(fileName), "my.plugin-2.0.zip", "my.plugin"), fileName)
    }
}
