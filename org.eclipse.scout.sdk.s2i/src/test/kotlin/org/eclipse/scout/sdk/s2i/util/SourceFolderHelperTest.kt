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

import com.intellij.openapi.module.Module
import com.intellij.openapi.module.ModuleManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ContentEntry
import com.intellij.openapi.roots.ModuleRootManager
import com.intellij.openapi.roots.ModuleRootModel
import com.intellij.openapi.roots.ProjectRootManager
import com.intellij.openapi.roots.SourceFolder
import com.intellij.openapi.vfs.VirtualFile
import org.eclipse.scout.sdk.core.java.ISourceFolders
import org.eclipse.scout.sdk.core.java.model.api.IClasspathEntry
import org.eclipse.scout.sdk.core.s.IScoutSourceFolders
import org.eclipse.scout.sdk.core.s.util.ITier
import org.eclipse.scout.sdk.core.s.util.ScoutTier
import org.jetbrains.jps.model.java.JavaSourceRootType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

class SourceFolderHelperTest {

    private val m_project = mock(Project::class.java, "project")
    private val m_moduleManager = mock(ModuleManager::class.java, "moduleManager")
    private val m_projectRootManager = mock(ProjectRootManager::class.java, "projectRootManager")

    private val m_classpathEntries = HashMap<VirtualFile, IClasspathEntry>()
    private val m_findClasspathEntry: (VirtualFile?) -> IClasspathEntry? = { m_classpathEntries[it] }
    private val m_tiers = HashMap<Module, ITier<*>?>()
    private val m_tierOfModule: (Module) -> ITier<*>? = { m_tiers[it] }

    private lateinit var m_noScout: TestModule
    private lateinit var m_uiHtml: TestModule
    private lateinit var m_client: TestModule
    private lateinit var m_shared: TestModule
    private lateinit var m_server: TestModule
    private lateinit var m_clientTest: TestModule
    private lateinit var m_sharedTest: TestModule
    private lateinit var m_serverTest: TestModule
    private lateinit var m_subClient: TestModule
    private lateinit var m_subShared: TestModule
    private lateinit var m_subServer: TestModule
    private lateinit var m_subSubClient: TestModule
    private lateinit var m_subSubShared: TestModule
    private lateinit var m_subSubServer: TestModule

    @BeforeEach
    fun setUp() {
        `when`(m_project.getService(same(ModuleManager::class.java))).thenAnswer { m_moduleManager }
        `when`(m_project.getService(same(ProjectRootManager::class.java))).thenAnswer { m_projectRootManager }

        m_noScout = TestModule("source.folder.helper.no.scout", null)

        m_uiHtml = TestModule("source.folder.helper.ui.html", ScoutTier.HtmlUi)
        m_client = TestModule("source.folder.helper.client", ScoutTier.Client)
        m_shared = TestModule("source.folder.helper.shared", ScoutTier.Shared, withGenerated = true)
        m_server = TestModule("source.folder.helper.server", ScoutTier.Server)

        m_clientTest = TestModule("source.folder.helper.client.test", ScoutTier.Client, withTest = true)
        m_sharedTest = TestModule("source.folder.helper.shared.test", ScoutTier.Shared, withTest = true)
        m_serverTest = TestModule("source.folder.helper.server.test", ScoutTier.Server, withTest = true)

        m_subClient = TestModule("source.folder.helper.submodule.client", ScoutTier.Client, withTest = true)
        m_subShared = TestModule("source.folder.helper.submodule.shared", ScoutTier.Shared, withTest = true, withGenerated = true)
        m_subServer = TestModule("source.folder.helper.submodule.server", ScoutTier.Server, withTest = true)

        m_subSubClient = TestModule("source.folder.helper.submodule.specific.client", ScoutTier.Client, withTest = true)
        m_subSubShared = TestModule("source.folder.helper.submodule.specific.shared", ScoutTier.Shared, withTest = true)
        m_subSubServer = TestModule("source.folder.helper.submodule.specific.server", ScoutTier.Server, withTest = true)

        m_uiHtml.dependsOn(m_client, m_shared)
        m_client.dependsOn(m_shared)
        m_server.dependsOn(m_shared)
        m_clientTest.dependsOn(m_client, m_shared, m_sharedTest)
        m_sharedTest.dependsOn(m_shared)
        m_serverTest.dependsOn(m_shared, m_server, m_sharedTest)
        m_subClient.dependsOn(m_client, m_shared, m_subShared)
        m_subShared.dependsOn(m_shared)
        m_subServer.dependsOn(m_shared, m_subShared)
        m_subSubClient.dependsOn(m_client, m_shared, m_subClient, m_subShared, m_subSubShared)
        m_subSubShared.dependsOn(m_shared, m_subShared)
        m_subSubServer.dependsOn(m_shared, m_server, m_subShared, m_subServer, m_subSubShared)

        m_client.hasDependents(m_uiHtml, m_clientTest, m_subClient, m_subSubClient)
        m_shared.hasDependents(
            m_uiHtml, m_client, m_server,
            m_clientTest, m_sharedTest, m_serverTest,
            m_subClient, m_subShared, m_subServer,
            m_subSubClient, m_subSubShared, m_subSubServer
        )
        m_server.hasDependents(m_serverTest, m_subServer, m_subSubServer)
        m_sharedTest.hasDependents(m_clientTest, m_serverTest)
        m_subClient.hasDependents(m_subSubClient)
        m_subShared.hasDependents(m_subClient, m_subServer, m_subSubClient, m_subSubShared, m_subSubServer)
        m_subServer.hasDependents(m_subSubServer)
        m_subSubShared.hasDependents(m_subSubClient, m_subSubServer)
    }

