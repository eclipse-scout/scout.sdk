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

import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.openapi.vfs.newvfs.events.*

/**
 * @return true if this event creates, deletes, moves, copies or renames a file or directory.
 */
fun VFileEvent.isStructureChange() = this is VFileCreateEvent || this is VFileDeleteEvent || this is VFileMoveEvent || this is VFileCopyEvent || (this is VFilePropertyChangeEvent && isRename)

/**
 * @return true if this event affects a directory with all its children.
 */
fun VFileEvent.isDirectoryEvent() = if (this is VFileCreateEvent) isDirectory else file?.isDirectory == true

/**
 * Must be called before the event is applied to the file system and requires a read action.
 * @return true if the file is or will be part of the content of the given [Project]. Excluded directories (e.g. build output) are no content.
 */
fun VFileEvent.isInContentOf(project: Project): Boolean {
    if (project.isDisposed) return false
    val index = ProjectFileIndex.getInstance(project)
    return when (this) {
        is VFileCreateEvent -> index.isInContent(parent)
        is VFileCopyEvent -> index.isInContent(newParent)
        is VFileMoveEvent -> index.isInContent(file) || index.isInContent(newParent)
        else -> file?.let { index.isInContent(it) } == true
    }
}
