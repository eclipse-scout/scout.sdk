/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.widgetmap

import com.intellij.lang.ASTFactory
import com.intellij.lang.javascript.DialectDetector
import com.intellij.lang.javascript.psi.JSElement
import com.intellij.lang.javascript.psi.JSFunction
import com.intellij.lang.javascript.psi.JSNamedElement
import com.intellij.lang.javascript.psi.JSVarStatement
import com.intellij.lang.javascript.psi.ecmal4.JSAttributeList
import com.intellij.lang.javascript.psi.ecmal4.JSClass
import com.intellij.lang.javascript.psi.impl.JSPsiElementFactory
import com.intellij.openapi.vfs.findVirtualFileOrDirectory
import com.intellij.psi.PsiComment
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiWhiteSpace
import com.intellij.psi.impl.source.PostprocessReformattingAspect
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.psi.util.PsiTreeUtil.findSameElementInCopy
import org.eclipse.scout.sdk.core.s.widgetmap.WidgetMapCreateOperation
import org.eclipse.scout.sdk.core.typescript.builder.imports.ES6ImportCollector
import org.eclipse.scout.sdk.core.typescript.model.api.INodeModule
import org.eclipse.scout.sdk.core.util.SourceRegions
import org.eclipse.scout.sdk.core.util.SourceRegions.RegionType
import org.eclipse.scout.sdk.core.util.SourceSyntax
import org.eclipse.scout.sdk.s2i.resolveLocalPath
import org.eclipse.scout.sdk.s2i.util.ES6ImportUtils
import org.eclipse.scout.sdk.s2i.util.ES6ImportUtils.ES6Import
import java.nio.file.Path
import java.util.regex.Pattern

/**
 * Inserts the result of a [WidgetMapCreateOperation] into copies of the files. The files themselves are not changed. Must be used in a read action.
 *
 * @param m_operation The executed operation.
 * @param m_modelFunction The function returning the model.
 * @param modelOwner The class using the model or null if it is not known.
 * @param m_preserveCode Specifies if the code after a model without marker comment is preserved. Otherwise, it is considered to be generated and replaced.
 */
internal class WidgetMapSourceEditor(private val m_operation: WidgetMapCreateOperation, private val m_modelFunction: JSFunction, modelOwner: JSClass?, private val m_preserveCode: Boolean) {

    companion object {
        const val GENERATED_WIDGET_MAPS_MARKER_COMMENT = "/* **************************************************************************\n" +
                "* GENERATED WIDGET MAPS\n" +
                "* **************************************************************************/"
        private val LITERALS = setOf(RegionType.STRING, RegionType.REGEX)
        private val GENERATED_TYPE_PATTERN = Regex("\\bexport\\s+(?:type|class|interface)\\s+([\\w$]+)")
    }

    private val m_modelOwner = modelOwner?.takeIf { DialectDetector.isTypeScript(it) } // declarations are only supported in TypeScript
    private val m_model = m_modelFunction.containingFile
    private val m_markerComment = findMarkerComment(m_model)
    private val m_modelModule = m_operation.literal().containingModule()
    private val m_fieldsToRemove = m_operation.declarationsToRemove().mapNotNull { m_modelOwner?.findFieldByName(it) }

    /**
     * @return The files with a new content.
     */
    fun createChanges(): List<Change> {
        val changes = ArrayList<Change>()
        if (m_modelOwner != null) {
            val imports = importsForModelOwner(m_modelOwner)
            if (!isDeclarationsUpToDate(m_modelOwner) || !isImported(imports, m_modelOwner)) {
                edit(m_modelOwner.containingFile) { updateDeclarations(m_modelOwner, it, imports) }?.let { changes.add(it) }
            }
        }
        val imports = importsForModel()
        if (!isWidgetMapsUpToDate() || !isImported(imports, m_model)) {
            edit(m_model) { updateWidgetMaps(findSameElementInCopy(m_modelFunction, it), it, imports) }?.let { changes.add(it) }
        }
        return changes
    }

    /**
     * @return The name of the class owning the model and the names of the added and removed types. Is empty if the names of the WidgetMaps did not change.
     */
    fun changedNames(): Set<String> {
        val oldTypes = typeNamesIn(generatedSource())
        val newTypes = m_operation.classSources().flatMapTo(HashSet()) { typeNamesIn(it) }
        val changedTypes = (oldTypes - newTypes) + (newTypes - oldTypes)
        if (changedTypes.isEmpty() && (m_modelOwner == null || isDeclarationsUpToDate(m_modelOwner))) return emptySet()
        return changedTypes + listOfNotNull(m_modelOwner?.name)
    }

