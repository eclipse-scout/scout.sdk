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

import com.intellij.execution.ExecutionException
import com.intellij.execution.Location
import com.intellij.execution.actions.ConfigurationContext
import com.intellij.execution.testframework.sm.runner.SMTestProxy
import com.intellij.lang.javascript.psi.JSCallExpression
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.PsiTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import org.eclipse.scout.sdk.s2i.jasmine.ScoutJasmineRunConfiguration.Scope

class ScoutJasmineTest : BasePlatformTestCase() {

    private val m_specSource = $$"""
        describe('Outer', () => {
          describe('Inner', () => {
            it('does something', () => {
              expect(1).toBe(1);
            });
          });
          it(`dynamic ${name}`, () => {
          });
        });
    """.trimIndent()

    private fun createSpecFile(withTestConfig: Boolean = true): PsiFile {
        if (withTestConfig) {
            myFixture.addFileToProject("module/test.config.js", "module.exports = config => {};")
        }
        return myFixture.addFileToProject("module/test/OuterSpec.ts", m_specSource)
    }

    private fun PsiFile.leafAt(text: String): PsiElement = findElementAt(this.text.indexOf(text))!!

    fun testSpecTarget() {
        val file = createSpecFile()
        val target = ScoutJasmine.findSpecTarget(file.leafAt("expect"))!!
        assertEquals(listOf("Outer", "Inner", "does something"), target.names)
        assertEquals("module", target.moduleDir.name)
        assertEquals(file.virtualFile, target.file)
    }

    fun testSpecTargetOfEscapedDescriptions() {
        myFixture.addFileToProject("module/test.config.js", "module.exports = config => {};")
        val source = $$"""
            describe('doesn\'t fail', () => {
              it("a \"b\"", () => { quoted(); });
              it(`template \` \u0041`, () => { template(); });
              it('tab\tx', () => { tab(); });
            });
        """.trimIndent()
        val file = myFixture.addFileToProject("module/test/EscapedSpec.ts", source)
        assertEquals(listOf("doesn't fail", "a \"b\""), ScoutJasmine.findSpecTarget(file.leafAt("quoted"))!!.names)
        assertEquals(listOf("doesn't fail", "template ` A"), ScoutJasmine.findSpecTarget(file.leafAt("template"))!!.names)
        assertEquals(listOf("doesn't fail", "tab\tx"), ScoutJasmine.findSpecTarget(file.leafAt("tab"))!!.names)
        assertEquals(listOf("doesn't fail"), ScoutJasmine.topLevelSuites(project, file.virtualFile))
    }

    fun testSpecTargetOfSuite() {
        val file = createSpecFile()
        assertEquals(listOf("Outer", "Inner"), ScoutJasmine.findSpecTarget(file.leafAt("describe('Inner'"))!!.names)
    }

    fun testNoSpecTargetForFile() {
        val file = createSpecFile()
        assertNull(ScoutJasmine.findSpecTarget(file))
    }

    fun testNoSpecTargetForDynamicName() {
        val file = createSpecFile()
        assertNull(ScoutJasmine.findSpecTarget(file.leafAt("dynamic")))
    }

    fun testNoSpecTargetWithoutTestConfig() {
        val file = createSpecFile(false)
        assertNull(ScoutJasmine.findSpecTarget(file.leafAt("expect")))
    }

    fun testRunLineMarkers() {
        val file = createSpecFile()
        val contributor = ScoutJasmineRunLineMarkerContributor()
        assertNotNull(contributor.getInfo(file.leafAt("describe('Inner'")))
        assertNotNull(contributor.getInfo(file.leafAt("it('does something'")))
        assertNull(contributor.getInfo(file.leafAt("expect")))
        assertNull(contributor.getInfo(file.leafAt("'Inner'")))

        // the Jasmine structure is only built for files with a call of describe, context, it or test
        val focused = myFixture.addFileToProject("module/test/FocusedSpec.ts", "fdescribe('Focused', () => {\n  it('runs', () => {});\n  xit('skipped', () => {});\n  helper('x', () => {});\n});")
        assertNotNull(contributor.getInfo(focused.leafAt("fdescribe")))
        assertNotNull(contributor.getInfo(focused.leafAt("xit")))
        assertNull(contributor.getInfo(focused.leafAt("helper")))
    }

    private fun locate(names: List<String>) =
        ScoutJasmineTestLocator.getLocation(ScoutJasmine.LOCATION_PROTOCOL, ScoutJasmine.locationUrl(dir("module").url, names).substringAfter("://"), project, GlobalSearchScope.allScope(project))

