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
package org.eclipse.scout.sdk.s2i.jasmine

import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.execution.configurations.ConfigurationTypeBase
import com.intellij.execution.configurations.ConfigurationTypeUtil
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.NotNullLazyValue
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle

class ScoutJasmineConfigurationType : ConfigurationTypeBase(ID, EclipseScoutBundle.message("jasmine.configuration.name"), EclipseScoutBundle.message("jasmine.configuration.description"), NotNullLazyValue.createValue { ScoutJasmine.ICON }) {

    companion object {
        const val ID = "ScoutJasmine"
    }

    val factory: ConfigurationFactory get() = configurationFactories.first()

    init {
        addFactory(object : ConfigurationFactory(this) {
            override fun getId() = ID
            override fun createTemplateConfiguration(project: Project) = ScoutJasmineRunConfiguration(project, this, "")
        })
    }
}

fun scoutJasmineConfigurationType() = ConfigurationTypeUtil.findConfigurationType(ScoutJasmineConfigurationType::class.java)
