/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i

import com.intellij.copyright.CopyrightManager
import com.intellij.ide.fileTemplates.FileTemplate
import com.intellij.ide.fileTemplates.FileTemplateManager
import com.intellij.ide.highlighter.JavaFileType
import com.intellij.openapi.module.Module
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import com.intellij.openapi.util.text.StringUtil
import com.intellij.openapi.vfs.findVirtualFileOrDirectory
import com.intellij.psi.PsiManager
import com.maddyhome.idea.copyright.pattern.EntityUtil
import com.maddyhome.idea.copyright.pattern.VelocityHelper
import com.maddyhome.idea.copyright.util.FileTypeUtil
import org.eclipse.scout.sdk.core.builder.IBuilderContext
import org.eclipse.scout.sdk.core.generator.ISourceGenerator
import org.eclipse.scout.sdk.core.java.JavaTypes
import org.eclipse.scout.sdk.core.java.builder.body.IMethodBodyBuilder
import org.eclipse.scout.sdk.core.java.builder.comment.ICommentBuilder
import org.eclipse.scout.sdk.core.java.builder.comment.IDefaultElementCommentGeneratorSpi
import org.eclipse.scout.sdk.core.java.builder.comment.JavaElementCommentBuilder
import org.eclipse.scout.sdk.core.java.generator.compilationunit.ICompilationUnitGenerator
import org.eclipse.scout.sdk.core.java.generator.field.IFieldGenerator
import org.eclipse.scout.sdk.core.java.generator.method.IMethodGenerator
import org.eclipse.scout.sdk.core.java.generator.type.ITypeGenerator
import org.eclipse.scout.sdk.core.util.CoreUtils
import org.eclipse.scout.sdk.core.util.Strings
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment.Factory.computeInReadAction
import java.nio.file.Path
import java.util.*
import kotlin.jvm.optionals.getOrNull

open class IdeaSettingsCommentGenerator : IDefaultElementCommentGeneratorSpi, ProjectActivity, DumbAware {

    /**
     * Executed on [Project] open
     */
    override suspend fun execute(project: Project) {
        JavaElementCommentBuilder.setCommentGeneratorSpi(this)
    }

    override fun createCompilationUnitComment(target: ICompilationUnitGenerator<*>): ISourceGenerator<ICommentBuilder<*>> {
        return ISourceGenerator {
            val module: Module = it.context().properties().getProperty(IBuilderContext.PROPERTY_MODULE, Module::class.java) ?: return@ISourceGenerator
            val project = module.project
            val fileTemplateManager = FileTemplateManager.getInstance(project)
            val copyrightManager = CopyrightManager.getInstance(project)
            val psiManager = PsiManager.getInstance(project)

            val targetPath: Path = it.context().properties().getProperty(IBuilderContext.PROPERTY_TARGET_PATH, Path::class.java)
            val copyrightNotice = computeCopyrightNoticeFor(targetPath, psiManager, module, copyrightManager)
            val fileHeader = computeFileHeaderTemplateFor(target, fileTemplateManager)

            val cuComment = StringBuilder()
            Strings.notBlank(copyrightNotice).ifPresent { cuComment.append(copyrightNotice) }
            Strings.notBlank(fileHeader).ifPresent {
                if (cuComment.isNotBlank()) {
                    cuComment.append("\n<p>\n")
                }
                cuComment.append(fileHeader)
            }

            if (cuComment.isNotBlank()) {
                val fileType = JavaFileType.INSTANCE
                val opts = copyrightManager.options.getMergedOptions(fileType.name)
                val cmt = FileTypeUtil.buildComment(fileType, cuComment.toString(), opts)
                val commentText = StringUtil.convertLineSeparators(cmt)
                it.append(commentText)
            }
        }
    }

    protected fun computeFileHeaderTemplateFor(target: ICompilationUnitGenerator<*>, fileTemplateManager: FileTemplateManager): String? {
        val pat = fileTemplateManager.getPattern(FileTemplateManager.FILE_HEADER_TEMPLATE_NAME) ?: return null
        val pckName = target.packageName().getOrNull() ?: JavaTypes.DEFAULT_PACKAGE
        val props = defaultProperties(fileTemplateManager)
        props[FileTemplate.ATTRIBUTE_DIR_PATH] = pckName.replace('.', '/')
        props[FileTemplate.ATTRIBUTE_PACKAGE_NAME] = pckName
        props[FileTemplate.ATTRIBUTE_FILE_NAME] = target.fileName().getOrNull() ?: ""
        props[FileTemplate.ATTRIBUTE_NAME] = target.elementName().getOrNull() ?: ""
        return pat.getText(props)
    }

    protected fun computeCopyrightNoticeFor(path: Path?, psiManager: PsiManager, module: Module, copyrightManager: CopyrightManager): String? {
        if (path == null) {
            return null
        }

        val project = module.project
        val virtualFile = path.findVirtualFileOrDirectory() ?: return null
        return computeInReadAction(project) {
            val psiFile = psiManager.findFile(virtualFile) ?: return@computeInReadAction null
            val notice = copyrightManager.getCopyrightOptions(psiFile)?.notice ?: return@computeInReadAction null
            return@computeInReadAction VelocityHelper.evaluate(psiFile, project, module, EntityUtil.decode(notice))
        }
    }

    override fun createTypeComment(target: ITypeGenerator<*>): ISourceGenerator<ICommentBuilder<*>> {
        // currently IntelliJ only has templates for types including type declaration and body
        return ISourceGenerator.empty()
    }

    override fun createMethodComment(target: IMethodGenerator<*, out IMethodBodyBuilder<*>>): ISourceGenerator<ICommentBuilder<*>> {
        // currently IntelliJ only has templates for method bodies. See JavaTemplateUtil
        return ISourceGenerator.empty()
    }

    override fun createGetterMethodComment(target: IMethodGenerator<*, out IMethodBodyBuilder<*>>): ISourceGenerator<ICommentBuilder<*>> {
        // currently IntelliJ only has templates for method bodies. See JavaTemplateUtil
        return ISourceGenerator.empty()
    }

    override fun createSetterMethodComment(target: IMethodGenerator<*, out IMethodBodyBuilder<*>>): ISourceGenerator<ICommentBuilder<*>> {
        // currently IntelliJ only has templates for method bodies. See JavaTemplateUtil
        return ISourceGenerator.empty()
    }

    override fun createFieldComment(target: IFieldGenerator<*>): ISourceGenerator<ICommentBuilder<*>> {
        // currently IntelliJ only has templates for fields. See JavaTemplateUtil
        return ISourceGenerator.empty()
    }

    protected fun defaultProperties(fileTemplateManager: FileTemplateManager): Properties {
        val props = fileTemplateManager.defaultProperties
        props["USER"] = CoreUtils.getUsername()
        return props
    }
}
