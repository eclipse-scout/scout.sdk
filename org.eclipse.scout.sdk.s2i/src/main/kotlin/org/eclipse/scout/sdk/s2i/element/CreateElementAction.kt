/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.element

import com.intellij.codeInsight.daemon.JavaErrorBundle
import com.intellij.ide.ui.newItemPopup.NewItemPopupUtil
import com.intellij.ide.ui.newItemPopup.NewItemSimplePopupPanel
import com.intellij.ide.util.EditorHelper
import com.intellij.openapi.actionSystem.*
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.PackageIndex
import com.intellij.openapi.roots.SourceFolder
import com.intellij.openapi.ui.popup.JBPopup
import com.intellij.openapi.util.text.StringUtil
import com.intellij.psi.PsiClass
import com.intellij.psi.PsiDirectory
import com.intellij.psi.PsiNameHelper
import com.intellij.psi.util.PsiTypesUtil
import com.intellij.psi.util.PsiUtil
import com.intellij.util.concurrency.AppExecutorUtil
import org.eclipse.scout.sdk.core.java.JavaTypes
import org.eclipse.scout.sdk.core.log.SdkLog
import org.eclipse.scout.sdk.core.s.environment.IEnvironment
import org.eclipse.scout.sdk.core.s.environment.IProgress
import org.eclipse.scout.sdk.core.s.util.ITier
import org.eclipse.scout.sdk.core.s.util.ScoutTier
import org.eclipse.scout.sdk.core.util.Strings.capitalize
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle
import org.eclipse.scout.sdk.s2i.containingSourceFolder
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment
import org.eclipse.scout.sdk.s2i.environment.TransactionManager
import org.eclipse.scout.sdk.s2i.environment.reportErrors
import org.eclipse.scout.sdk.s2i.util.SourceFolderHelper
import org.jetbrains.jps.model.java.JavaSourceRootType
import java.nio.file.Files
import java.nio.file.Path
import java.util.*
import java.util.function.BiConsumer
import kotlin.io.path.name

abstract class CreateElementAction<OP : BiConsumer<IEnvironment, IProgress>> : AnAction() {

    override fun actionPerformed(e: AnActionEvent) {
        val dataContext = e.dataContext
        val view = LangDataKeys.IDE_VIEW.getData(dataContext) ?: return
        val project = CommonDataKeys.PROJECT.getData(dataContext) ?: return
        val dir = view.orChooseDirectory ?: return

        createPopup(dir).showCenteredInCurrentWindow(project)
    }

    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        val dataContext = e.dataContext
        val presentation = e.presentation
        val file = LangDataKeys.VIRTUAL_FILE.getData(dataContext)
        if (file == null || !file.isDirectory) {
            presentation.isEnabledAndVisible = false
            return
        }

        val project = CommonDataKeys.PROJECT.getData(dataContext)
        if (project == null) {
            presentation.isEnabledAndVisible = false
            return
        }

        val sourceFolder = file.containingSourceFolder(project)
        if (sourceFolder == null || !isValidSourceFolder(sourceFolder)) {
            presentation.isEnabledAndVisible = false
            return
        }

