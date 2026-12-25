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

import com.intellij.testFramework.IndexingTestUtil
import org.eclipse.scout.sdk.core.java.model.api.IType
import org.eclipse.scout.sdk.core.s.environment.IEnvironment
import org.eclipse.scout.sdk.core.s.environment.IProgress
import org.eclipse.scout.sdk.core.s.nls.ITranslationStore
import org.eclipse.scout.sdk.core.s.nls.ITranslationStoreSupplier
import org.eclipse.scout.sdk.core.s.nls.Translations
import org.eclipse.scout.sdk.core.s.nls.Translations.DependencyScope
import org.eclipse.scout.sdk.s2i.AbstractTestCaseWithRunningClasspathModule
import org.eclipse.scout.sdk.s2i.nls.TranslationManagerLoader.createManager
import java.nio.file.Path
import java.util.*
import java.util.stream.Stream

class TranslationManagerLoaderTest : AbstractTestCaseWithRunningClasspathModule() {

    private val m_supplier = FailingStoreSupplier()

    override fun setUp() {
        super.setUp()
        IndexingTestUtil.waitUntilIndexesAreReady(project)
        Translations.registerStoreSupplier(m_supplier)
    }

    override fun tearDown() {
        try {
            Translations.removeStoreSupplier(m_supplier)
        } finally {
            super.tearDown()
        }
    }

    fun testFailedComputationIsNotCached() {
        m_supplier.error = IllegalStateException("expected by test")
        for (useCache in listOf(true, false)) {
            assertNull(createManager(module, DependencyScope.JAVA, useCache))
        }
        assertSuccessfulResultIsCached()
    }

    private fun assertSuccessfulResultIsCached() {
        assertEquals(2, m_supplier.calls)
        m_supplier.error = null
        createManager(module, DependencyScope.JAVA, true)
        assertEquals(3, m_supplier.calls)
        createManager(module, DependencyScope.JAVA, true)
        assertEquals(3, m_supplier.calls)
    }

    private class FailingStoreSupplier : ITranslationStoreSupplier {
        var calls = 0
        var error: RuntimeException? = null

        override fun visibleStoresForJavaModule(modulePath: Path, env: IEnvironment, progress: IProgress): Stream<ITranslationStore> {
            calls++
            error?.let { throw it }
            return Stream.empty()
        }

        override fun visibleTextContributorsForJavaModule(modulePath: Path, env: IEnvironment, progress: IProgress): Stream<IType> = Stream.empty()

        override fun createStoreForService(textService: IType, progress: IProgress): Optional<ITranslationStore> = Optional.empty()
    }
}