    @Test
    fun testFindClosestSourceFolderDependency() {
        fun find(start: TestSourceFolder, tier: ITier<*>, test: Boolean) =
            SourceFolderHelper.findClosestSourceFolderDependency(start.sourceFolder, tier, test, m_project, m_tierOfModule, m_findClasspathEntry)

        assertNull(find(m_noScout.main, ScoutTier.Client, false))
        assertEquals(m_client.main.pair(), find(m_uiHtml.main, ScoutTier.Client, false))
        assertEquals(m_shared.main.pair(), find(m_client.main, ScoutTier.Shared, false))
        assertEquals(m_server.main.pair(), find(m_serverTest.test(), ScoutTier.Server, false))
        assertEquals(m_sharedTest.test().pair(), find(m_serverTest.test(), ScoutTier.Shared, true))
        assertEquals(m_client.main.pair(), find(m_subClient.main, ScoutTier.Client, false))
        assertEquals(m_subSubShared.main.pair(), find(m_subSubServer.main, ScoutTier.Shared, false))
        assertEquals(m_subServer.test().pair(), find(m_subSubServer.main, ScoutTier.Server, true))
    }

    @Test
    fun testFindClosestDependentSourceFolder() {
        fun find(start: TestSourceFolder, tier: ITier<*>, test: Boolean) =
            SourceFolderHelper.findClosestDependentSourceFolder(start.sourceFolder, tier, test, m_project, m_tierOfModule, m_findClasspathEntry)

        assertNull(find(m_noScout.main, ScoutTier.Client, false))
        assertEquals(m_uiHtml.main.pair(), find(m_client.main, ScoutTier.HtmlUi, false))
        assertEquals(m_client.main.pair(), find(m_shared.main, ScoutTier.Client, false))
        assertEquals(m_serverTest.main.pair(), find(m_server.main, ScoutTier.Server, false))
        assertEquals(m_serverTest.test().pair(), find(m_server.main, ScoutTier.Server, true))
        assertEquals(m_subSubClient.main.pair(), find(m_subClient.main, ScoutTier.Client, false))
        assertEquals(m_subSubServer.main.pair(), find(m_subSubShared.main, ScoutTier.Server, false))
        assertEquals(m_subSubServer.test().pair(), find(m_subServer.main, ScoutTier.Server, true))
    }