        presentation.isEnabledAndVisible = true
    }

    protected fun isValidSourceFolder(sourceFolder: SourceFolder) = !sourceFolder.isTestSource && sourceFolder.rootType == JavaSourceRootType.SOURCE

    protected fun createPopup(dir: PsiDirectory): JBPopup {
        val contentPanel = NewItemSimplePopupPanel()
        val nameField = contentPanel.textField
        val popup = NewItemPopupUtil.createNewItemPopup(this.templatePresentation.text, contentPanel, nameField)
        contentPanel.setApplyAction {
            val name = nameField.text
            val errorMessage = validateInput(dir, name)
            if (errorMessage != null) {
                contentPanel.setError(errorMessage)
            } else {
                createElement(dir, name)
                popup.closeOk(it)
            }
        }
        return popup
    }

    protected fun validateInput(dir: PsiDirectory, name: String): String? {
        var errorMessage: String? = null
        val psiNameHelper = PsiNameHelper.getInstance(dir.project)
        val level = PsiUtil.getLanguageLevel(dir)
        if (!psiNameHelper.isQualifiedName(name) || !psiNameHelper.isQualifiedName(name.lowercase(Locale.US)) || name.contains("$")) {
            errorMessage = EclipseScoutBundle.message("invalid.java.qualified.name")
        }
        val shortName = StringUtil.getShortName(name)
        if (PsiTypesUtil.isRestrictedIdentifier(shortName, level)) {
            errorMessage = JavaErrorBundle.message("restricted.identifier", shortName)
        }
        if (errorMessage == null && targetPackage(dir, name).isEmpty()) {
            errorMessage = EclipseScoutBundle.message("no.package.for.element")
        }
        return errorMessage
    }

    /**
     * @return The package of the directory given followed by the package part of the name. Is empty for the default package.
     */
    protected fun targetPackage(dir: PsiDirectory, name: String): String {
        val packageOfDir = IdeaEnvironment.computeInReadAction(dir.project, false) { PackageIndex.getInstance(dir.project).getPackageNameByDirectory(dir.virtualFile) }
        return listOfNotNull(packageOfDir, StringUtil.getPackageName(name))
            .filter { it.isNotEmpty() }
            .joinToString(".")
    }

    /**
     * @return true if none of the files exist. Files of the [extendableTypes] are ignored.
     */
    private fun ensureNoFileExists(files: Set<Path>, extendableTypes: Collection<String>): Boolean {
        val extendableFiles = extendableTypes.map { Path.of(it.replace(JavaTypes.C_DOT, '/') + JavaTypes.JAVA_FILE_SUFFIX) }
        val existingFiles = files.filter { file -> extendableFiles.none { file.endsWith(it) } && Files.exists(file) }
        if (existingFiles.isEmpty()) return true
        SdkLog.warning(EclipseScoutBundle.message("element.files.already.exist.x", existingFiles.joinToString { it.name }))
        return false
    }

    protected fun createElement(dir: PsiDirectory, name: String) {
        IdeaEnvironment.callInIdeaEnvironment(dir.project, this.templatePresentation.description) { env, progress ->
            val project = env.project
            val sourceFolder = dir.virtualFile.containingSourceFolder(project)
            if (sourceFolder == null || !isValidSourceFolder(sourceFolder)) {
                SdkLog.warning("No source folder could be determined for location '{}'", dir.virtualFile)
                return@callInIdeaEnvironment null
            }

            val sourceFolderHelper = SourceFolderHelper(project, sourceFolder) { env.findClasspathEntry(it) }

            if (!validateSourceFolderHelper(sourceFolderHelper, dir)) {
                return@callInIdeaEnvironment null
            }

            val pkg = targetPackage(dir, name)
            val elementName = capitalize(StringUtil.getShortName(name)).toString()
            val op = sourceFolderHelper.classpathEntry()?.javaEnvironment()?.let {
                EclipseScoutBundle.elementCreationManager()
                    .createOperation(operationClass(), elementName, pkg, sourceFolderHelper, it)
            } ?: return@callInIdeaEnvironment null
            TransactionManager.current().addCommitCondition { files -> ensureNoFileExists(files, extendableTypes(op)) }
            op.accept(env, progress)
            return@callInIdeaEnvironment psiClassToOpen(op)
        }.reportErrors(EclipseScoutBundle.message("error.creating.element.x", this.templatePresentation.text ?: "")).thenAccept {
            it.get()?.let { psiSupplier -> openPsiInEditorLater(dir.project, psiSupplier) }
        }
    }

    protected open fun openPsiInEditorLater(project: Project, psiSupplier: () -> PsiClass?) {
        ReadAction.nonBlocking<PsiClass?> { psiSupplier() }
            .inSmartMode(project)
            .expireWith(EclipseScoutBundle.derivedResourceManager(project))
            .finishOnUiThread(ModalityState.nonModal()) { psi -> psi?.let { EditorHelper.openInEditor(it, true, true) } }
            .submit(AppExecutorUtil.getAppExecutorService())
    }

    protected open fun validateSourceFolderHelper(sourceFolderHelper: SourceFolderHelper, dir: PsiDirectory): Boolean {
        if (sourceFolderHelper.classpathEntry() == null) {
            SdkLog.warning("No source folder could be determined for location '{}'", dir.virtualFile)
            return false
        }
        if (!startTiers().contains(sourceFolderHelper.tier())) {
            SdkLog.warning("Location '{}' is not a {} module", dir.virtualFile, startTiers().joinToString())
            return false
        }
        return true
    }

    protected open fun startTiers(): Collection<ITier<*>> = listOf(ScoutTier.Client, ScoutTier.Shared, ScoutTier.Server)

    protected abstract fun operationClass(): Class<OP>

    /**
     * @return The fully qualified names of the types which are extended by the executed [op] if they already exist.
     */
    protected open fun extendableTypes(op: OP): Collection<String> = emptyList()

    protected abstract fun psiClassToOpen(op: OP): () -> PsiClass?
}
