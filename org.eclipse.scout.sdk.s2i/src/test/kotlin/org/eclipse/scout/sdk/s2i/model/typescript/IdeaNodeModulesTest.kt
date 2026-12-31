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

import org.eclipse.scout.sdk.core.typescript.model.api.*
import org.eclipse.scout.sdk.s2i.model.AbstractModelTest


class IdeaNodeModulesTest : AbstractModelTest("javascript/moduleWithExternalImports") {

    private companion object {
        const val ENUMS_MODULE = "@eclipse-scout/sdk-enums-js"
        const val EXPORT_MODULE = "@eclipse-scout/sdk-export-js"
        const val IMPORT_MODULE = "@eclipse-scout/sdk-external-imports-js"
        val MODULE_DIRS = mapOf(ENUMS_MODULE to "node_modules/$ENUMS_MODULE", EXPORT_MODULE to "node_modules/$EXPORT_MODULE", IMPORT_MODULE to "")
    }

    fun testResolveReferencedElement() {
        val moduleSpi = myIdeaNodeModule.spi() as IdeaNodeModule
        val testClass = myIdeaNodeModule.export("TestClass").orElseThrow() as IES6Class
        assertEquals("@eclipse-scout/sdk-external-imports-js", testClass.containingModule().name())

        val external = testClass.field("external").orElseThrow().spi() as IdeaJavaScriptField
        val local = testClass.field("local").orElseThrow().spi() as IdeaJavaScriptField
        val wild = testClass.field("wild").orElseThrow().spi() as IdeaJavaScriptField
        val alias = testClass.field("alias").orElseThrow().spi() as IdeaJavaScriptField

        val externalElement = moduleSpi.resolveReferencedElement(external.javaScriptField)?.api() as IES6Class
        assertEquals("NamedDefaultClass", externalElement.name())
        assertEquals(setOf("NamedClazz"), externalElement.moduleExportNames())
        assertEquals("@eclipse-scout/sdk-export-js", externalElement.containingModule().name())

        val localElement = moduleSpi.resolveReferencedElement(local.javaScriptField)?.api() as IES6Class
        assertEquals("LocalClass", localElement.name())
        assertEquals(setOf("LocalClass"), localElement.moduleExportNames())
        assertEquals("@eclipse-scout/sdk-external-imports-js", localElement.containingModule().name())
        assertSame(testClass.containingModule(), localElement.containingModule())

        val wildElement = moduleSpi.resolveReferencedElement(wild.javaScriptField)?.api() as IES6Class
        assertEquals("WildcardClass", wildElement.name())
        assertEquals(setOf("WildcardClass"), wildElement.moduleExportNames())
        assertEquals("@eclipse-scout/sdk-export-js", wildElement.containingModule().name())
        assertSame(externalElement.containingModule(), wildElement.containingModule())

        val aliasElement = moduleSpi.resolveReferencedElement(alias.javaScriptField)?.api() as IES6Class
        assertEquals("AnotherClass", aliasElement.name())
        assertEquals(setOf("AnotherClass"), aliasElement.moduleExportNames())
        assertEquals("@eclipse-scout/sdk-export-js", aliasElement.containingModule().name())
        assertSame(externalElement.containingModule(), aliasElement.containingModule())
    }

    fun testSuperClass() {
        val testClass = myIdeaNodeModule.export("LocalClass").orElseThrow() as IES6Class
        val superClass = testClass.superClass().orElseThrow()
        assertEquals("AnotherClass", superClass.name())
        assertEquals("@eclipse-scout/sdk-export-js", superClass.containingModule().name())
    }

