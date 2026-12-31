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

import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.project.IndexNotReadyException
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import org.eclipse.scout.sdk.core.log.LogMessage
import org.eclipse.scout.sdk.core.log.SdkLog
import org.eclipse.scout.sdk.core.util.SdkException
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock
import java.lang.reflect.InvocationTargetException
import java.util.Optional
import java.util.concurrent.CancellationException
import java.util.logging.Level

class IdeaLoggerTest : BasePlatformTestCase() {

    fun testNotificationIsNoHtml() {
        val contents = recordNotifications(testRootDisposable)
        val message = mock(LogMessage::class.java)
        `when`(message.severity()).thenReturn(Level.WARNING)
        `when`(message.text()).thenReturn("<a href=\"x\">link</a>\nnext\r\nlast")
        `when`(message.firstThrowable()).thenReturn(Optional.empty())
        `when`(message.throwableList()).thenReturn(emptyList())
        IdeaLogger().println(message)
        PlatformTestUtil.dispatchAllInvocationEventsInIdeEventQueue()
        assertEquals(listOf("&#60;a href=&#34;x&#34;&#62;link&#60;&#47;a&#62;<br>next<br>last"), contents.toList())
    }

    fun testControlFlowIsRethrown() {
        useIdeaLogger(testRootDisposable)
        listOf(ProcessCanceledException(), ProcessCanceledException(RuntimeException()), CancellationException(), IndexNotReadyException.create()).forEach {
            assertSame(it, runCatching { SdkLog.warning("direct", it) }.exceptionOrNull())
            assertSame(it, runCatching { SdkLog.warning("wrapped", SdkException(InvocationTargetException(it))) }.exceptionOrNull())
        }
    }
}