    fun testLocator() {
        createSpecFile()
        assertTrue(enclosingCall(locate(listOf("Outer", "Inner", "does something")).single()).startsWith("it('does something'"))
        assertTrue(enclosingCall(locate(listOf("Outer", "Inner")).single()).startsWith("describe('Inner'"))
        assertEmpty(locate(listOf("Outer", "Missing")))
        assertEmpty(locate(listOf("Missing")))
    }

    fun testLocatorOfTopLevelSuiteInSeveralFiles() {
        val file = createModule()
        myFixture.addFileToProject("module/test/sub/OuterOtherSpec.ts", "describe('Outer', () => {\n  it('other', () => {});\n});")
        val other = locate(listOf("Outer", "other")).single()
        assertEquals("OuterOtherSpec.ts", other.virtualFile?.name)
        assertTrue(enclosingCall(other).startsWith("it('other'"))
        assertEquals(file.virtualFile, locate(listOf("Outer", "Inner", "does something")).single().virtualFile)
        assertEquals(listOf("OuterSpec.ts", "OtherSpec.js", "OuterOtherSpec.ts"), locate(listOf("Outer")).map { it.virtualFile?.name })
    }

    fun testLocatorOfDescriptionWithoutWords() {
        createSpecFile()
        myFixture.addFileToProject("module/test/SymbolSpec.ts", "describe('+ -', () => {\n  it('* /', () => {});\n});")
        assertTrue(enclosingCall(locate(listOf("+ -", "* /")).single()).startsWith("it('* /'"))
    }

    private fun createModule(): PsiFile {
        val file = createSpecFile()
        myFixture.addFileToProject("module/test/sub/OtherSpec.js", "describe('Other', () => {});\ndescribe(`dynamic \${name}`, () => {});\ndescribe('Outer', () => {});")
        myFixture.addFileToProject("module/test/sub/helper.ts", "export function helper(describe: Function) {}")
        myFixture.addFileToProject("module/test/sub/matchers.ts", "describe('Matchers', () => {});")
        myFixture.addFileToProject("module/test/sub/README.md", "describe('Readme', () => {});")
        myFixture.addFileToProject("module/src/Widget.ts", "export class Widget {}")
        myFixture.addFileToProject("module/node_modules/pkg/PkgSpec.ts", "describe('Pkg', () => {});")
        myFixture.addFileToProject("module/nested/test.config.js", "module.exports = config => {};")
        myFixture.addFileToProject("module/nested/NestedSpec.ts", "describe('Nested', () => {});")
        return file
    }

    private fun dir(path: String) = myFixture.findFileInTempDir(path)

    fun testFindSpecFileCandidates() {
        createModule()
        assertEquals(listOf("OuterSpec.ts", "OtherSpec.js", "helper.ts", "matchers.ts"), ScoutJasmine.findSpecFileCandidates(project, dir("module")).map { it.name })
        assertEquals(listOf("OtherSpec.js", "helper.ts", "matchers.ts"), ScoutJasmine.findSpecFileCandidates(project, dir("module/test/sub")).map { it.name })
        assertEmpty(ScoutJasmine.findSpecFileCandidates(project, dir("module/src")))
        assertEmpty(ScoutJasmine.findSpecFileCandidates(project, dir("module/node_modules")))
    }

    fun testProducer() {
        val file = createModule()
        val spec = configurationFromContext(file.leafAt("expect"))!!
        assertEquals(Scope.TEST, spec.scope)
        assertEquals(listOf("Outer", "Inner", "does something"), spec.testNames)
        assertEquals(file.virtualFile.path, spec.testFile)

        val fileConfiguration = configurationFromContext(file)!!
        assertEquals(Scope.FILE, fileConfiguration.scope)
        assertEquals(file.virtualFile.path, fileConfiguration.testFile)
        assertEquals("OuterSpec.ts", fileConfiguration.name)

        val directory = configurationFromContext(psiDirectory("module/test/sub"))!!
        assertEquals(Scope.DIRECTORY, directory.scope)
        assertEquals(dir("module/test/sub").path, directory.testDirectory)
        assertEquals(dir("module").path, directory.workingDirectory)

        val module = configurationFromContext(psiDirectory("module"))!!
        assertEquals(Scope.MODULE, module.scope)
        assertEquals("module", module.name)

        assertEquals(Scope.DIRECTORY, configurationFromContext(psiDirectory("module/src"))!!.scope)
        assertNull(configurationFromContext(psiDirectory("module/node_modules/pkg")))
        assertNull(configurationFromContext(myFixture.addFileToProject("module/src/Widget2.ts", "export class Widget2 {}")))
    }

