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

import com.intellij.openapi.project.IndexNotReadyException
import org.eclipse.scout.sdk.core.log.SdkLog
import org.eclipse.scout.sdk.core.s.environment.IFuture
import org.eclipse.scout.sdk.core.s.environment.SdkFuture
import org.eclipse.scout.sdk.s2i.controlFlowCause
import java.util.concurrent.CompletionException

/**
 * Reports an asynchronous failure of this [IFuture] to the user. Cancellations and other control flow exceptions are ignored.
 * @param message The message to show if the future completes with an error.
 */
fun <V> IFuture<V>.reportErrors(message: String): IFuture<V> {
    whenComplete { _, error ->
        if (error == null) return@whenComplete
        when (val controlFlow = error.controlFlowCause()) {
            null -> SdkLog.error(message, (error as? CompletionException)?.cause ?: error)
            is IndexNotReadyException -> SdkLog.error("$message: {}", controlFlow.toString()) // as text because the logger rethrows the exception
        }
    }
    return this
}

class TaskFuture<V>(val task: OperationTask, resultSupplier: (() -> V)?) : SdkFuture<V>() {

    init {
        val listener = object : OperationTaskListener {
            override fun onThrowable(task: OperationTask, throwable: Throwable) {
                always()
                doCompletion(false, throwable, resultSupplier)
            }

            override fun onCancel(task: OperationTask) {
                always()
                doCompletion(true, null, resultSupplier)
            }

            override fun onFinished(task: OperationTask) {
                always()
                doCompletion(false, null, resultSupplier)
            }

            private fun always() {
                task.removeListener(this)
            }
        }
        task.addListener(listener)
    }

    override fun cancel(mayInterruptIfRunning: Boolean): Boolean {
        task.cancel()
        return super.cancel(mayInterruptIfRunning)
    }
}