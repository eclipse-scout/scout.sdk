/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.environment

import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.testFramework.LoggedErrorProcessor
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import org.eclipse.scout.sdk.core.util.FinalValue
import org.eclipse.scout.sdk.s2i.useIdeaLogger
import org.junit.jupiter.api.Assertions
import java.util.concurrent.CancellationException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class OperationTaskTest : BasePlatformTestCase() {

    fun testOperationWithException() {
        val ex = NullPointerException()
        val t = OperationTask("Test with Exception", project) { throw ex }
        val f = t.schedule<Any>()

        Assertions.assertThrows(ex.javaClass) { f.result() } // do not use assertThrows of the super class as the API has changed in IJ 2021.1
        assertFalse(f.isCancelled)
        assertTrue(f.isDone)
        assertTrue(f.isCompletedExceptionally)

        assertSame(ex, Assertions.assertThrows(NullPointerException::class.java) { f.awaitDoneThrowingOnErrorOrCancel() })
    }

    fun testOperationCanceled() {
        val first = FinalValue<Boolean>()
        val second = FinalValue<Boolean>()
        val taskStarted = CountDownLatch(1)
        val cancelPerformed = CountDownLatch(1)

        val t = OperationTask("Cancel Test", project) {
            it.init(2, "test")
            first.set(true)
            taskStarted.countDown()
            cancelPerformed.await(1, TimeUnit.MINUTES)

            it.worked(1)
            second.set(true)
        }

        val cancelResult = AtomicBoolean()
        val canceler = Thread({
            taskStarted.await(1, TimeUnit.MINUTES)
            cancelResult.set(t.cancel())
            cancelPerformed.countDown()
        }, "cancel thread")
        canceler.start()

        val f = t.schedule<Any>()
        canceler.join(TimeUnit.MINUTES.toMillis(1))

        assertTrue(cancelResult.get())
        assertTrue(first.get())
        assertFalse(second.isSet)
        assertTrue(f.isCancelled)
        assertTrue(f.isDone)

        Assertions.assertThrows(CancellationException::class.java) { f.awaitDoneThrowingOnErrorOrCancel() }
    }

    fun testOperationCanceledBeforeStart() {
        for (hidden in listOf(true, false)) {
            val executed = AtomicBoolean()
            val t = OperationTask("Test", project) { executed.set(true) }
            assertFalse(t.cancel())
            val f = t.schedule<Unit>(hidden = hidden)
            Assertions.assertThrows(CancellationException::class.java) { f.awaitDoneThrowingOnErrorOrCancel() }
            assertFalse(executed.get())
        }
    }

    fun testOperationCanceledAfterFinish() {
        val t = OperationTask("Test", project) {}
        t.schedule<Any>().awaitDoneThrowingOnErrorOrCancel()
        val result = t.cancel()
        assertTrue(result)
    }

    fun testFailingListenerDoesNotPreventOthersIfCanceled() {
        val notified = AtomicInteger()
        val t = OperationTask("Test", project) {}
        repeat(2) {
            t.addListener(object : OperationTaskListener {
                override fun onFinished(task: OperationTask) = Unit
                override fun onCancel(task: OperationTask) = Unit
                override fun onThrowable(task: OperationTask, throwable: Throwable) {
                    notified.incrementAndGet()
                    throw IllegalStateException("expected")
                }
            })
        }
        useIdeaLogger(testRootDisposable)
        LoggedErrorProcessor.executeWith<RuntimeException>(object : LoggedErrorProcessor() {
            override fun processWarn(category: String, message: String, t: Throwable?) = false
        }) { t.onThrowable(ProcessCanceledException()) }
        assertEquals(2, notified.get())
    }
}
