/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.template.java

import com.intellij.application.options.CodeStyle
import com.intellij.codeInsight.completion.InsertHandler
import com.intellij.codeInsight.completion.InsertionContext
import com.intellij.codeInsight.lookup.LookupElement
import com.intellij.codeInsight.template.Template
import com.intellij.codeInsight.template.TemplateEditingAdapter
import com.intellij.codeInsight.template.TemplateManager
import com.intellij.codeInsight.template.impl.TemplateImpl
import com.intellij.codeInsight.template.impl.TemplateImplUtil
import com.intellij.codeInsight.template.impl.TemplateManagerImpl
import com.intellij.codeInsight.template.impl.TemplateState
import com.intellij.openapi.command.WriteCommandAction.writeCommandAction
import com.intellij.openapi.command.undo.UndoManager
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.module.Module
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.util.Conditions.alwaysTrue
import com.intellij.psi.*
import com.intellij.psi.codeStyle.CodeStyleSettingsManager
import com.intellij.psi.codeStyle.JavaCodeStyleManager
import com.intellij.psi.codeStyle.JavaCodeStyleSettings
import com.intellij.psi.util.InheritanceUtil.findEnclosingInstanceInScope
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.ThrowableRunnable
import org.eclipse.scout.sdk.core.java.model.api.PropertyBean
import org.eclipse.scout.sdk.core.log.SdkLog
import org.eclipse.scout.sdk.core.s.java.apidef.IScoutApi
import org.eclipse.scout.sdk.core.util.Ensure.newFail
import org.eclipse.scout.sdk.core.util.Strings
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.eclipse.scout.sdk.s2i.containingModule
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment.Factory.computeInReadAction
import org.eclipse.scout.sdk.s2i.findTypeByName
import org.eclipse.scout.sdk.s2i.isInstanceOf
import org.eclipse.scout.sdk.s2i.template.TemplateHelper

/**
 * Handler that inserts a selected [TemplateDescriptor].
 */
class TemplateInsertHandler(val templateDescriptor: TemplateDescriptor, val scoutApi: IScoutApi, val prefix: CharSequence) : InsertHandler<LookupElement> {

    private var m_insertPos: Int = -1

    override fun handleInsert(context: InsertionContext, item: LookupElement) {
        val declaringClass = item.getObject() as PsiClass
        context.laterRunnable = Runnable { insertTemplate(declaringClass, context.editor) } // modal progress must not be shown within the completion
    }

    private fun insertTemplate(declaringClass: PsiClass, editor: Editor) {
        if (editor.isDisposed || !declaringClass.isValid) return
        val containingModule = declaringClass.containingModule() ?: return
        val superClasses = findSuperClasses(containingModule) ?: return
        val engine = TemplateEngine(templateDescriptor, TemplateEngine.TemplateContext(declaringClass, containingModule, scoutApi, editor.caretModel.offset, superClasses))
        startTemplateWithTempSettings(buildTemplate(engine), editor)
    }

    /**
     * @return The super classes available for the template or null if the search was canceled by the user.
     */
    private fun findSuperClasses(module: Module): List<SmartPsiElementPointer<PsiClass>>? {
        val superClassInfo = templateDescriptor.superClassInfo() ?: return emptyList()
        val project = module.project
        var result: List<SmartPsiElementPointer<PsiClass>>? = null
        val completed = ProgressManager.getInstance().runProcessWithProgressSynchronously({
            result = computeInReadAction(project, progress = ProgressManager.getInstance().progressIndicator) {
                DescendantAbstractClassesExpression.findDescendants(module, superClassInfo.baseFqn, superClassInfo.defaultValue)
            }
        }, message("search.super.classes"), true, project)
        return result.takeIf { completed }
    }

