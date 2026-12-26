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
package org.eclipse.scout.sdk.s2i.project

import com.intellij.ide.util.projectWizard.SettingsStep
import com.intellij.ide.util.projectWizard.WizardContext
import com.intellij.openapi.projectRoots.Sdk
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import org.eclipse.scout.sdk.core.java.ecj.JreInfo
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

class ScoutModuleBuilderTest : BasePlatformTestCase() {

    private val m_runningJre = JreInfo.runningJreInfo()

    fun testJavaVersionOfModuleJdk() {
        assertEquals(m_runningJre.feature(), javaVersion(moduleJdk = runningJdk(), projectJdk = null))
    }

    fun testJavaVersionOfProjectJdk() {
        assertEquals(m_runningJre.feature(), javaVersion(moduleJdk = null, projectJdk = runningJdk()))
    }

    fun testJavaVersionWithoutJdk() {
        assertNull(javaVersion(moduleJdk = null, projectJdk = null))
    }

    private fun javaVersion(moduleJdk: Sdk?, projectJdk: Sdk?): Int? {
        val context = WizardContext(project, testRootDisposable)
        context.projectJdk = projectJdk
        val settingsStep = mock(SettingsStep::class.java)
        `when`(settingsStep.context).thenReturn(context)

        val builder = ScoutModuleBuilder()
        builder.moduleJdk = moduleJdk
        builder.modifySettingsStep(settingsStep)
        return builder.javaVersion
    }

    private fun runningJdk(): Sdk {
        val jdk = mock(Sdk::class.java)
        `when`(jdk.homePath).thenReturn(m_runningJre.jreHome().toString())
        return jdk
    }
}
