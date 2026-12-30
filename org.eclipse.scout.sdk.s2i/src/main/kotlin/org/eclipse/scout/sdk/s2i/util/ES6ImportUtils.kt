/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.util

import com.intellij.lang.ecmascript6.psi.ES6ImportDeclaration
import com.intellij.lang.ecmascript6.psi.ES6ImportExportDeclaration.ImportExportPrefixKind
import com.intellij.lang.javascript.psi.impl.JSPsiElementFactory
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.util.io.FileUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.findVirtualFileOrDirectory
import com.intellij.psi.PsiComment
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiWhiteSpace
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.refactoring.extractMethod.newImpl.ExtractMethodHelper.addSiblingAfter
import com.intellij.util.ThrowableRunnable
import org.eclipse.scout.sdk.core.typescript.IWebConstants
import org.eclipse.scout.sdk.core.typescript.model.api.INodeElement
import org.eclipse.scout.sdk.core.typescript.model.api.INodeModule
import org.eclipse.scout.sdk.core.util.Strings
import org.eclipse.scout.sdk.s2i.resolveLocalPath
import java.nio.file.Path
import java.util.*

object ES6ImportUtils {

    const val DEFAULT_EXPORT_NAME = "default"
    private val NAME_PATTERN = Regex("[\\p{L}\\p{N}_$]+")
    private val EXTENDABLE_IMPORT_KINDS = setOf(ImportExportPrefixKind.IMPORT, ImportExportPrefixKind.IMPORT_TYPE_OR_SIMPLE)

    /**
     * @param from The path or module from which the element is imported.
     * @param importedFile The file that declares the imported element. If known, an existing import of another element with the same name is not reused.
     */
    class ES6Import(val name: String, val alias: String?, val isDefault: Boolean, val from: String, val importedFile: VirtualFile? = null) {
        val exportName get() = if (isDefault) DEFAULT_EXPORT_NAME else name
        val localName get() = alias ?: name
    }

    fun createOrUpdateImport(importedElement: INodeElement, importAlias: String?, modelOfImporter: INodeModule, importerElement: PsiElement) {
        val importerFile = importerElement.containingFile?.virtualFile?.resolveLocalPath() ?: return
        val importToAdd = importOf(importedElement, importAlias, modelOfImporter, importerFile) ?: return
        if (ApplicationManager.getApplication().isWriteAccessAllowed) {
            createOrUpdateImport(importToAdd, importerElement)
        } else {
            WriteCommandAction.writeCommandAction(importerElement.project).run(ThrowableRunnable<RuntimeException> { createOrUpdateImport(importToAdd, importerElement) })
        }
    }

    /**
     * @return The import required to use the [importedElement] in the [importerFile] or null if it cannot be imported.
     */
    fun importOf(importedElement: INodeElement, importAlias: String?, modelOfImporter: INodeModule, importerFile: Path): ES6Import? {
        val importName = importedElement.importName().substringBefore('.')
        val importFrom = importedElement.computeImportPathFrom(modelOfImporter, importerFile).orElse(null) ?: return null
        val importedFile = importedElement.containingFile().orElse(null)?.findVirtualFileOrDirectory()

        // default import for relative path in the same module only.
        // imports to module main files are no default imports for now.
        val isDefaultImport = importedElement.containingModule() == modelOfImporter
                && !importedElement.isExportedFromModule
                && importedElement.exportType() == INodeElement.ExportType.DEFAULT
        return ES6Import(importName, importAlias, isDefaultImport, importFrom, importedFile)
    }

    fun importsInFileOf(element: PsiElement): List<ES6ImportDeclaration> = element.containingFile?.let {
        PsiTreeUtil.getChildrenOfTypeAsList(it, ES6ImportDeclaration::class.java)
    } ?: emptyList()

    fun isImported(candidate: ES6Import, element: PsiElement) =
        alreadyImported(importsInFileOf(element), candidate.exportName, candidate.localName, normalizeImportFrom(candidate.from), candidate.importedFile)

    fun createOrUpdateImport(importName: String, alias: String?, isDefaultImport: Boolean, importFrom: String, context: PsiElement, importedFile: VirtualFile? = null) =
        createOrUpdateImport(ES6Import(importName, alias, isDefaultImport, importFrom, importedFile), context)

