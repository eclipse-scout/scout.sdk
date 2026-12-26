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
package org.eclipse.scout.sdk.s2i.nls

import com.intellij.openapi.roots.LibraryOrderEntry
import com.intellij.openapi.roots.ModuleRootManager
import com.intellij.openapi.roots.ModuleRootModificationUtil
import com.intellij.testFramework.IndexingTestUtil
import org.eclipse.scout.sdk.core.s.nls.Translations.DependencyScope

class TranslationManagerCacheTest : AbstractTranslationFileTest() {

    fun testClearedIfDependenciesChange() {
        createTranslations("a=text\n")
        assertSame(cachedManager()!!, cachedManager())

        val libraries = ModuleRootManager.getInstance(module).orderEntries().librariesOnly().classes().urls.toList()
        ModuleRootModificationUtil.updateModel(module) { model ->
            model.orderEntries.filterIsInstance<LibraryOrderEntry>().forEach { model.removeOrderEntry(it) }
        }
        IndexingTestUtil.waitUntilIndexesAreReady(project)
        assertNull(cachedManager())

        ModuleRootModificationUtil.addModuleLibrary(module, "scout", libraries, emptyList())
        IndexingTestUtil.waitUntilIndexesAreReady(project)
        assertTrue(cachedManager()!!.containsKey("a"))
    }

    private fun cachedManager() = TranslationManagerLoader.createManager(module, DependencyScope.JAVA, true)
}
