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

import com.intellij.openapi.vfs.VirtualFile
import org.eclipse.scout.sdk.core.s.derived.IDerivedResourceHandler
import kotlin.jvm.optionals.getOrNull

/**
 * An [IDerivedResourceHandler] together with the source it belongs to. Must be created in a read action.
 */
internal class DerivedResourceItem(val handler: IDerivedResourceHandler) {

    /**
     * The source from which the resources are derived or null if not known.
     */
    val source: DerivedResourceSource? = handler.source().getOrNull() as? DerivedResourceSource

    val file: VirtualFile? = source?.file

    val moduleName: String? = source?.module?.name

    val description = handler.toString()

    val name: String = source?.name ?: description

    /**
     * Identifies the item. It is the same for all handlers of the same kind for the same source.
     */
    val key: Any = if (source == null) handler else Triple(handler.javaClass, file, name)

    override fun toString() = description
}