    /**
     * Own implementation as JSImportAction is internal API and ES6ImportPsiUtil does not work correctly in TypeScript
     */
    fun createOrUpdateImport(importToAdd: ES6Import, context: PsiElement) {
        if (isImported(importToAdd, context)) return
        val alias = importToAdd.alias
        val psiFile = context.containingFile
        val imports = importsInFileOf(psiFile)
        val addToBindings = importToAdd.isDefault && alias == null
        val importFromClean = normalizeImportFrom(importToAdd.from)

        val existingImport = imports.firstOrNull { normalizeImportFrom(it.fromClause?.referenceText) == importFromClean && isExtendable(it, addToBindings) }
        val newImportExpression = if (alias == null) importToAdd.name else "${importToAdd.exportName} as $alias"
        if (existingImport != null) {
            // add new specifier to existing import declaration
            val specifiers = existingImport.importSpecifiers.map { it.text }.toMutableList()
            val bindings = existingImport.importedBindings.map { it.text }.toMutableList()
            if (addToBindings) bindings.add(newImportExpression) else specifiers.add(newImportExpression)
            var newSpecifiers = ""
            if (specifiers.isNotEmpty()) {
                newSpecifiers = '{' + specifiers.sortedBy { it.lowercase(Locale.US) }.joinToString(", ") + '}'
            }
            val newBindings = bindings.sortedBy { it.lowercase(Locale.US) }.joinToString(", ")

            val newImports = listOf(newBindings, newSpecifiers)
                .filter { !Strings.isBlank(it) }
                .joinToString(", ")
            val newImport = JSPsiElementFactory.createJSSourceElement("import $newImports from ${existingImport.fromClause?.referenceText};", context, existingImport.javaClass)
            existingImport.replace(newImport)
            return
        }

        // add new import declaration
        var allImports = newImportExpression
        if (!addToBindings) {
            allImports = "{$allImports}"
        }
        val newImport = JSPsiElementFactory.createJSSourceElement("import $allImports from '${importToAdd.from}';", context, ES6ImportDeclaration::class.java)
        if (imports.isEmpty()) {
            val firstNotComment = psiFile.children.firstOrNull { it !is PsiComment } ?: psiFile.children.firstOrNull()
            psiFile.addBefore(newImport, firstNotComment)
        } else {
            imports.last().addSiblingAfter(newImport)
        }
    }

    /**
     * Removes all imported names that do not occur in the [file]. Unlike the optimizer of the IDE this also works in a copy of a file.
     */
    fun removeUnusedImports(file: PsiFile) {
        val usedNames = file.children.asSequence()
            .filter { it !is ES6ImportDeclaration }
            .flatMap { NAME_PATTERN.findAll(it.text) }
            .mapTo(HashSet()) { it.value }
        importsInFileOf(file).forEach { removeUnusedNames(it, usedNames) }
    }

    private fun removeUnusedNames(declaration: ES6ImportDeclaration, usedNames: Set<String>) {
        val (usedBindings, unusedBindings) = declaration.importedBindings.partition { it.declaredName in usedNames }
        val (usedSpecifiers, unusedSpecifiers) = declaration.importSpecifiers.partition { (it.alias?.name ?: it.referenceName) in usedNames }
        if (unusedBindings.isEmpty() && unusedSpecifiers.isEmpty()) return
        if (usedBindings.isEmpty() && usedSpecifiers.isEmpty()) {
            (declaration.nextSibling as? PsiWhiteSpace)?.delete()
            declaration.delete()
            return
        }

        val names = usedBindings.map { it.text } + listOfNotNull(usedSpecifiers.takeIf { it.isNotEmpty() }?.joinToString(", ", "{", "}") { it.text })
        val oldNames = declaration.importedBindings.toList() + listOfNotNull(declaration.namedImports)
        val source = declaration.text.replaceRange(oldNames.minOf { it.startOffsetInParent }, oldNames.maxOf { it.startOffsetInParent + it.textLength }, names.joinToString(", "))
        declaration.replace(JSPsiElementFactory.createJSSourceElement(source, declaration, ES6ImportDeclaration::class.java))
    }

    /**
     * @return true if another name can be added to the given import: a default binding if [addToBindings] is true, a specifier otherwise.
     */
    private fun isExtendable(candidate: ES6ImportDeclaration, addToBindings: Boolean): Boolean {
        if (candidate.importExportPrefixKind !in EXTENDABLE_IMPORT_KINDS || candidate.withClause != null) return false
        val bindings = candidate.importedBindings
        return if (addToBindings) bindings.isEmpty() else bindings.none { it.isNamespaceImport }
    }

    /**
     * @return true if [localName] is already available in the importing file and refers to the export [exportName] of [importFrom].
     */
    private fun alreadyImported(imports: List<ES6ImportDeclaration>, exportName: String, localName: String, importFrom: String?, importedFile: VirtualFile?) = imports.any { declaration ->
        val specifier = declaration.importSpecifiers.firstOrNull { (it.alias?.name ?: it.referenceName) == localName }
        val binding = declaration.importedBindings.firstOrNull { it.declaredName == localName }
        if (specifier == null && binding == null) return@any false
        if (normalizeImportFrom(declaration.fromClause?.referenceText) == importFrom) {
            val existingExportName = if (specifier != null) specifier.referenceName else DEFAULT_EXPORT_NAME
            return@any existingExportName == exportName
        }

        // the same element may be imported using another path (e.g. by an index file)
        val declarations = specifier?.resolveOverAliases()?.mapNotNull { it.element } ?: binding?.findReferencedElements().orEmpty()
        importedFile == null || declarations.isEmpty() || declarations.any { it.containingFile?.virtualFile == importedFile }
    }

    private fun normalizeImportFrom(importFrom: String?): String? {
        val from = importFrom ?: return null
        val path = Strings.withoutQuotes(from)
            .removeSuffix(IWebConstants.TS_FILE_SUFFIX)
            .removeSuffix(IWebConstants.JS_FILE_SUFFIX)
            .toString()
        return FileUtil.toCanonicalPath(path, '/') // handle leading './'
    }
}