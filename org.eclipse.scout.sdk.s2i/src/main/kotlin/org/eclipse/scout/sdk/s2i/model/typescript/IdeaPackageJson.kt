/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.model.typescript

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.intellij.openapi.vfs.VirtualFile
import org.eclipse.scout.sdk.core.log.SdkLog
import org.eclipse.scout.sdk.core.typescript.model.api.INodeElement
import org.eclipse.scout.sdk.core.typescript.model.api.IPackageJson
import org.eclipse.scout.sdk.core.typescript.model.api.JsonPointer
import org.eclipse.scout.sdk.core.typescript.model.api.JsonPointer.IJsonPointerElement
import org.eclipse.scout.sdk.core.typescript.model.api.internal.PackageJsonImplementor
import org.eclipse.scout.sdk.core.typescript.model.spi.AbstractNodeElementSpi
import org.eclipse.scout.sdk.core.typescript.model.spi.NodeModuleSpi
import org.eclipse.scout.sdk.core.typescript.model.spi.PackageJsonSpi
import org.eclipse.scout.sdk.core.util.FinalValue
import org.eclipse.scout.sdk.core.util.SdkException
import org.eclipse.scout.sdk.s2i.model.typescript.util.NodeModuleUtils
import org.eclipse.scout.sdk.s2i.resolveLocalPath
import java.io.IOException
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.util.*
import java.util.stream.StreamSupport

class IdeaPackageJson(private val m_ideaModule: IdeaNodeModule, private val m_moduleDir: VirtualFile) : AbstractNodeElementSpi<IPackageJson>(m_ideaModule), PackageJsonSpi {

    private val m_dependencies = FinalValue<Collection<NodeModuleSpi>>()
    private val m_packageJson = m_moduleDir.findChild(IPackageJson.FILE_NAME) ?: throw SdkException("Invalid Node module dir: '{}'. No {} found in this directory.", m_moduleDir, IPackageJson.FILE_NAME)
    private val m_root by lazy {
        try {
            val root = InputStreamReader(content(), StandardCharsets.UTF_8).use { JsonParser.parseReader(it) }
            if (!root.isJsonObject) SdkLog.info("File '{}' does not contain a JSON object. Its content is ignored.", m_packageJson)
            root as? JsonObject
        } catch (e: IOException) {
            SdkLog.info("Unable to read file '{}'. Its content is ignored.", m_packageJson, e)
            null
        } catch (e: JsonParseException) {
            SdkLog.info("File '{}' is no valid JSON. Its content is ignored.", m_packageJson, e)
            null
        }
    }

    override fun createApi() = PackageJsonImplementor(this)

    override fun content() = m_packageJson.inputStream

    override fun exportType() = INodeElement.ExportType.NONE

    override fun containingDir() = m_moduleDir.resolveLocalPath()

    override fun resolveContainingFile(): Path = api().location()

    override fun existsFile(relPath: String) = m_moduleDir.findFileByRelativePath(relPath) != null

    override fun dependencies(): Collection<NodeModuleSpi> = m_dependencies.computeIfAbsentAndGet {
        NodeModuleUtils.findDependenciesInNodeModulesDirs(m_moduleDir).asSequence()
            .mapNotNull { m_ideaModule.moduleInventory.getOrCreateModule(it) }
            .toSet()
    }

    override fun getString(name: String?) = m_root?.get(name)?.takeIf { it.isJsonPrimitive }?.asString

    override fun find(pointer: JsonPointer): Any? {
        val jsonRoot = m_root ?: return null
        return Optional.ofNullable(pointer.find(GsonPointerElement(jsonRoot)))
            .map { extractValue((it as GsonPointerElement).element) }
            .orElse(null)
    }


    private fun extractValue(value: JsonElement): Any? {
        if (value.isJsonNull) {
            return null
        }
        if (value.isJsonObject) {
            return value.asJsonObject.entrySet()
                .associateTo(LinkedHashMap()) { it.key to extractValue(it.value) }
        }
        if (value.isJsonArray) {
            return StreamSupport.stream(Spliterators.spliteratorUnknownSize(value.asJsonArray.iterator(), Spliterator.ORDERED), false)
                .map { extractValue(it) }
                .toList()
        }
        val primitive = value.asJsonPrimitive
        if (primitive.isBoolean) {
            return primitive.asBoolean
        }
        if (primitive.isNumber) {
            return primitive.asBigDecimal
        }
        return primitive.asString
    }

    private inner class GsonPointerElement(val element: JsonElement) : IJsonPointerElement {
        override fun arrayLength(): Int {
            if (!element.isJsonArray) return 0
            return element.asJsonArray.size()
        }

        override fun isObject() = element.isJsonObject

        override fun element(name: String?): IJsonPointerElement? {
            val element = element.asJsonObject[name] ?: return null
            return GsonPointerElement(element)
        }

        override fun element(index: Int): IJsonPointerElement? {
            val arr = element.asJsonArray
            if (index >= arr.size()) return null
            val element = arr[index] ?: return null
            return GsonPointerElement(element)
        }
    }
}