/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.settings

import com.intellij.openapi.options.BoundConfigurable
import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogPanel
import com.intellij.ui.dsl.builder.bindItem
import com.intellij.ui.dsl.builder.bindSelected
import com.intellij.ui.dsl.builder.panel
import org.eclipse.scout.sdk.core.s.nls.Language
import org.eclipse.scout.sdk.core.util.Strings
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import java.util.*

open class ScoutSettings(private val m_project: Project) : BoundConfigurable(DISPLAY_NAME), SearchableConfigurable {

    companion object {
        const val CONFIGURABLE_ID = "preferences.ScoutSettings"
        const val DISPLAY_NAME = "Scout"
        const val KEY_AUTO_UPDATE_DERIVED_RESOURCES = "${EclipseScoutBundle.ID}.autoUpdateDerivedResources"
        const val KEY_AUTO_CREATE_CLASS_ID = "${EclipseScoutBundle.ID}.autoCreateClassIdAnnotations"
        const val KEY_AUTO_UPDATE_IDE_SETTINGS = "${EclipseScoutBundle.ID}.autoUpdateIdeSettings"
        const val KEY_TRANSLATION_DEFAULT_LANG = "${EclipseScoutBundle.ID}.translationDefaultLanguage"
    }

    override fun getId() = CONFIGURABLE_ID

    override fun createPanel(): DialogPanel = panel {
        row {
            checkBox(message("automatically.update.generated.classes"))
                .bindSelected({ ScoutSettingsHelper.isAutoUpdateDerivedResources(m_project) }, { ScoutSettingsHelper.setAutoUpdateDerivedResources(m_project, it) })
        }
        row {
            checkBox(message("automatically.create.classid.annotation"))
                .bindSelected({ ScoutSettingsHelper.isAutoCreateClassIdAnnotations(m_project) }, { ScoutSettingsHelper.setAutoCreateClassIdAnnotations(m_project, it) })
        }
        row {
            checkBox(message("auto.update.ide.settings"))
                .bindSelected({ ScoutSettingsHelper.isAutoUpdateIdeSettings(m_project) }, { ScoutSettingsHelper.setAutoUpdateIdeSettings(m_project, it) })
        }
        row(message("translation.preview.language")) {
            comboBox(availableLanguages())
                .bindItem({ ScoutSettingsHelper.getTranslationLanguage(m_project) }, { ScoutSettingsHelper.setTranslationLanguage(m_project, it) })
        }
    }

    private fun availableLanguages() = listOf(Language.LANGUAGE_DEFAULT) + Locale.getAvailableLocales()
        .map { Language(it) }
        .filter { Strings.hasText(it.toString()) }
        .sorted()
}