    /**
     * The templates do not work if the setting "InsertInnerClassImports" is active.
     * Therefore, execute the template with temporary settings.
     * The temporary settings will be removed again in the [TemplateListener].
     */
    private fun startTemplateWithTempSettings(template: TemplateImpl, editor: Editor) {
        val project = editor.project ?: return

        writeCommandAction(project).run(ThrowableRunnable<RuntimeException> {
            val origProjectSettings = CodeStyle.getSettings(editor) // must be obtained before creating temp settings!
            val templateListener = TemplateListener(templateDescriptor, editor) { m_insertPos }
            val tempSettings = CodeStyleSettingsManager.getInstance(project).cloneSettings(origProjectSettings)
            tempSettings.getCustomSettings(JavaCodeStyleSettings::class.java).isInsertInnerClassImports = false

            TemplateHelper.removePrefix(editor, prefix)
            CodeStyle.runWithLocalSettings(project, tempSettings) { _ ->
                TemplateManager.getInstance(project).startTemplate(editor, template, templateListener)
            }

            m_insertPos = TemplateManagerImpl.getTemplateState(editor)
                ?.getVariableRange(TemplateDescriptor.VARIABLE_NAME)
                ?.startOffset ?: -1
        })
    }

    private fun buildTemplate(engine: TemplateEngine): TemplateImpl {
        val source = engine.buildTemplate()
        val template = TemplateImpl(templateDescriptor.id, source, "Scout")
        template.id = this.templateDescriptor.id
        template.description = templateDescriptor.description()
        template.isToShortenLongNames = true
        template.isToReformat = true
        template.isDeactivated = false
        template.isToIndent = true
        template.setValue(Template.Property.USE_STATIC_IMPORT_IF_POSSIBLE, false)
        TemplateImplUtil.parseVariableNames(source).forEach { addVariable(it, template, engine) }
        SdkLog.debug("Template '{}' created.", (template as Template).string) // getString() calls parseSegments internally which is no public API but required here
        return template
    }

    private fun addVariable(name: String, target: TemplateImpl, engine: TemplateEngine) {
        // com.intellij.codeInsight.Template internal variables (like "END")
        if (TemplateImpl.INTERNAL_VARS_SET.contains(name)) {
            return
        }

        val adapter = templateDescriptor.variable(name) ?: throw newFail("Variable '{}' is used in the template source but not declared in the template descriptor.", name)
        val descriptor = adapter(engine) ?: return
        if (descriptor.templateExpression != null) {
            target.addVariable(descriptor.name, descriptor.templateExpression, descriptor.templateExpression, true)
            return
        }
        target.addVariable(descriptor.name, descriptor.expression, descriptor.defaultValueExpression, true)
    }

