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
package org.eclipse.scout.sdk.s2i.widgetmap

import com.intellij.lang.javascript.DialectDetector
import com.intellij.lang.javascript.psi.JSFile
import com.intellij.lang.javascript.psi.JSFunction
import com.intellij.lang.javascript.psi.ecmal4.JSClass
import com.intellij.openapi.module.Module
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiManager
import com.intellij.psi.util.PsiTreeUtil
import org.eclipse.scout.sdk.core.log.SdkLog
import org.eclipse.scout.sdk.core.s.derived.IDerivedResourceHandler
import org.eclipse.scout.sdk.core.s.environment.IEnvironment
import org.eclipse.scout.sdk.core.s.environment.IFuture
import org.eclipse.scout.sdk.core.s.environment.IProgress
import org.eclipse.scout.sdk.core.s.model.js.ScoutJsCoreConstants.MODEL_FILE_SUFFIX
import org.eclipse.scout.sdk.core.s.widgetmap.WidgetMapCreateOperation
import org.eclipse.scout.sdk.core.typescript.IWebConstants
import org.eclipse.scout.sdk.core.typescript.model.spi.ES6ClassSpi
import org.eclipse.scout.sdk.core.typescript.model.spi.FunctionSpi
import org.eclipse.scout.sdk.s2i.derived.DerivedResourceEnvironment
import org.eclipse.scout.sdk.s2i.derived.FileDerivedResourceSource
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment.Factory.computeInReadAction
import org.eclipse.scout.sdk.s2i.model.js.JsModelManager
import org.eclipse.scout.sdk.s2i.model.typescript.IdeaNodeModule
import org.eclipse.scout.sdk.s2i.resolveLocalPath
import java.util.*

/**
 * Updates the WidgetMaps of a model and their declarations in the class owning the model.
 *
 * @param sourceFile The file containing the model.
 * @param m_preserveCode See [WidgetMapSourceEditor].
 */
internal class WidgetMapUpdateHandler(val sourceFile: VirtualFile, private val m_module: Module, private val m_project: Project, private val m_preserveCode: Boolean = false) : IDerivedResourceHandler {

    /**
     * The class owning the model and the generated types added or removed by the latest execution. Is empty if other WidgetMaps are not affected by it.
     */
    @Volatile
    var changedNames: Set<String> = emptySet()
        private set

    @Volatile
    private var m_isRepeated = false

    override fun source(): Optional<Any> = Optional.of(FileDerivedResourceSource(sourceFile, m_module))

    override fun apply(env: IEnvironment, progress: IProgress?): Collection<IFuture<*>> {
        if (m_isRepeated) JsModelManager.getOrCreateNodeModuleAfterBufferedEvents(m_module) // the previous execution might have used an outdated model
        m_isRepeated = true
        computeInReadAction(m_project) { nodeModule()?.elementsByPsi() } // own read action so that it is not repeated if the update is interrupted
        val changes = computeInReadAction(m_project) { createChanges() }
        changes.forEach { (env as DerivedResourceEnvironment).requireContent(it.file, it.oldContent) }
        return changes.map { env.writeResourceAsync(it.newContent, it.file, progress) }
    }

    /**
     * @return The files with a new content. Is empty if the WidgetMaps are up to date.
     */
    fun createChanges(): List<WidgetMapSourceEditor.Change> {
        changedNames = emptySet()
        val editor = createEditor() ?: return emptyList()
        val changes = editor.createChanges()
        changedNames = editor.changedNames()
        return changes
    }

    private fun createEditor(): WidgetMapSourceEditor? {
        val nodeModule = nodeModule() ?: return null
        val model = findJsFile(sourceFile)?.takeIf { DialectDetector.isTypeScript(it) } ?: return null
        val modelFunctionPsi = PsiTreeUtil.findChildOfType(model, JSFunction::class.java) ?: return null
        val modelFunction = nodeModule.elementsByPsi()[modelFunctionPsi] as? FunctionSpi ?: return null
        val objectLiteral = modelFunction.resultingObjectLiteral().orElse(null) ?: return null
        SdkLog.debug("Updating WidgetMaps for model '{}'.", sourceFile.resolveLocalPath())

        val modelOwnerPsi = findModelOwner()
        if (modelOwnerPsi == null) {
            SdkLog.info("Could not find a model owner for model '{}'. No declarations will be updated.", sourceFile.resolveLocalPath())
        }
        val modelOwner = modelOwnerPsi?.let { nodeModule.elementsByPsi()[it] as? ES6ClassSpi }
        val operation = WidgetMapCreateOperation()
        operation.setLiteral(objectLiteral.api())
        operation.setMainWidget(modelOwner?.api())
        operation.execute()
        return WidgetMapSourceEditor(operation, modelFunctionPsi, modelOwnerPsi, m_preserveCode)
    }

    private fun nodeModule() = m_module.takeIf { !it.isDisposed && sourceFile.isValid }
        ?.let { JsModelManager.getOrCreateNodeModule(it)?.spi() as? IdeaNodeModule }

    /**
     * @return The class owning the model by name convention.
     */
    private fun findModelOwner(): JSClass? {
        if (!sourceFile.name.endsWith(MODEL_FILE_SUFFIX)) return null
        val ownerName = sourceFile.name.removeSuffix(MODEL_FILE_SUFFIX)
        return sequenceOf(IWebConstants.TS_FILE_SUFFIX, IWebConstants.JS_FILE_SUFFIX)
            .mapNotNull { sourceFile.parent.findChild(ownerName + it) }
            .firstOrNull { it.isValid }
            ?.let { findJsFile(it) }
            ?.let { PsiTreeUtil.findChildrenOfType(it, JSClass::class.java) }
            ?.filter { it.name != null && !it.isInterface } // object types are classes without name
            ?.let { classes -> classes.firstOrNull { it.name == ownerName } ?: classes.firstOrNull() }
    }

    private fun findJsFile(file: VirtualFile) = PsiManager.getInstance(m_project).findFile(file) as? JSFile

    override fun toString(): String = sourceFile.name
}
