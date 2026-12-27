/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.model.js

import com.intellij.openapi.application.smartReadAction
import com.intellij.openapi.module.Module
import com.intellij.openapi.module.ModuleManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessModuleDir
import com.intellij.openapi.startup.ProjectActivity
import org.eclipse.scout.sdk.core.log.SdkLog
import org.eclipse.scout.sdk.core.s.model.js.ScoutJsModel
import org.eclipse.scout.sdk.core.typescript.model.api.IPackageJson

class JsModelCacheStartup : ProjectActivity {
    override suspend fun execute(project: Project) {
        // enforce service creation to ensure the psi listener is active
        project.getService(JsModelManager::class.java)
        val start = System.currentTimeMillis()
        smartReadAction(project) { modulesToPreload(project) }.forEach { module ->
            // own read action for each module: a write action only restarts the current one
            smartReadAction(project) {
                if (!module.isDisposed) JsModelManager.getOrCreateScoutJsModel(module)?.let { preloadModel(it) }
            }
        }
        SdkLog.info("Scout JS model cache preload took {}ms.", System.currentTimeMillis() - start)
    }

    private fun modulesToPreload(project: Project): List<Module> {
        val modules = ModuleManager.getInstance(project).modules
        return modules
            .filter { it.name.contains(".ui") }
            .filter { containsPackageJson(it) }
            .ifEmpty { modules.filter { containsPackageJson(it) } }
            .sortedBy { it.name }
    }

    private fun preloadModel(model: ScoutJsModel) {
        val start = System.currentTimeMillis()
        try {
            model
                .findScoutObjects()
                .withIncludeDependencies(true)
                .stream()
                .forEach { it.declaringClass().supers().stream().toList() }
        } catch (e: Throwable) {
            JsModelManager.handleJsModelLoadError(e, model.nodeModule().name())
        }
        SdkLog.info("Scout JS model cache preloaded for module '{}' took {}ms.", model.nodeModule().name(), System.currentTimeMillis() - start)
    }

    private fun containsPackageJson(module: Module): Boolean {
        val dir = module.guessModuleDir() ?: return false
        val packageJson = dir.findChild(IPackageJson.FILE_NAME) ?: return false
        return packageJson.isValid && packageJson.isInLocalFileSystem
    }
}