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
package org.eclipse.scout.sdk.s2i

import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.testFramework.IndexingTestUtil
import com.intellij.testFramework.fixtures.JavaCodeInsightTestFixture
import java.nio.file.Path

/**
 * Applies changes done outside the IDE to the virtual file system and waits until they are indexed.
 */
fun refreshTempDir(fixture: JavaCodeInsightTestFixture) {
    val root = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(Path.of(fixture.tempDirPath)) ?: throw AssertionError("Temp dir not found")
    VfsUtil.markDirtyAndRefresh(false, true, true, root)
    IndexingTestUtil.waitUntilIndexesAreReady(fixture.project)
}
