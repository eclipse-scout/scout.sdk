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

import com.intellij.openapi.vfs.newvfs.ManagingFS
import com.intellij.testFramework.IndexingTestUtil
import com.intellij.testFramework.PlatformTestUtil
import org.eclipse.scout.sdk.core.s.nls.Translations
import org.eclipse.scout.sdk.core.s.nls.Translations.DependencyScope
import org.eclipse.scout.sdk.core.s.nls.manager.TranslationManager
import org.eclipse.scout.sdk.s2i.AbstractTestCaseWithRunningClasspathModule
import java.nio.file.Files
import java.nio.file.Path

abstract class AbstractTranslationFileTest : AbstractTestCaseWithRunningClasspathModule() {

    private val m_supplier = IdeaTranslationStoreSupplier()

    override fun setUp() {
        super.setUp()
        Translations.registerStoreSupplier(m_supplier)
    }

    override fun tearDown() {
        try {
            Translations.removeStoreSupplier(m_supplier)
        } finally {
            super.tearDown()
        }
    }

    protected fun createTranslations(content: String) {
        myFixture.addFileToProject("texts/Texts.properties", content)
        myFixture.addClass(
            """
            package texts;
            public class MyTextProviderService extends org.eclipse.scout.rt.platform.text.AbstractDynamicNlsTextProviderService {
              @Override
              public String getDynamicNlsBaseName() {
                return "texts.Texts";
              }
            }
            """.trimIndent()
        )
        IndexingTestUtil.waitUntilIndexesAreReady(project)
    }

    protected fun createManager(): TranslationManager = TranslationManagerLoader.createManager(module, DependencyScope.ALL)!!

    protected fun storedKeys(): Set<String> {
        ManagingFS.getInstance().flushPendingUpdates() // the virtual file system writes to the disk with a delay
        return Files.readAllLines(Path.of(myFixture.tempDirPath, "texts/Texts.properties"))
            .filter { it.contains('=') }
            .map { it.substringBefore('=') }
            .toSet()
    }

    protected fun waitForStoredKeys(vararg keys: String) =
        PlatformTestUtil.waitWithEventsDispatching("Translations not saved", { storedKeys() == keys.toSet() }, 20)
}
