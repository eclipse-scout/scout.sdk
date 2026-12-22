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

import com.google.gson.GsonBuilder
import com.intellij.execution.process.ProcessHandler
import com.intellij.javascript.testFramework.jasmine.AbstractJasmineElement
import com.intellij.javascript.testFramework.jasmine.JasmineFileStructureBuilder
import com.intellij.javascript.testFramework.jasmine.JasmineSuiteStructure
import com.intellij.lang.javascript.*
import com.intellij.lang.javascript.psi.JSCallExpression
import com.intellij.lang.javascript.psi.JSFile
import com.intellij.lang.javascript.psi.JSLiteralExpression
import com.intellij.lang.javascript.psi.ecma6.JSStringTemplateExpression
import com.intellij.openapi.application.PathManager
import com.intellij.openapi.fileTypes.FileType
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.io.NioFiles
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.search.GlobalSearchScopesCore
import com.intellij.psi.search.PsiSearchHelper
import com.intellij.ui.IconManager
import java.nio.file.Files
import java.nio.file.Path
import javax.swing.Icon

/**
 * Specs of Scout modules run by jasmine-browser-runner using the Scout CLI (scout-scripts test:ci).
 */
object ScoutJasmine {

    const val FRAMEWORK_NAME = "ScoutJasmine"
    const val LOCATION_PROTOCOL = "scoutjasmine"

    /** prefix of the source URLs of the spec bundle: `webpack://<package>/<path>` */
    const val WEBPACK_URL_PREFIX = "webpack://"

    /** written by the reporter script when Chrome waits for the IDE debugger, passed to it as environment variable */
    const val DEBUGGER_WAITING_MESSAGE = "Chrome waits for the IDE debugger on port"

    private const val TEST_CONFIG_FILE_NAME = "test.config.js"
    private const val NODE_MODULES = "node_modules"
    private const val SCOUT_SCRIPTS_PATH = "$NODE_MODULES/@eclipse-scout/cli/bin/scout-scripts.js"
    private const val DESCRIBE = "describe"
    private const val RUN_DIR_PREFIX = "run"
    private const val STALE_RUN_DIR_AGE_MS = 24L * 60 * 60 * 1000 // 1 day

    /** Java Identifier Words Regex (see Character.isJavaIdentifierPart) */
    private val WORD_PATTERN = Regex("""\p{javaJavaIdentifierPart}+""")

    /** names of the Jasmine functions declaring a suite or spec */
    val JASMINE_FUNCTIONS = setOf(DESCRIBE, "fdescribe", "xdescribe", "it", "fit", "xit")

    /** file types of the spec files: JavaScript, TypeScript and their JSX variants */
    private val SPEC_FILE_TYPES = arrayOf<FileType>(JavaScriptFileType, JSXFileType, TypeScriptFileType, TypeScriptJSXFileType)
    private const val REPORTER_RESOURCE = "/org/eclipse/scout/sdk/s2i/jasmine/intellijReporter.js"

    private val GSON = GsonBuilder().disableHtmlEscaping().create()

    val ICON: Icon by lazy { IconManager.getInstance().getIcon("org/eclipse/scout/sdk/s2i/jasmine/jasmine.svg", ScoutJasmine::class.java.classLoader) }


    /**
     * @return the directory of the Scout module containing the given file or directory: the nearest directory with a test config file, null within node_modules
     */
    fun findTestModuleDir(file: VirtualFile): VirtualFile? {
        var moduleDir: VirtualFile? = null
        var dir = if (file.isDirectory) file else file.parent
        while (dir != null) {
            if (dir.name == NODE_MODULES) return null
            if (moduleDir == null && dir.findChild(TEST_CONFIG_FILE_NAME) != null) moduleDir = dir
            dir = dir.parent
        }
        return moduleDir
    }

    /**
     * @return the existing directory at the given local path, null if there is none
     */
    fun findDirectory(path: String) = findLocalFile(path)?.takeIf { it.isDirectory }