    @Test
    fun testStartFromSourceFolder() {
        assertHelperNoScout(m_noScout.main)

        assertHelper(m_client.main, ScoutTier.Client)
        assertHelper(m_shared.main, ScoutTier.Shared)
        assertHelper(m_shared.generated(), ScoutTier.Shared)
        assertHelper(m_server.main, ScoutTier.Server)

        assertHelper(m_clientTest.main, ScoutTier.Client, startInTestModule = true)
        assertHelper(m_sharedTest.main, ScoutTier.Shared, startInTestModule = true)
        assertHelper(m_serverTest.main, ScoutTier.Server, startInTestModule = true)

        assertHelperInSubModule(m_subClient.main, ScoutTier.Client, m_subClient, m_subShared, m_subServer, m_subShared.generated())
        assertHelperInSubModule(m_subShared.main, ScoutTier.Shared, m_subClient, m_subShared, m_subServer, m_subShared.generated())
        assertHelperInSubModule(m_subShared.generated(), ScoutTier.Shared, m_subClient, m_subShared, m_subServer, m_subShared.generated())
        assertHelperInSubModule(m_subServer.main, ScoutTier.Server, m_subClient, m_subShared, m_subServer, m_subShared.generated())

        assertHelperInSubModule(m_subSubClient.main, ScoutTier.Client, m_subSubClient, m_subSubShared, m_subSubServer, null)
        assertHelperInSubModule(m_subSubShared.main, ScoutTier.Shared, m_subSubClient, m_subSubShared, m_subSubServer, null)
        assertHelperInSubModule(m_subSubServer.main, ScoutTier.Server, m_subSubClient, m_subSubShared, m_subSubServer, null)
    }

    private fun helper(start: TestSourceFolder) = SourceFolderHelper(m_project, start.sourceFolder, m_tierOfModule, m_findClasspathEntry)

    private fun assertHelperNoScout(start: TestSourceFolder) {
        val helper = helper(start)
        assertEquals(start.classpathEntry, helper.classpathEntry())
        assertNull(helper.tier())

        assertNull(helper.sourceFolder(ScoutTier.Client))
        assertNull(helper.testSourceFolder(ScoutTier.Client))
        assertNull(helper.mainTestSourceFolder(ScoutTier.Client))
        assertNull(helper.generatedSourceFolder(ScoutTier.Shared))
    }

    private fun assertHelper(start: TestSourceFolder, tier: ITier<*>, startInTestModule: Boolean = false) {
        val helper = helper(start)
        assertEquals(start.classpathEntry, helper.classpathEntry())
        assertEquals(tier, helper.tier())

        assertEquals((if (startInTestModule) m_clientTest else m_client).main.classpathEntry, helper.sourceFolder(ScoutTier.Client))
        assertEquals(m_clientTest.test().classpathEntry, helper.testSourceFolder(ScoutTier.Client))
        assertEquals(m_clientTest.main.classpathEntry, helper.mainTestSourceFolder(ScoutTier.Client))

        assertEquals((if (startInTestModule) m_sharedTest else m_shared).main.classpathEntry, helper.sourceFolder(ScoutTier.Shared))
        assertEquals(if (startInTestModule) null else m_shared.generated().classpathEntry, helper.generatedSourceFolder(ScoutTier.Shared))
        assertEquals(m_sharedTest.test().classpathEntry, helper.testSourceFolder(ScoutTier.Shared))
        assertEquals(m_sharedTest.main.classpathEntry, helper.mainTestSourceFolder(ScoutTier.Shared))

        assertEquals((if (startInTestModule) m_serverTest else m_server).main.classpathEntry, helper.sourceFolder(ScoutTier.Server))
        assertEquals(m_serverTest.test().classpathEntry, helper.testSourceFolder(ScoutTier.Server))
        assertEquals(m_serverTest.main.classpathEntry, helper.mainTestSourceFolder(ScoutTier.Server))
    }

    private fun assertHelperInSubModule(start: TestSourceFolder, tier: ITier<*>, client: TestModule, shared: TestModule, server: TestModule, generated: TestSourceFolder?) {
        val helper = helper(start)
        assertEquals(start.classpathEntry, helper.classpathEntry())
        assertEquals(tier, helper.tier())

        assertEquals(client.main.classpathEntry, helper.sourceFolder(ScoutTier.Client))
        assertEquals(client.test().classpathEntry, helper.testSourceFolder(ScoutTier.Client))
        assertEquals(client.main.classpathEntry, helper.mainTestSourceFolder(ScoutTier.Client))

        assertEquals(shared.main.classpathEntry, helper.sourceFolder(ScoutTier.Shared))
        assertEquals(generated?.classpathEntry, helper.generatedSourceFolder(ScoutTier.Shared))
        assertEquals(shared.test().classpathEntry, helper.testSourceFolder(ScoutTier.Shared))
        assertEquals(shared.main.classpathEntry, helper.mainTestSourceFolder(ScoutTier.Shared))

        assertEquals(server.main.classpathEntry, helper.sourceFolder(ScoutTier.Server))
        assertEquals(server.test().classpathEntry, helper.testSourceFolder(ScoutTier.Server))
        assertEquals(server.main.classpathEntry, helper.mainTestSourceFolder(ScoutTier.Server))
    }