    private fun typeNamesIn(source: CharSequence) = GENERATED_TYPE_PATTERN.findAll(source).mapTo(HashSet()) { it.groupValues[1] }

    private fun generatedSource() = m_markerComment?.let { m_model.text.substring(it.textRange.endOffset) }.orEmpty()

    private fun isWidgetMapsUpToDate() = (m_markerComment == null) == m_operation.classSources().isEmpty()
            && hasSameText(generatedSource(), m_operation.classSources().joinToString("\n"))

    private fun isDeclarationsUpToDate(modelOwner: JSClass) = m_fieldsToRemove.isEmpty()
            && m_operation.declarationSources().all { (name, source) -> modelOwner.findFieldByName(name)?.let { hasSameText(parentStatementOf(it).text, source) } ?: false }

    /**
     * Whitespace is only relevant in string and regex literals, e.g. in the ids of the widgets.
     */
    private fun hasSameText(a: CharSequence, b: CharSequence) = removeIrrelevantWhitespace(a) == removeIrrelevantWhitespace(b)

    private fun removeIrrelevantWhitespace(source: CharSequence): String {
        val regions = SourceRegions.parse(source, SourceSyntax.JAVASCRIPT)
        return source.filterIndexed { pos, c -> !c.isWhitespace() || regions.typeAt(pos) in LITERALS }.toString().removeSuffix(";")
    }

    private fun isImported(imports: List<ES6Import>, element: PsiElement) = imports.all { ES6ImportUtils.isImported(it, element) }

    private fun importsForModel(): List<ES6Import> {
        val modelPath = m_model.virtualFile.resolveLocalPath() ?: return emptyList()
        return m_operation.importsForModel().mapNotNull { ES6ImportUtils.importOf(it.element, it.alias, m_modelModule, modelPath) }
    }

    private fun importsForModelOwner(modelOwner: JSClass): List<ES6Import> {
        val modelPath = m_operation.literal().containingFile().orElse(null) ?: return emptyList()
        val ownerPath = modelOwner.containingFile.virtualFile.resolveLocalPath() ?: return emptyList()
        val from = if (isFileExportedFromModule(m_modelModule, modelPath)) m_modelModule.packageJson().mainLocation().orElseThrow() else modelPath
        val importFrom = ES6ImportCollector.buildRelativeImportPath(ownerPath, from)
        val importedFile = modelPath.findVirtualFileOrDirectory()
        return m_operation.importNamesForDeclarations().map { ES6Import(it.element.name(), it.alias, false, importFrom, importedFile) }
    }

    private fun isFileExportedFromModule(module: INodeModule, modelFile: Path): Boolean {
        val moduleMain = module.packageJson().mainLocation().orElse(null) ?: return false
        val mainSource = module.source().orElse(null)?.asCharSequence() ?: return false
        val rel = ES6ImportCollector.buildRelativeImportPath(moduleMain, modelFile)
        val relPat = Pattern.quote(rel)
        val regex = Pattern.compile("export\\s+\\*\\s+from\\s+['\"]$relPat(?:\\.ts)?['\"]\\s*;")
        return regex.matcher(mainSource).find()
    }

    /**
     * Executes the [change] on a copy of the [file].
     * @return The new content or null if nothing changed.
     */
    private fun edit(file: PsiFile, change: (PsiFile) -> Unit): Change? {
        val path = file.virtualFile.resolveLocalPath() ?: return null
        val copy = file.copy() as PsiFile
        val formatter = PostprocessReformattingAspect.getInstance(file.project)
        formatter.forcePostprocessFormatInside(copy) {
            formatter.postponeFormattingInside {
                change(copy)
                ES6ImportUtils.removeUnusedImports(copy)
            }
        }
        return Change(path, file.text, copy.text).takeIf { it.oldContent != it.newContent }
    }

