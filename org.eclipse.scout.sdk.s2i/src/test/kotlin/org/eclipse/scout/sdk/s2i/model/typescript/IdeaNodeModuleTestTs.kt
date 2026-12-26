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

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.FileDocumentManager
import org.eclipse.scout.sdk.core.typescript.model.api.IES6Class
import org.eclipse.scout.sdk.s2i.model.AbstractModelTest

class IdeaNodeModuleTestTs : AbstractModelTest("typescript/moduleWithExports") {

    fun testExportsWithTypeScript() {
        val exports = myIdeaNodeModule.elements().stream()
            .flatMap { it.moduleExportNames().stream().map { export -> it.name() + " as " + export } }
            .toList().toSet()
        assertEquals(
            setOf(
                "namedDefaultFunc as namedFunc",
                "NamedClass as NamedClazz",
                "NamedInterface as NamedInterface",
                "NamedType as NamedType",
                "namedVar as NamedObj",
                "WildcardClass as WildcardClass",
                "WildcardDefaultClass as WildcardDefaultClass",
                "wildcardFunc as wildcardFunc",
                "WildcardInterface as WildcardInterface",
                "WildcardType as WildcardType",
                "wildcardVar as wildcardVar",
                "SampleWidgetMap as SampleWidgetMap",
                "ClassWithFunctions as ClassWithFunctions"
            ), exports
        )
    }

    fun testExportAliasForExportFrom() {
        assertEquals(setOf("NamedClazz"), myIdeaNodeModule.export("NamedClazz").orElseThrow().moduleExportNames())
    }

    fun testExportAliasForInterface() {
        assertEquals(setOf("NamedInterface"), myIdeaNodeModule.export("NamedInterface").orElseThrow().moduleExportNames())
    }

    fun testExportAliasForVariable() {
        assertEquals(setOf("NamedObj"), myIdeaNodeModule.export("NamedObj").orElseThrow().moduleExportNames())
        assertEquals(setOf("wildcardVar"), myIdeaNodeModule.export("wildcardVar").orElseThrow().moduleExportNames())
    }

    fun testExportAliasForModule() {
        assertEquals(setOf("@eclipse-scout/sdk-export-ts"), myIdeaNodeModule.moduleExportNames())
    }

    fun testSourceOfInterface() {
        val namedInterfaceSourceRange = myIdeaNodeModule.export("NamedInterface").orElseThrow().source().orElseThrow()
        assertEquals("export interface NamedInterface {\n  myVar: boolean\n}", namedInterfaceSourceRange.asCharSequence().toString())
    }

    fun testSourceIsNotAffectedByLaterChanges() {
        val source = myIdeaNodeModule.export("NamedInterface").orElseThrow().source().orElseThrow().asCharSequence()
        val before = source.toString()
        val document = FileDocumentManager.getInstance().getDocument(myFixture.findFileInTempDir("src/NamedExported.ts"))!!
        WriteCommandAction.runWriteCommandAction(project) { document.insertString(0, "// comment\n") }
        assertEquals(before, source.toString())
    }

    fun testSourceOfFunction() {
        val namedFuncSource = myIdeaNodeModule.export("namedFunc").orElseThrow().source().orElseThrow().asCharSequence().toString()
        assertEquals("function namedDefaultFunc() {\n}", namedFuncSource)
        val wildcardFuncSource = myIdeaNodeModule.export("wildcardFunc").orElseThrow().source().orElseThrow().asCharSequence().toString()
        assertEquals("export function wildcardFunc() {\n}", wildcardFuncSource)
    }

    fun testSourceOfType() {
        val namedTypeSourceRange = myIdeaNodeModule.export("NamedType").orElseThrow().source().orElseThrow().asCharSequence().toString()
        assertEquals("export type NamedType = {\n  myProperty: boolean\n};", namedTypeSourceRange)
        val wildcardType = myIdeaNodeModule.export("WildcardType").orElseThrow().source().orElseThrow().asCharSequence().toString()
        assertEquals("export type WildcardType = {\n  myProperty: boolean\n};", wildcardType)
    }

    fun testFunctions() {
        val classWithFunctions = myIdeaNodeModule.export("ClassWithFunctions").orElseThrow() as IES6Class
        assertEquals("constructor", classWithFunctions.function("constructor").orElseThrow().name())
        assertEquals("_init", classWithFunctions.function("_init").orElseThrow().name())
        assertEquals("myOtherFunction", classWithFunctions.function("myOtherFunction").orElseThrow().name())
    }
}