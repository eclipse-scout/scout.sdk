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

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.refreshAndFindVirtualFileOrDirectory
import com.intellij.psi.PsiDocumentManager
import org.eclipse.scout.sdk.core.java.SourceComparison.hasSameContent
import org.eclipse.scout.sdk.s2i.environment.FileWriter
import org.eclipse.scout.sdk.s2i.environment.IdeaProgress
import org.eclipse.scout.sdk.s2i.environment.TransactionMember
import java.nio.file.Path

/**
 * Only writes the file if it still has the content that was the base for the new one.
 */
internal class DerivedResourceWriter(private val m_writer: FileWriter, private val m_output: DerivedResourceEnvironment.Output) : TransactionMember by m_writer {

    enum class State { PENDING, CONFLICT, WRITTEN }

    var state = State.PENDING
        private set

    val producers: Set<DerivedResourceItem> get() = m_output.hashByItem.keys

    val content get() = m_writer.content

    val isChanged: Boolean get() = m_output.existingContent?.let { !hasSameContent(file(), it, content) } ?: true

    override fun commit(progress: IdeaProgress): Boolean {
        file().refreshAndFindVirtualFileOrDirectory()?.refresh(false, false) // changes made outside the IDE
        val savedContent = savedContent(file())
        val currentContents = setOf(savedContent, documentContent() ?: savedContent)
        if (currentContents.any { it != m_output.existingContent } && currentContents.any { it != content }) {
            state = State.CONFLICT
            return false
        }
        val success = m_writer.commit(progress)
        if (success) state = State.WRITTEN
        return success
    }

    /**
     * @return true if the content of the document has been saved. It may differ from [content] because the IDE might adapt it on save.
     */
    fun isSaved() = savedContent(file()) == (documentContent() ?: content)

    private fun documentContent() = file().refreshAndFindVirtualFileOrDirectory()
        ?.let { FileDocumentManager.getInstance().getCachedDocument(it) }
        ?.immutableCharSequence?.toString()

    override fun toString() = m_writer.toString()
}

/**
 * Ensures the next update sees the current content of the file. Must be called without read access.
 */
internal fun synchronizeFile(file: Path, project: Project) {
    val virtualFile = file.refreshAndFindVirtualFileOrDirectory() ?: return
    virtualFile.refresh(false, false)
    ApplicationManager.getApplication().invokeAndWait {
        val document = FileDocumentManager.getInstance().getCachedDocument(virtualFile) ?: return@invokeAndWait
        PsiDocumentManager.getInstance(project).commitDocument(document)
        FileDocumentManager.getInstance().saveDocument(document)
    }
}
