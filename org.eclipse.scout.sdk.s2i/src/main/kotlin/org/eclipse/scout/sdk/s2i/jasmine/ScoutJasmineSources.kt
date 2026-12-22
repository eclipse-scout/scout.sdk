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

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import java.util.*
import java.util.concurrent.ConcurrentHashMap

/**
 * Resolves the source files of the spec bundle of a module, as referenced by its source map with `webpack://<package>/<path>`.
 * The package is the module itself, a package in the `node_modules` of the module or of one of its parent directories, or a transitive dependency,
 * e.g. `webpack://@eclipse-scout/core/src/widget/Widget.ts`.
 */
class ScoutJasmineSources(val moduleDir: VirtualFile) {

    private companion object {
        const val DEPENDENCIES = "dependencies"
        const val PEER_DEPENDENCIES = "peerDependencies"
        const val DEV_DEPENDENCIES = "devDependencies"

        /** groups: package name (optionally scoped), path within the package */
        val URL_PATTERN = Regex(Regex.escape(ScoutJasmine.WEBPACK_URL_PREFIX) + """((?:@[^/]+/)?[^/]+)/(.+)""")
    }

    private val m_packageDirs = ConcurrentHashMap<String, Optional<VirtualFile>>()
    private val m_modulePackageName by lazy { packageName(moduleDir) }
    private val m_dependencies by lazy { collectDependencies() }

    /**
     * @param url `webpack://<package>/<path>`
     * @return the file with the given URL, null if it is not such a URL or if the package or the file does not exist
     */
    fun findFile(url: String): VirtualFile? {
        val (packageName, path) = URL_PATTERN.matchEntire(url)?.destructured ?: return null
        return packageDir(packageName)?.findFileByRelativePath(path)
    }

    /**
     * @return the URL `webpack://<package>/<path>` of the file, null if it does not belong to the module or one of its dependencies
     */
    fun findUrl(file: VirtualFile): String? = sequenceOf(file.canonicalFile, file) // the real path first: the path of a symbolic link in node_modules is also below the module
        .filterNotNull()
        .distinct()
        .firstNotNullOfOrNull { findUrlByPath(it) }

    private fun findUrlByPath(file: VirtualFile) = generateSequence(file.parent) { it.parent }
        .firstNotNullOfOrNull { dir ->
            packageName(dir)
                ?.takeIf { packageDir(it) == dir }
                ?.let { "${ScoutJasmine.WEBPACK_URL_PREFIX}$it/${VfsUtilCore.getRelativePath(file, dir)}" }
        }

    private fun packageDir(packageName: String) = m_packageDirs.computeIfAbsent(packageName) { Optional.ofNullable(findPackageDir(it)) }.orElse(null)

    private fun findPackageDir(packageName: String): VirtualFile? {
        if (m_modulePackageName == packageName) return moduleDir
        return resolvePackage(moduleDir, packageName) ?: m_dependencies[packageName]
    }

    /**
     * @return the directories of the direct and transitive dependencies by package name. The package nearest to the module wins.
     */
    private fun collectDependencies(): Map<String, VirtualFile> {
        val dependencies = HashMap<String, VirtualFile>()
        val visited = hashSetOf(moduleDir)
        val queue = ArrayDeque(visited)
        while (queue.isNotEmpty()) {
            val dir = queue.removeFirst()
            for (name in dependencyNames(dir)) {
                val dependencyDir = resolvePackage(dir, name) ?: continue
                dependencies.putIfAbsent(name, dependencyDir)
                if (visited.add(dependencyDir)) queue.add(dependencyDir)
            }
        }
        return dependencies
    }

    private fun dependencyNames(dir: VirtualFile): Set<String> {
        val packageJson = readPackageJson(dir) ?: return emptySet()
        val types = if (dir == moduleDir) listOf(DEPENDENCIES, PEER_DEPENDENCIES, DEV_DEPENDENCIES) else listOf(DEPENDENCIES, PEER_DEPENDENCIES)
        return types.flatMapTo(LinkedHashSet()) { (packageJson.get(it) as? JsonObject)?.keySet().orEmpty() }
    }

    /**
     * @return the directory of the package as Node.js resolves it from the given directory. The workspace directory or the directory in the pnpm store instead of the symbolic link in node_modules.
     */
    private fun resolvePackage(dir: VirtualFile, packageName: String) = generateSequence(dir) { it.parent }
        .firstNotNullOfOrNull { it.findFileByRelativePath("node_modules/$packageName") }
        ?.canonicalFile

    private fun packageName(dir: VirtualFile) = readPackageJson(dir)?.let { packageJson -> runCatching { packageJson.get("name")?.asString }.getOrNull() }

    private fun readPackageJson(dir: VirtualFile): JsonObject? {
        val packageJson = dir.findChild("package.json") ?: return null
        return runCatching { JsonParser.parseString(String(packageJson.contentsToByteArray(), packageJson.charset)).asJsonObject }.getOrNull()
    }
}