    fun testJsonPointer() {
        val arrow = myIdeaNodeModule.export("SampleModel").orElseThrow() as IFunction
        val literal = arrow.resultingObjectLiteral().orElseThrow()

        // sub elements
        assertEquals("Third", literal.find("/fields/2/id").orElseThrow().asString().orElseThrow())
        assertEquals("WildcardClass", literal.find("/objectType").orElseThrow().asES6Class().orElseThrow().name())
        assertEquals(3, literal.find("/fields/1/subElements/0/arrItem/2").orElseThrow().convertTo(Int::class.java).orElseThrow())
        assertEquals(3, literal.find("/fields/1/subElements/0/arrItem/2/").orElseThrow().convertTo(Int::class.java).orElseThrow())
        assertEquals(4, literal.find("/fields/1/subElements/1/numberITem").orElseThrow().convertTo(Int::class.java).orElseThrow())

        // with escaped keys
        assertEquals("keyWithTilde", literal.find("/fields/1/m~0n").orElseThrow().asString().orElseThrow()) // ~0 = ~
        assertEquals("keyWithSlash", literal.find("/fields/1/a~1b").orElseThrow().asString().orElseThrow()) // ~1 = /

        // root element
        assertSame(literal, literal.find("").orElseThrow().asObjectLiteral().orElseThrow())
        assertSame(literal, literal.find(null as CharSequence?).orElseThrow().asObjectLiteral().orElseThrow())

        // not found elements
        assertTrue(literal.find("/fields/1/subElements33/0/arrItem/2").isEmpty)
        assertTrue(literal.find("/fields/1/subElements/100").isEmpty)
        assertTrue(literal.find("/fields/2/id/3/test").isEmpty)
    }

    fun testObjectLiteralReferences() {
        val withTypeRef = myIdeaNodeModule.export("WithTypeRef").orElseThrow() as IVariable
        val literal = withTypeRef.constantValue().asObjectLiteral().orElseThrow()

        val named = literal.property("named").orElseThrow()
        assertEquals(IConstantValue.ConstantValueType.ES6Class, named.type())
        assertEquals("NamedDefaultClass", named.asES6Class().orElseThrow().name())

        val wild = literal.property("wild").orElseThrow()
        assertEquals(IConstantValue.ConstantValueType.ES6Class, wild.type())
        assertEquals("WildcardClass", wild.asES6Class().orElseThrow().name())

        val alias = literal.property("alias").orElseThrow()
        assertEquals(IConstantValue.ConstantValueType.ES6Class, alias.type())
        assertEquals("AnotherClass", alias.asES6Class().orElseThrow().name())

        val local = literal.property("local").orElseThrow()
        assertEquals(IConstantValue.ConstantValueType.ES6Class, local.type())
        assertEquals("LocalClass", local.asES6Class().orElseThrow().name())
    }

    fun testObjectLiteralInArrow() {
        val arrow = myIdeaNodeModule.export("SampleModel").orElseThrow() as IFunction
        val literal = arrow.resultingObjectLiteral().orElseThrow()
        assertEquals("WildcardClass", literal.propertyAsES6Class("objectType").orElseThrow().name())
        val fields = literal.propertyAs("fields", Array<IObjectLiteral>::class.java).orElseThrow()
        assertEquals(4, fields.size)

        assertEquals("NamedDefaultClass", fields[0].propertyAsES6Class("objectType").orElseThrow().name())
        assertEquals("AnotherClass", fields[1].propertyAsES6Class("objectType").orElseThrow().name())
        assertEquals("LocalClass", fields[2].propertyAsES6Class("objectType").orElseThrow().name())
        assertEquals("DefaultExportedClass", fields[3].propertyAsES6Class("objectType").orElseThrow().name())
    }

    fun testReferencedConstantValues() {
        val referencedValue = myIdeaNodeModule.export("ReferencedValue").orElseThrow() as IVariable
        assertEquals("staticString", referencedValue.constantValue().asString().orElseThrow())

        val referencedValueProp = myIdeaNodeModule.export("ReferencedValueProp").orElseThrow() as IVariable
        assertEquals("HALF_UP", referencedValueProp.constantValue().asString().orElseThrow())

        val referencedEnum = myIdeaNodeModule.export("ReferencedEnum").orElseThrow() as IVariable
        val referencedEnumObjectLiteral = referencedEnum.constantValue().asObjectLiteral().orElseThrow()
        assertEquals(6, referencedEnumObjectLiteral.properties().size)
        assertEquals(2, referencedEnumObjectLiteral.property("c").orElseThrow().convertTo(Int::class.java).orElseThrow())

        val referencedEnumProp = myIdeaNodeModule.export("ReferencedEnumProp").orElseThrow() as IVariable
        val referencedEnumPropObjectLiteral = referencedEnumProp.constantValue().asObjectLiteral().orElseThrow()
        assertEquals(2, referencedEnumPropObjectLiteral.properties().size)
        assertFalse(referencedEnumPropObjectLiteral.property("b").orElseThrow().asBoolean().orElseThrow())

        val referencedType = myIdeaNodeModule.export("ReferencedType").orElseThrow() as IVariable
        assertEquals("WildcardClass", referencedType.constantValue().asES6Class().orElseThrow().name())

        val referencedTypeProp = myIdeaNodeModule.export("ReferencedTypeProp").orElseThrow() as IVariable
        assertEquals("WildcardClass", referencedTypeProp.constantValue().asES6Class().orElseThrow().name())
    }