    fun testProducerReusesConfiguration() {
        val file = createModule()
        val contexts = listOf(file.leafAt("expect"), file.leafAt("Inner"), file, psiDirectory("module/test/sub"), psiDirectory("module")).map { ConfigurationContext(it) }
        val producer = ScoutJasmineRunConfigurationProducer()
        val configurations = contexts.map { producer.createConfigurationFromContext(it)!!.configuration as ScoutJasmineRunConfiguration }
        contexts.forEachIndexed { contextIndex, context ->
            configurations.forEachIndexed { configurationIndex, configuration ->
                assertEquals("context $contextIndex, configuration $configurationIndex", contextIndex == configurationIndex, producer.isConfigurationFromContext(configuration, context))
            }
        }
    }

    fun testProducerIgnoresFieldsOfOtherScopes() {
        val file = createModule()
        val producer = ScoutJasmineRunConfigurationProducer()
        val configuration = configurationFromContext(file.leafAt("expect"))!!.apply { testDirectory = dir("module/test/sub").path }
        mapOf(Scope.TEST to file.leafAt("expect"), Scope.FILE to file, Scope.DIRECTORY to psiDirectory("module/test/sub"), Scope.MODULE to psiDirectory("module")).forEach { (scope, element) ->
            configuration.scope = scope
            assertTrue(scope.name, producer.isConfigurationFromContext(configuration, ConfigurationContext(element)))
        }
    }

    fun testProducerIgnoresJavaSourceRoots() {
        createModule()
        myFixture.addFileToProject("module/src/main/java/org/A.java", "class A {}")
        myFixture.addFileToProject("module/src/main/js/a.js", "")
        val javaRoot = dir("module/src/main/java")
        PsiTestUtil.addSourceRoot(module, javaRoot)
        try {
            assertNull(configurationFromContext(psiDirectory("module/src/main/java")))
            assertNull(configurationFromContext(psiDirectory("module/src/main/java/org")))
            assertEquals(Scope.DIRECTORY, configurationFromContext(psiDirectory("module/src/main/js"))!!.scope)
            assertEquals(Scope.MODULE, configurationFromContext(psiDirectory("module"))!!.scope)
        } finally {
            PsiTestUtil.removeSourceRoot(module, javaRoot)
        }
    }

    private fun psiDirectory(path: String) = PsiManager.getInstance(project).findDirectory(dir(path))!!

    private fun configurationFromContext(element: PsiElement) =
        ScoutJasmineRunConfigurationProducer().createConfigurationFromContext(ConfigurationContext(element))?.configuration as? ScoutJasmineRunConfiguration

    fun testSelection() {
        val file = createModule()
        val moduleDir = dir("module")
        val moduleUrl = moduleDir.url

        val module = ScoutJasmineSpecSelection.of(project, Scope.MODULE, moduleDir, moduleDir)
        assertEmpty(module.paths)
        assertEquals(moduleUrl, module.moduleUrl)

        val directory = ScoutJasmineSpecSelection.of(project, Scope.DIRECTORY, moduleDir, dir("module/test/sub"))
        assertEquals(listOf(listOf("Other"), listOf("Outer"), listOf("Matchers")), directory.paths)

        val fileSelection = ScoutJasmineSpecSelection.of(project, Scope.FILE, moduleDir, file.virtualFile)
        assertEquals(listOf(listOf("Outer")), fileSelection.paths)

        val test = ScoutJasmineSpecSelection.of(project, Scope.TEST, moduleDir, file.virtualFile, listOf("Outer", "Inner"))
        assertEquals(listOf(listOf("Outer", "Inner")), test.paths)
        assertEquals($$"""{"paths":[["Outer","Inner"]],"moduleUrl":"$$moduleUrl"}""", test.toJson())

        assertThrows(ExecutionException::class.java) { ScoutJasmineSpecSelection.of(project, Scope.DIRECTORY, moduleDir, dir("module/src")) }
    }

    fun testSelectionOfFailedTests() {
        val moduleUrl = "file:///a"
        val spec = SMTestProxy("does something", false, ScoutJasmine.locationUrl(moduleUrl, listOf("Outer", "Inner", "does something")))
        val other = SMTestProxy("other", false, ScoutJasmine.locationUrl(moduleUrl, listOf("Other", "other")))
        val globalErrors = SMTestProxy("Global errors", false, null)
        val suite = SMTestProxy("Outer", true, ScoutJasmine.locationUrl(moduleUrl, listOf("Outer"))).apply { addChild(spec) }

        val selection = ScoutJasmineSpecSelection.ofFailedTests(listOf(suite, spec, other, globalErrors, spec), moduleUrl)!!
        assertEquals(listOf(listOf("Outer", "Inner", "does something"), listOf("Other", "other")), selection.paths)
        assertEquals(moduleUrl, selection.moduleUrl)
        assertNull(ScoutJasmineSpecSelection.ofFailedTests(listOf(globalErrors), moduleUrl))
    }

    private fun enclosingCall(location: Location<*>) = PsiTreeUtil.getParentOfType(location.psiElement, JSCallExpression::class.java, false)!!.text
}
