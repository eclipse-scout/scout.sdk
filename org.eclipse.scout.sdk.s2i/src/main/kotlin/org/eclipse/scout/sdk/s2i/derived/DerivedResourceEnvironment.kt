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
package org.eclipse.scout.sdk.s2i.derived

import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.refreshAndFindVirtualFileOrDirectory
import org.eclipse.scout.sdk.core.java.SourceComparison.contentHash
import org.eclipse.scout.sdk.core.java.SourceComparison.hasSameJavaCode
import org.eclipse.scout.sdk.core.java.model.CompilationUnitInfoWithClasspath
import org.eclipse.scout.sdk.core.java.model.api.IType
import org.eclipse.scout.sdk.core.s.environment.IFuture
import org.eclipse.scout.sdk.core.s.environment.IProgress
import org.eclipse.scout.sdk.core.s.environment.SdkFuture
import org.eclipse.scout.sdk.core.util.SdkException
import org.eclipse.scout.sdk.core.util.Strings
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.eclipse.scout.sdk.s2i.contentAsText
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment
import java.nio.file.Path

/**
 * An environment that ignores compilation units whose code did not change and that remembers which item created which file.
 */
internal class DerivedResourceEnvironment(project: Project) : IdeaEnvironment(project) {

    private val m_outputs = HashMap<Path, Output>()

    /**
     * The item whose handler is currently executed.
     */
    var currentItem: DerivedResourceItem? = null

    /**
     * The hashes of the contents created by each item for each file.
     */
    fun createdHashes(): Map<Path, Map<DerivedResourceItem, Int>> = m_outputs.mapValues { it.value.hashByItem }

    fun outputOf(file: Path): Output = m_outputs.computeIfAbsent(file) { Output(savedContent(it)) }

    /**
     * Ensures that no changes of the user are lost if a new content based on the [baseContent] is written. Must be called without read access.
     *
     * @throws SdkException if the file does not have the [baseContent].
     */
    fun requireContent(file: Path, baseContent: String?) {
        if (outputOf(file).existingContent == baseContent) return // later changes are detected when the file is written
        synchronizeFile(file, project)
        throw SdkException(message("error.file.changed.concurrently", file))
    }

    private fun registerOutput(file: Path, content: CharSequence): Output {
        val output = outputOf(file)
        currentItem?.let { output.hashByItem[it] = contentHash(file, content) }
        return output
    }

    override fun doWriteResource(content: CharSequence, filePath: Path, progress: IProgress?, sync: Boolean): IFuture<Void> {
        registerOutput(filePath, content)
        return super.doWriteResource(content, filePath, progress, sync)
    }

    override fun doWriteCompilationUnit(code: CharSequence, cuInfo: CompilationUnitInfoWithClasspath, progress: IProgress?, sync: Boolean): IFuture<IType?> {
        val output = registerOutput(cuInfo.targetFile(), code)
        val existing = output.existingContent
        if (!output.isModified && existing != null && hasSameJavaCode(code, existing)) {
            if (sync) return SdkFuture.completed(registerCompilationUnit(existing, cuInfo))
            return SdkFuture.completed({ registerCompilationUnit(existing, cuInfo) }, null) // only registered if the result is used
        }
        output.isModified = true
        return super.doWriteCompilationUnit(code, cuInfo, progress, sync)
    }

    /**
     * @param existingContent The content of the file before the update or null if it did not exist.
     */
    class Output(val existingContent: String?) {
        val hashByItem = LinkedHashMap<DerivedResourceItem, Int>()
        var isModified = false
    }
}

/**
 * Also contains changes saved by the IDE that are not written to the disk yet. Changes made outside the IDE are only visible after a refresh of the file.
 *
 * @return The saved content of the file with \n as line separator and without BOM or null if the file does not exist.
 */
internal fun savedContent(file: Path): String? {
    val virtualFile = file.refreshAndFindVirtualFileOrDirectory() ?: return null
    return ReadAction.computeBlocking<String?, RuntimeException> {
        virtualFile.takeIf { it.isValid && !it.isDirectory }?.let { Strings.normalizeNewLines(it.contentAsText()) }
    }
}