    /**
     * @return the existing file (not directory) at the given local path, null if there is none
     */
    fun findFile(path: String) = findLocalFile(path)?.takeIf { !it.isDirectory }

    private fun findLocalFile(path: String) = path.takeIf { it.isNotBlank() }?.let { LocalFileSystem.getInstance().findFileByPath(it) }

    /**
     * @return the candidates for spec files below the given directory of a module: the JavaScript and TypeScript files (including JSX variants)
     * containing the word `describe`, without those of node_modules, excluded directories and nested modules. A candidate is a spec file if it has
     * top-level suites (see [topLevelSuites]). Requires the indexes (smart mode).
     */
    fun findSpecFileCandidates(project: Project, dir: VirtualFile): List<VirtualFile> {
        val moduleDir = findTestModuleDir(dir) ?: return emptyList()
        val candidates = ArrayList<VirtualFile>()
        PsiSearchHelper.getInstance(project).processAllFilesWithWord(DESCRIBE, specFileScope(project, dir), { psiFile ->
            val file = psiFile.virtualFile
            if (file != null && findTestModuleDir(file) == moduleDir) {
                candidates.add(file)
            }
            true
        }, true)
        return candidates.sortedBy { it.path }
    }

    /**
     * @return the spec files of the module having a top-level suite with the given description, sorted by path. Requires the indexes (smart mode).
     */
    fun findSpecFilesWithTopLevelSuite(project: Project, moduleDir: VirtualFile, description: String): List<VirtualFile> {
        val candidates = findSpecFileCandidates(project, moduleDir)
        val hasSuite = { file: VirtualFile -> description in topLevelSuites(project, file) }

        // only check files that contain the longest word (fast search by index)
        // otherwise each file's PSI must be loaded (might be slow)
        val word = WORD_PATTERN.findAll(description).maxByOrNull { it.value.length }?.value ?: return candidates.filter(hasSuite)
        val filesWithWord = HashSet<VirtualFile>()
        PsiSearchHelper.getInstance(project).processAllFilesWithWordInLiterals(word, specFileScope(project, moduleDir)) { psiFile ->
            psiFile.virtualFile?.let { filesWithWord.add(it) }
            true
        }

        // the word index may split the description differently: then the other candidates are checked
        return candidates.filter { it in filesWithWord && hasSuite(it) }
            .ifEmpty { candidates.filter { it !in filesWithWord && hasSuite(it) } }
    }

    private fun specFileScope(project: Project, dir: VirtualFile) =
        GlobalSearchScope.getScopeRestrictedByFileTypes(GlobalSearchScopesCore.directoryScope(project, dir, true), *SPEC_FILE_TYPES)

    /**
     * @return the descriptions of the top-level suites of the given spec file, only literal descriptions
     */
    fun topLevelSuites(project: Project, file: VirtualFile): List<String> {
        val jsFile = PsiManager.getInstance(project).findFile(file) as? JSFile ?: return emptyList()
        return JasmineFileStructureBuilder.getInstance().fetchCachedTestFileStructure(jsFile).children
            .mapNotNull { literalDescription(it) }
    }

    /**
     * @return the scout-scripts.js of the @eclipse-scout/cli package of the module or of one of its parent directories (workspace)
     */
    fun findScoutScripts(moduleDir: VirtualFile): Path? = generateSequence(moduleDir) { it.parent }
        .firstNotNullOfOrNull { it.findFileByRelativePath(SCOUT_SCRIPTS_PATH) }
        ?.toNioPath()

    /**
     * @return the suite or spec at the given element: the innermost one containing the element
     */
    fun findSpecTarget(element: PsiElement): SpecTarget? {
        if (element is PsiFile) return null
        val jsFile = element.containingFile as? JSFile ?: return null
        val file = jsFile.virtualFile ?: return null
        val structure = JasmineFileStructureBuilder.getInstance().fetchCachedTestFileStructure(jsFile)
        if (structure.isEmpty) return null
        val jasmineElement = structure.findJasmineElement(element.textRange) ?: return null
        val moduleDir = findTestModuleDir(file) ?: return null

        val names = ArrayList<String>()
        var current: AbstractJasmineElement? = jasmineElement
        while (current != null) {
            names.add(literalDescription(current) ?: return null)
            current = current.parent
        }
        names.reverse()
        return SpecTarget(moduleDir, file, names, jasmineElement.enclosingCallExpression, jasmineElement is JasmineSuiteStructure)
    }

