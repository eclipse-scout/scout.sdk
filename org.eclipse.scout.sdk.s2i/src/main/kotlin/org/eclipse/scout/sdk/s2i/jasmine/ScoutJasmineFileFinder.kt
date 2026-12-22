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

import com.intellij.javascript.debugger.DebuggableFileFinder
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.util.Url
import com.intellij.util.Urls

/**
 * Maps the source URLs of the spec bundle to the source files and vice versa for the IDE debugger.
 */
@JvmDefaultWithoutCompatibility // no generated overrides of the default methods of DebuggableFileFinder: some are internal API
class ScoutJasmineFileFinder(private val m_sources: ScoutJasmineSources) : DebuggableFileFinder {

    override fun findFile(url: Url, project: Project) = m_sources.findFile(url.trimParameters().toDecodedForm())

    override fun searchesByName() = true

    override fun getRemoteUrls(file: VirtualFile): List<Url> = listOf(m_sources.findUrl(file)?.let { Urls.parseEncoded(it) } ?: Urls.newFromVirtualFile(file))
}
