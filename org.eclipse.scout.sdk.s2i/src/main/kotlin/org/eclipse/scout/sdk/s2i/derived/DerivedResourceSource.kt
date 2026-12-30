/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.derived

import com.intellij.openapi.module.Module
import com.intellij.openapi.vfs.VirtualFile
import org.eclipse.scout.sdk.core.s.derived.IDerivedResourceHandler

/**
 * Describes the source from which an [IDerivedResourceHandler] creates its resources. The members must be called in a read action.
 */
interface DerivedResourceSource {

    val file: VirtualFile?

    val module: Module?

    /**
     * The name of the source. Must be unique within the [file].
     */
    val name: String

    /**
     * @return false if the source does not exist anymore or must be searched again.
     */
    fun isValid(): Boolean
}

/**
 * A [DerivedResourceSource] consisting of a whole file.
 */
class FileDerivedResourceSource(override val file: VirtualFile, override val module: Module) : DerivedResourceSource {

    override val name: String get() = file.name

    override fun isValid() = file.isValid && !module.isDisposed
}