    /**
     * @return the description of the suite or spec as Jasmine sees it at runtime (unescaped), null if it is not a string literal or a template literal without substitutions
     */
    private fun literalDescription(element: AbstractJasmineElement) = when (val description = element.enclosingCallExpression.arguments.firstOrNull()) {
        is JSStringTemplateExpression -> if (description.arguments.isEmpty()) JSStringUtil.unescapeStringLiteralValue(description.text.removeSurrounding("`")) else null
        is JSLiteralExpression -> if (description.isQuotedLiteral) description.stringValue else null
        else -> null
    }

    /**
     * @param moduleUrl the URL of the module directory
     * @return the location URL of a suite or spec as reported by the reporter script
     */
    fun locationUrl(moduleUrl: String, names: List<String>) = "$LOCATION_PROTOCOL://${toJson(listOf(moduleUrl) + names)}"

    /**
     * @param path the location URL without protocol: a JSON array of the module directory URL and the descriptions
     * @return the URL of the module directory and the descriptions of the suite or spec, null if the path is invalid
     */
    fun parseLocationPath(path: String): Pair<String, List<String>>? {
        val parts = fromJson(path) ?: return null
        if (parts.size < 2) return null
        return parts.first() to parts.drop(1)
    }

    fun toJson(value: Any): String = GSON.toJson(value)

    fun fromJson(json: String): List<String>? = runCatching { GSON.fromJson(json, Array<String>::class.java)?.toList() }.getOrNull()

    /**
     * @return the reporter script, extracted to the system directory of the IDE so that Node.js can load it
     */
    fun reporterScript(): Path {
        val content = javaClass.getResourceAsStream(REPORTER_RESOURCE)?.use { it.readAllBytes() }
            ?: throw IllegalStateException("Resource $REPORTER_RESOURCE not found.")
        val target = workDir().resolve("intellijReporter.js")
        if (!Files.isRegularFile(target) || !Files.readAllBytes(target).contentEquals(content)) {
            Files.createDirectories(target.parent)
            Files.write(target, content)
        }
        return target
    }

    fun workDir(): Path = PathManager.getSystemDir().resolve("scout-sdk").resolve("jasmine")

    /**
     * Creates a new directory for a run in the [workDir]. Deletes the run directories older than a day.
     */
    fun createRunDir(): Path {
        val workDir = Files.createDirectories(workDir())
        val limit = System.currentTimeMillis() - STALE_RUN_DIR_AGE_MS
        runCatching {
            Files.newDirectoryStream(workDir, "$RUN_DIR_PREFIX*").use { dirs ->
                dirs.filter { Files.isDirectory(it) && Files.getLastModifiedTime(it).toMillis() < limit }
                    .forEach { runCatching { NioFiles.deleteRecursively(it) } }
            }
        }
        return Files.createTempDirectory(workDir, RUN_DIR_PREFIX)
    }

    /**
     * Destroys the process, also if its start has not been notified yet (the process handler destroys a process only after the start notification).
     */
    fun destroy(processHandler: ProcessHandler) {
        if (!processHandler.isStartNotified) processHandler.startNotify()
        processHandler.destroyProcess()
    }

    /**
     * A suite or spec of a spec file.
     * @param names the descriptions of the enclosing suites and of the suite or spec itself
     * @param callExpression the `describe()` or `it()` call
     * @param suite true for a suite (`describe()`), false for a spec (`it()`)
     */
    data class SpecTarget(val moduleDir: VirtualFile, val file: VirtualFile, val names: List<String>, val callExpression: JSCallExpression, val suite: Boolean)
}
