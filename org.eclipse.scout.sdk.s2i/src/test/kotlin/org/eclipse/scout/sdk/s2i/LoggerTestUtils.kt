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

import com.intellij.notification.Notification
import com.intellij.notification.Notifications
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.util.Disposer
import org.eclipse.scout.sdk.core.log.SdkConsole
import java.util.*
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * @return The contents of all notifications shown until the [parent] is disposed. New ones are added automatically.
 */
fun recordNotifications(parent: Disposable): Queue<String> {
    val contents = ConcurrentLinkedQueue<String>()
    ApplicationManager.getApplication().messageBus.connect(parent).subscribe(Notifications.TOPIC, object : Notifications {
        override fun notify(notification: Notification) {
            contents.add(notification.content)
        }
    })
    return contents
}

/**
 * Writes the messages of the SDK to the [IdeaLogger] until the [parent] is disposed.
 */
fun useIdeaLogger(parent: Disposable) {
    SdkConsole.setConsoleSpi(IdeaLogger())
    Disposer.register(parent) { SdkConsole.setConsoleSpi(null) }
}