    /**
     * Kotlin capable same function which does not return null to fulfill the Kotlin not-nullable type checks
     */
    private fun <T> same(value: T): T = ArgumentMatchers.same(value) ?: value

    private class TestSourceFolder(val sourceFolder: SourceFolder, val classpathEntry: IClasspathEntry) {
        fun pair() = sourceFolder to classpathEntry
    }

    /**
     * Mocked [Module] with a main source folder and optional test and generated source folders.
     */
    private inner class TestModule(name: String, tier: ITier<*>?, withTest: Boolean = false, withGenerated: Boolean = false) {
        val module: Module = mock(Module::class.java, name)
        private val m_moduleRootManager = mock(ModuleRootManager::class.java, "$name - ModuleRootManager")
        private val m_contentEntry = mock(ContentEntry::class.java, "$name - ContentEntry")
        private val m_sourceFolders = ArrayList<SourceFolder>()
        private var m_dependencies = emptyArray<Module>()
        private var m_dependents = emptyList<Module>()

        val main: TestSourceFolder
        private val m_test: TestSourceFolder?
        private val m_generated: TestSourceFolder?

        init {
            m_tiers[module] = tier
            `when`(module.project).thenAnswer { m_project }
            `when`(module.name).thenAnswer { name }

            val rootModel = mock(ModuleRootModel::class.java, "$name - ModuleRootModel")
            `when`(rootModel.module).thenAnswer { module }
            `when`(m_contentEntry.rootModel).thenAnswer { rootModel }
            `when`(m_contentEntry.sourceFolders).thenAnswer { m_sourceFolders.toTypedArray() }

            @Suppress("JetBrainsInternalApiUsage")
            `when`(m_projectRootManager.getModuleRootManager(same(module))).thenAnswer { m_moduleRootManager }
            `when`(m_moduleRootManager.contentEntries).thenAnswer { arrayOf(m_contentEntry) }
            `when`(m_moduleRootManager.dependencies).thenAnswer { m_dependencies }
            `when`(m_moduleManager.getModuleDependentModules(same(module))).thenAnswer { m_dependents }

            main = createSourceFolder(name, ISourceFolders.MAIN_JAVA_SOURCE_FOLDER, false)
            m_test = if (withTest) createSourceFolder(name, ISourceFolders.TEST_JAVA_SOURCE_FOLDER, true) else null
            m_generated = if (withGenerated) createSourceFolder(name, IScoutSourceFolders.GENERATED_SOURCE_FOLDER, false) else null
        }

        fun test() = m_test ?: throw IllegalStateException("${module.name} has no test source folder")

        fun generated() = m_generated ?: throw IllegalStateException("${module.name} has no generated source folder")

        fun dependsOn(vararg modules: TestModule) {
            m_dependencies = modules.map { it.module }.toTypedArray()
        }

        fun hasDependents(vararg modules: TestModule) {
            m_dependents = modules.map { it.module }
        }

        private fun createSourceFolder(moduleName: String, path: String, test: Boolean): TestSourceFolder {
            val displayName = "$moduleName/$path"
            val file = mock(VirtualFile::class.java, "$displayName - VirtualFile")
            `when`(file.path).thenAnswer { displayName }

            val sourceFolder = mock(SourceFolder::class.java, displayName)
            `when`(sourceFolder.rootType).thenAnswer { if (test) JavaSourceRootType.TEST_SOURCE else JavaSourceRootType.SOURCE }
            `when`(sourceFolder.isTestSource).thenAnswer { test }
            `when`(sourceFolder.contentEntry).thenAnswer { m_contentEntry }
            `when`(sourceFolder.file).thenAnswer { file }
            m_sourceFolders.add(sourceFolder)

            val classpathEntry = mock(IClasspathEntry::class.java, "$displayName - ClasspathEntry")
            m_classpathEntries[file] = classpathEntry
            return TestSourceFolder(sourceFolder, classpathEntry)
        }
    }
}
