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
package org.eclipse.scout.sdk.s2i.environment

import com.intellij.notification.Notification
import com.intellij.notification.Notifications
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.ControlFlowException
import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.project.IndexNotReadyException
import com.intellij.testFramework.LoggedErrorProcessor
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import org.eclipse.scout.sdk.core.log.SdkConsole
import org.eclipse.scout.sdk.core.s.environment.SdkFuture
import org.eclipse.scout.sdk.s2i.IdeaLogger

class ReportErrorsTest : BasePlatformTestCase() {

    private val m_notifications = ArrayList<String>()

    override fun setUp() {
        super.setUp()
        SdkConsole.setConsoleSpi(IdeaLogger())
        ApplicationManager.getApplication().messageBus.connect(testRootDisposable).subscribe(Notifications.TOPIC, object : Notifications {
            override fun notify(notification: Notification) {
                m_notifications.add(notification.content)
            }
        })
    }

    override fun tearDown() {
        try {
            SdkConsole.setConsoleSpi(null)
        } finally {
            super.tearDown()
        }
    }

    fun testFailuresAreReported() {
        assertReported(RuntimeException("expected"), true)
        assertReported(IndexNotReadyException.create(), true)
    }

    fun testControlFlowIsIgnored() {
        assertReported(ProcessCanceledException(), false)
        assertReported(ControlFlowTestException(), false)
    }

    private fun assertReported(error: Throwable, expected: Boolean) {
        m_notifications.clear()
        val future = SdkFuture<String>()
        future.reportErrors("message")
        LoggedErrorProcessor.executeWith<RuntimeException>(ExpectedWarningProcessor()) { future.completeExceptionally(error) }
        assertEquals(error.toString(), if (expected) 1 else 0, m_notifications.count { it.contains("message") })
    }

    /**
     * Keeps the expected exceptions out of the test log
     */
    private class ExpectedWarningProcessor : LoggedErrorProcessor() {
        override fun processWarn(category: String, message: String, t: Throwable?) = false
    }

    private class ControlFlowTestException : RuntimeException(), ControlFlowException
}
