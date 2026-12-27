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

import com.intellij.openapi.progress.util.ProgressIndicatorBase
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class IdeaProgressTest {

    private val m_indicator = ProgressIndicatorBase()
    private val m_progress = IdeaProgress(m_indicator)

    private fun assertFraction(expected: Double) = assertEquals(expected, m_indicator.fraction, 0.0000001)

    @Test
    fun testProgressWithChild() {
        m_progress.init(10, "MyProgress")
        assertFraction(0.0)

        m_progress.worked(3)
        assertFraction(0.3)

        val child = m_progress.newChild(2)
        assertFraction(0.3)

        child.init(4, "Child")
        assertFraction(0.3)

        child.worked(3)
        assertFraction(0.45)

        child.setWorkRemaining(2)
        assertFraction(0.4)

        child.worked(2)
        assertFraction(0.5)

        m_progress.worked(2)
        assertFraction(0.7)

        m_progress.setWorkRemaining(1)
        assertFraction(0.9)
    }

    @Test
    fun testSetWorkRemainingRepeatedly() {
        m_progress.init(10, "test")
        m_progress.setWorkRemaining(6)
        assertFraction(0.4)
        m_progress.setWorkRemaining(6)
        assertFraction(0.4)
        m_progress.setWorkRemaining(2)
        assertFraction(0.8)
        m_progress.worked(2)
        assertFraction(1.0)
    }

    @Test
    fun testNewChildEnhancesProgress() {
        m_progress.init(10, "test")
        m_progress.newChild(2)
        assertFraction(0.0)
        m_progress.newChild(3)
        assertFraction(0.2)
        m_progress.newChild(1)
        assertFraction(0.5)
    }
}
