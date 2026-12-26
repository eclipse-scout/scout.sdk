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

import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.testFramework.IndexingTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.util.ui.EDT
import org.eclipse.scout.sdk.core.java.model.api.IType
import org.eclipse.scout.sdk.core.s.environment.IEnvironment
import org.eclipse.scout.sdk.core.s.environment.IProgress
import org.eclipse.scout.sdk.core.s.nls.ITranslationEntry
import org.eclipse.scout.sdk.core.s.nls.ITranslationStore
import org.eclipse.scout.sdk.core.s.nls.ITranslationStoreSupplier
import org.eclipse.scout.sdk.core.s.nls.Language
import org.eclipse.scout.sdk.core.s.nls.TextProviderService
import org.eclipse.scout.sdk.core.s.nls.Translations
import org.eclipse.scout.sdk.core.s.nls.Translations.DependencyScope
import org.eclipse.scout.sdk.s2i.AbstractTestCaseWithRunningClasspathModule
import org.eclipse.scout.sdk.s2i.nls.TranslationManagerLoader.createManager
import org.eclipse.scout.sdk.s2i.refreshTempDir
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock
import java.nio.file.Files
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

    fun testManagerCreatedWithoutCacheIsNotShared() {
        m_supplier.stores = listOf(createStoreMock())
        val notShared = createManager(module, DependencyScope.JAVA)
        val shared = createManager(module, DependencyScope.JAVA, true)
        assertNotNull(notShared)
        assertNotNull(shared)
        assertNotSame(notShared, shared)

        assertNotSame(shared, createManager(module, DependencyScope.JAVA))
        assertSame(shared, createManager(module, DependencyScope.JAVA, true))
    }

    fun testExternalChangesClearCache() {
        val dir = Files.createDirectories(Path.of(myFixture.tempDirPath, "texts"))
        val file = dir.resolve("Texts.properties")
        assertCacheClearedBy { Files.writeString(file, "key=value") }
        assertCacheClearedBy { Files.writeString(file, "key=changed value") }
        assertCacheClearedBy { Files.move(dir, dir.resolveSibling("renamed")) }
        assertCacheClearedBy { dir.resolveSibling("renamed").toFile().deleteRecursively() }
    }

    fun testModalLoaderCallsErrorHandler() {
        m_supplier.error = IllegalStateException("expected by test")
        assertEquals(listOf("error: expected by test"), callbacksOfModalLoader())
    }

    fun testModalLoaderCallsCancelHandler() {
        m_supplier.error = ProcessCanceledException()
        assertEquals(listOf("canceled"), callbacksOfModalLoader())
    }

    private fun callbacksOfModalLoader(): List<String> {
        val callbacks = ArrayList<String>()
        TranslationManagerLoader.createModalLoader(module, DependencyScope.JAVA)
            .withManagerCreatedHandler { callbacks.add("created") }
            .withErrorHandler { callbacks.add("error: ${it.message}") }
            .withCancelHandler { callbacks.add("canceled") }
            .queue()
        PlatformTestUtil.dispatchAllInvocationEventsInIdeEventQueue()
        return callbacks
    }

    fun testModalLoaderCallsHandlerInUiThread() {
        val calledInUiThread = ArrayList<Boolean>()
        TranslationManagerLoader.createModalLoader(module, DependencyScope.JAVA)
            .withManagerCreatedHandler { calledInUiThread.add(EDT.isCurrentThreadEdt()) }
            .queue()
        PlatformTestUtil.dispatchAllInvocationEventsInIdeEventQueue()
        assertEquals(listOf(true), calledInUiThread)
    }

    private fun createStoreMock(): ITranslationStore {
        val type = mock(IType::class.java)
        `when`(type.name()).thenReturn("test.TestTextProviderService")
        val service = mock(TextProviderService::class.java)
        `when`(service.type()).thenReturn(type)
        val store = mock(ITranslationStore::class.java)
        `when`(store.service()).thenReturn(service)
        `when`(store.languages()).thenAnswer { Stream.of(Language.LANGUAGE_DEFAULT) }
        `when`(store.entries()).thenAnswer { Stream.empty<ITranslationEntry>() }
        return store
    }

    private fun assertCacheClearedBy(externalChange: () -> Unit) {
        createManager(module, DependencyScope.JAVA, true)
        val callsBefore = m_supplier.calls
        createManager(module, DependencyScope.JAVA, true)
        assertEquals(callsBefore, m_supplier.calls)

        externalChange()
        refreshTempDir(myFixture)
        createManager(module, DependencyScope.JAVA, true)
        assertEquals(callsBefore + 1, m_supplier.calls)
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
        var stores: List<ITranslationStore> = emptyList()

        override fun visibleStoresForJavaModule(modulePath: Path, env: IEnvironment, progress: IProgress): Stream<ITranslationStore> {
            calls++
            error?.let { throw it }
            return stores.stream()
        }

        override fun visibleTextContributorsForJavaModule(modulePath: Path, env: IEnvironment, progress: IProgress): Stream<IType> = Stream.empty()

        override fun createStoreForService(textService: IType, progress: IProgress): Optional<ITranslationStore> = Optional.empty()
    }
}