    fun testRemoveModulesByDir() = testRemoveModulesByPath(MODULE_DIRS)

    fun testRemoveModulesByFile() = testRemoveModulesByPath(
        mapOf(
            ENUMS_MODULE to "node_modules/$ENUMS_MODULE/src/enums.js",
            EXPORT_MODULE to "node_modules/$EXPORT_MODULE/src/Util.js",
            IMPORT_MODULE to "src/SomeClass.js"
        )
    )

    private fun testRemoveModulesByPath(paths: Map<String, String>) = testRemoveModules(paths, { myNodeModules.remove(myFixture.findFileInTempDir(paths.getValue(it))) })

    fun testRemoveModulesByModule() {
        createModules(MODULE_DIRS, ENUMS_MODULE)
        val notExistingEnumsModule = getModule(ENUMS_MODULE)
        myNodeModules.remove(notExistingEnumsModule)
        assertTrue(notExistingEnumsModule !in myNodeModules.getModules())

        testRemoveModules(MODULE_DIRS, { myNodeModules.remove(getModule(it)) }, { myNodeModules.remove(notExistingEnumsModule) })
    }

    /**
     * The import module depends on the export module which depends on the enums module.
     *
     * @param paths The files or directories by module name used to create the modules.
     * @param remove Removes the module with the given name and returns all removed modules.
     */
    private fun testRemoveModules(paths: Map<String, String>, remove: (String) -> Collection<IdeaNodeModule>, removeNotExisting: () -> Collection<IdeaNodeModule> = { remove(ENUMS_MODULE) }) {
        createModules(paths, ENUMS_MODULE, EXPORT_MODULE, IMPORT_MODULE)
        assertModules(setOf(ENUMS_MODULE, EXPORT_MODULE, IMPORT_MODULE))
        assertRemoved({ remove(IMPORT_MODULE) }, setOf(IMPORT_MODULE), setOf(ENUMS_MODULE, EXPORT_MODULE)) // no dependent modules

        createModules(paths, IMPORT_MODULE)
        assertModules(setOf(ENUMS_MODULE, EXPORT_MODULE, IMPORT_MODULE))
        assertRemoved({ remove(EXPORT_MODULE) }, setOf(EXPORT_MODULE, IMPORT_MODULE), setOf(ENUMS_MODULE))

        createModules(paths, EXPORT_MODULE, IMPORT_MODULE)
        assertModules(setOf(ENUMS_MODULE, EXPORT_MODULE, IMPORT_MODULE))
        assertRemoved({ remove(ENUMS_MODULE) }, setOf(ENUMS_MODULE, EXPORT_MODULE, IMPORT_MODULE), emptySet())

        createModules(paths, EXPORT_MODULE)
        assertModules(setOf(EXPORT_MODULE))
        assertRemoved(removeNotExisting, emptySet(), setOf(EXPORT_MODULE))

        createModules(paths, ENUMS_MODULE)
        assertModules(setOf(ENUMS_MODULE, EXPORT_MODULE))
        assertRemoved({ remove(ENUMS_MODULE) }, setOf(ENUMS_MODULE, EXPORT_MODULE), emptySet()) // the import module does not exist
    }

    private fun createModules(paths: Map<String, String>, vararg names: String) = names.forEach { myNodeModules.getOrCreateModule(myFixture.findFileInTempDir(paths.getValue(it))) }

    private fun getModule(name: String) = myNodeModules.getModules().first { it.packageJson().api().name() == name }

    private fun assertRemoved(remove: () -> Collection<IdeaNodeModule>, expectedRemoved: Set<String>, expectedRemaining: Set<String>) {
        assertModules(expectedRemoved, remove())
        assertModules(expectedRemaining)
    }

    private fun assertModules(expectedNames: Set<String>, modules: Collection<IdeaNodeModule> = myNodeModules.getModules()) {
        assertEquals(expectedNames.size, modules.size)
        assertEquals(expectedNames, modules.map { it.packageJson().api().name() }.toSet())
    }
}