    private class TemplateListener(
        private val m_templateDescriptor: TemplateDescriptor,
        private val m_editor: Editor,
        private val m_positionSupplier: () -> Int
    ) : TemplateEditingAdapter() {

        override fun templateCancelled(template: Template?) {
            onTemplateCompletedOrCancelled(null)
        }

        override fun beforeTemplateFinished(state: TemplateState, template: Template) {
            onTemplateCompletedOrCancelled(state)
        }

        private fun onTemplateCompletedOrCancelled(state: TemplateState?) {
            insertInnerTypeGetter(computeCompletionPosition(state))
        }

        private fun computeCompletionPosition(state: TemplateState?): Int {
            if (state != null) {
                val start = state.getVariableRange(TemplateDescriptor.VARIABLE_NAME)?.startOffset ?: -1
                if (start >= 0) {
                    return start
                }
            }
            return m_positionSupplier()
        }

        private fun resolveInnerTypeGetterContainer(createdClass: PsiClass): Pair<PsiClass, String>? {
            val containingModule = createdClass.containingModule() ?: return null
            for ((definitionClassFqn, methodName, lookupType) in m_templateDescriptor.innerTypeGetterInfos()) {
                val container = if (lookupType == TemplateDescriptor.InnerTypeGetterLookupType.CLOSEST) {
                    val innerTypeGetterBase = containingModule.findTypeByName(definitionClassFqn) ?: continue
                    findEnclosingInstanceInScope(innerTypeGetterBase, createdClass, alwaysTrue(), false)
                } else {
                    PsiTreeUtil.collectParents(createdClass, PsiClass::class.java, false) { it is PsiFile }
                        .lastOrNull { it.isInstanceOf(definitionClassFqn) }
                }

                if (container != null) {
                    return container to methodName
                }
            }
            return null
        }

        private fun insertInnerTypeGetter(insertPos: Int) {
            if (insertPos < 0) return
            val project = m_editor.project ?: return
            if (UndoManager.getInstance(project).isUndoInProgress) return
            val document = m_editor.document
            val psiDocumentManager = PsiDocumentManager.getInstance(project)
            psiDocumentManager.commitDocument(document)
            val file = psiDocumentManager.getPsiFile(document) ?: return
            val element = file.findElementAt(insertPos) ?: return
            val createdClass = PsiTreeUtil.getParentOfType(element, PsiClass::class.java) ?: return
            val innerTypeGetterInfo = resolveInnerTypeGetterContainer(createdClass) ?: return

            val createdClassFqn = createdClass.qualifiedName
            val createdClassSimpleName = Strings.capitalize(createdClass.name)
            val psiElementFactory = JavaPsiFacade.getElementFactory(project)
            val methodName = PropertyBean.GETTER_PREFIX + createdClassSimpleName
            val innerTypeGetterContainer = innerTypeGetterInfo.first
            val innerTypeGetterMethodName = innerTypeGetterInfo.second
            val innerTypeGetter = psiElementFactory.createMethodFromText("public $createdClassFqn $methodName() { return $innerTypeGetterMethodName($createdClassFqn.class);}", innerTypeGetterContainer)
            if (innerTypeGetterContainer.findMethodBySignature(innerTypeGetter, false) != null) {
                return // method already exists
            }

            val anchorInfo = getInsertAnchor(innerTypeGetterContainer, methodName, innerTypeGetterMethodName, document)

            JavaCodeStyleManager.getInstance(project).shortenClassReferences(innerTypeGetter)
            writeCommandAction(project).run(ThrowableRunnable<RuntimeException> {
                if (anchorInfo == null) {
                    innerTypeGetterContainer.add(innerTypeGetter)
                } else {
                    if (anchorInfo.second) {
                        innerTypeGetterContainer.addAfter(innerTypeGetter, anchorInfo.first)
                    } else {
                        innerTypeGetterContainer.addBefore(innerTypeGetter, anchorInfo.first)
                    }
                }
                psiDocumentManager.doPostponedOperationsAndUnblockDocument(document)
            })
        }

        private fun getInsertAnchor(innerTypeGetterContainer: PsiClass, methodName: String, innerTypeGetterMethodName: String, document: Document): Pair<PsiElement, Boolean>? {
            val gettersWithSource = innerTypeGetterContainer.methods
                .filter { it.name.startsWith(PropertyBean.GETTER_PREFIX) }
                .map { it to it.textRange.subSequence(document.immutableCharSequence) }
            val otherInnerTypeGetters = gettersWithSource
                .filter { it.second.contains(innerTypeGetterMethodName) }
                .map { it.first }
            return getInsertAnchorFrom(otherInnerTypeGetters, methodName)  // find position within other inner-type-getters first
                ?: getInsertAnchorFrom(gettersWithSource.map { it.first }, methodName) // find position within all getters
                ?: getInsertAnchorFrom(innerTypeGetterContainer.methods.filter { !it.isConstructor }, methodName) // find position within all methods
        }

        private fun getInsertAnchorFrom(candidates: Iterable<PsiMethod>, methodName: String) = candidates
            .lastOrNull { it.name < methodName }
            ?.let { it to true } // sort ascending, add after
            ?: candidates
                .firstOrNull()
                ?.let { it to false } // all must be after, add before the first
    }
}