    /**
     * The fields are searched in the original class because the methods of a copied class return the fields of the original.
     */
    private fun updateDeclarations(modelOwner: JSClass, copy: PsiFile, imports: List<ES6Import>) {
        val ownerCopy = findSameElementInCopy(modelOwner, copy)
        val existingFields = m_operation.declarationSources().keys.associateWith { name -> modelOwner.findFieldByName(name)?.let { statementInCopy(it, copy) } }
        val fieldsToRemove = m_fieldsToRemove.map { statementInCopy(it, copy) }
        var insertAnchor = findInsertAnchor(modelOwner)?.let { statementInCopy(it, copy) }
        m_operation.declarationSources().forEach { (name, source) ->
            val newField = parentStatementOf(JSPsiElementFactory.createJSSourceElement("class Dummy {$source}", ownerCopy, JSClass::class.java).fields.first())
            val existingField = existingFields[name]
            val anchor = insertAnchor
            if (existingField != null) {
                val replaced = existingField.replace(newField)
                if (existingField == anchor) insertAnchor = replaced
            } else if (anchor != null) {
                insertAnchor = anchor.parent.addBefore(newField, anchor)
            } else {
                insertAnchor = ownerCopy.addBefore(newField, ownerCopy.lastChild)
            }
        }
        fieldsToRemove.forEach {
            (it.prevSibling as? PsiWhiteSpace)?.delete()
            it.delete()
        }
        imports.forEach { ES6ImportUtils.createOrUpdateImport(it, ownerCopy) }
    }

    private fun findInsertAnchor(modelOwner: JSClass): JSElement? {
        val fields = modelOwner.fields.sortedBy { it.textOffset }
        return fields.firstOrNull { it.hasModifier(JSAttributeList.ModifierType.DECLARE) }
            ?: fields.firstOrNull()
            ?: modelOwner.functions.minByOrNull { it.textOffset }
    }

    private fun statementInCopy(element: JSElement, copy: PsiFile): PsiElement = findSameElementInCopy(parentStatementOf(element), copy)

    private fun parentStatementOf(jsElement: JSElement): JSElement {
        val parent = jsElement.parent ?: return jsElement
        if (parent is JSVarStatement) return parent
        return jsElement
    }

    private fun updateWidgetMaps(modelFunction: JSFunction, copy: PsiFile, imports: List<ES6Import>) {
        val newSources: List<CharSequence> = m_operation.classSources()
        val markerComment = findMarkerComment(copy)
        if (markerComment == null && m_preserveCode) removeGeneratedTypes(modelFunction, copy)
        // everything after this element is generated
        val lastElement = when {
            newSources.isEmpty() -> markerComment?.let { findPreviousElement(it) }
            markerComment != null -> markerComment
            m_preserveCode -> copy.children.lastOrNull { it !is PsiWhiteSpace }
            else -> PsiTreeUtil.findFirstParent(modelFunction, true) { it.parent == copy }
        } ?: return
        lastElement.nextSibling?.let { copy.deleteChildRange(it, copy.lastChild) }
        copy.node.addChild(ASTFactory.whitespace("\n")) // ensure trailing newline
        if (newSources.isEmpty()) return

        var lastInsert = markerComment
            ?: copy.addAfter(JSPsiElementFactory.createPsiComment(GENERATED_WIDGET_MAPS_MARKER_COMMENT, copy), lastElement).also { addSpaceBefore(it) }
        newSources.forEach {
            lastInsert = copy.addAfter(JSPsiElementFactory.createJSSourceElement(it.toString(), copy), lastInsert)
            addSpaceBefore(lastInsert)
        }
        imports.forEach { ES6ImportUtils.createOrUpdateImport(it, modelFunction) }
    }

    /**
     * Removes existing declarations of the generated types after the model. All other code is preserved.
     */
    private fun removeGeneratedTypes(modelFunction: JSFunction, copy: PsiFile) {
        val generatedNames = m_operation.classSources().flatMapTo(HashSet()) { typeNamesIn(it) }
        val model = PsiTreeUtil.findFirstParent(modelFunction, true) { it.parent == copy } ?: return
        generateSequence(model.nextSibling) { it.nextSibling }
            .filter { (it as? JSNamedElement)?.name in generatedNames }
            .toList()
            .forEach { it.delete() }
    }

    private fun findMarkerComment(file: PsiFile): PsiElement? = file.children.firstOrNull { it is PsiComment && it.text == GENERATED_WIDGET_MAPS_MARKER_COMMENT }

    private fun findPreviousElement(element: PsiElement) = generateSequence(element.prevSibling) { it.prevSibling }.firstOrNull { it !is PsiWhiteSpace }

    private fun addSpaceBefore(beforeChild: PsiElement) {
        beforeChild.parent.node.addChild(ASTFactory.whitespace("\n\n"), beforeChild.node)
    }

    class Change(val file: Path, val oldContent: String, val newContent: String)
}
