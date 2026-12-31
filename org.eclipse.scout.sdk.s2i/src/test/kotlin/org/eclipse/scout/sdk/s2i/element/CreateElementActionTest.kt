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
package org.eclipse.scout.sdk.s2i.element

import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.newvfs.ManagingFS
import com.intellij.psi.PsiClass
import com.intellij.psi.PsiDirectory
import com.intellij.testFramework.IndexingTestUtil
import com.intellij.testFramework.PlatformTestUtil
import org.eclipse.scout.sdk.core.java.model.api.IClasspathEntry
import org.eclipse.scout.sdk.core.java.model.api.IJavaEnvironment
import org.eclipse.scout.sdk.core.s.environment.IEnvironment
import org.eclipse.scout.sdk.core.s.environment.IProgress
import org.eclipse.scout.sdk.core.s.form.FormNewOperation
import org.eclipse.scout.sdk.core.s.page.PageNewOperation
import org.eclipse.scout.sdk.s2i.AbstractTestCaseWithRunningClasspathModule
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment
import org.eclipse.scout.sdk.s2i.findTypeByName
import org.eclipse.scout.sdk.s2i.form.CreateFormAction
import org.eclipse.scout.sdk.s2i.page.CreatePageAction
import org.eclipse.scout.sdk.s2i.util.SourceFolderHelper
import java.nio.file.Files
import java.nio.file.Path
import java.util.function.BiConsumer

class CreateElementActionTest : AbstractTestCaseWithRunningClasspathModule() {

    private val m_action = TestingAction()

    override fun setUp() {
        super.setUp()
        EclipseScoutBundle.elementCreationManager().operationMap.put(TestingOperation::class.java, object : ElementCreationManager.OperationStrategy<TestingOperation> {
            override var createOperationFunc: (IJavaEnvironment) -> TestingOperation = { TestingOperation(Path.of(myFixture.tempDirPath)) }
            override var prepareOperationFuncList: MutableList<(TestingOperation, String, String?, SourceFolderHelper) -> Unit> = mutableListOf({ op, elementName, pkg, _ ->
                op.name = elementName
                op.pkg = pkg
            })
        })
    }

    override fun tearDown() {
        try {
            EclipseScoutBundle.elementCreationManager().operationMap.remove(TestingOperation::class.java)
        } finally {
            super.tearDown()
        }
    }

    fun testPackage() {
        val root = directory("")
        val pck = directory("pck")
        assertEquals("", m_action.packageFor(root, "Name"))
        assertEquals("inner", m_action.packageFor(root, "inner.Name"))
        assertEquals("pck", m_action.packageFor(pck, "Name"))
        assertEquals("pck.a.b", m_action.packageFor(pck, "a.b.Name"))
    }

    fun testValidation() {
        val root = directory("")
        assertEquals(message("no.package.for.element"), m_action.validate(root, "Name"))
        assertNull(m_action.validate(root, "inner.Name"))
        assertNull(m_action.validate(directory("pck"), "Name"))
        assertEquals(message("invalid.java.qualified.name"), m_action.validate(root, "not valid"))
    }

    fun testExistingFilesAreNotOverwritten() {
        val dir = directory("pck")
        createAndWait(dir, "Name")
        assertEquals("pck.Name", content("pck/Name.java"))
        assertEquals("pck.Name", content("pck/NameTest.java"))

        myFixture.addFileToProject("pck/OtherTest.java", "existing")
        createAndWait(dir, "Other")
        assertEquals("existing", content("pck/OtherTest.java"))
        assertFalse(Files.exists(Path.of(myFixture.tempDirPath, "pck/Other.java")))
    }

    fun testExistingServiceIsExtended() {
        myFixture.addFileToProject("pck/shared/IPersonService.java", "package pck.shared;\npublic interface IPersonService {\n  void existing();\n}")
        myFixture.addFileToProject("pck/server/PersonService.java", "package pck.server;\nimport pck.shared.IPersonService;\npublic class PersonService implements IPersonService {\n  @Override\n  public void existing() {\n  }\n}")

        createInSingleModule(CreatePageAction(), PageNewOperation::class.java, "pck/client/PersonTablePage.java") { op, sourceFolder ->
            op.clientSourceFolder = sourceFolder
            op.sharedSourceFolder = sourceFolder
            op.serverSourceFolder = sourceFolder
            op.pageDataSourceFolder = sourceFolder
            op.superType = "org.eclipse.scout.rt.client.ui.desktop.outline.pages.AbstractPageWithTable"
        }
        assertServiceContains("existing(", "getPersonTableData(")

        createInSingleModule(CreateFormAction(), FormNewOperation::class.java, "pck/client/PersonForm.java") { op, sourceFolder ->
            op.clientSourceFolder = sourceFolder
            op.sharedSourceFolder = sourceFolder
            op.serverSourceFolder = sourceFolder
            op.formDataSourceFolder = sourceFolder
            op.superType = "org.eclipse.scout.rt.client.ui.form.AbstractForm"
            op.isCreateFormData = true
            op.isCreateOrAppendService = true
        }
        assertServiceContains("existing(", "getPersonTableData(", "prepareCreate(")
    }

    private fun assertServiceContains(vararg methods: String) {
        for (service in listOf("pck/shared/IPersonService.java", "pck/server/PersonService.java")) {
            val content = content(service)
            methods.forEach { assertTrue("$it is missing in $content", content.contains(it)) }
        }
    }

    /**
     * Executes the [action] with all tiers in the same source folder.
     */
    private fun <OP : BiConsumer<IEnvironment, IProgress>> createInSingleModule(action: CreateElementAction<OP>, operationClass: Class<OP>, expectedFile: String, prepareOperation: (OP, IClasspathEntry) -> Unit) {
        val prepareFunctions = EclipseScoutBundle.elementCreationManager().operationMap.get(operationClass)!!.prepareOperationFuncList
        val prepareFunction = { op: OP, _: String, _: String?, helper: SourceFolderHelper -> prepareOperation(op, helper.classpathEntry()!!) }
        val createElement = CreateElementAction::class.java.getDeclaredMethod("createElement", PsiDirectory::class.java, String::class.java)
        createElement.isAccessible = true
        action.templatePresentation.description = "Create test element"
        prepareFunctions.add(prepareFunction)
        try {
            createElement.invoke(action, directory("pck/client"), "Person")
            PlatformTestUtil.waitWithEventsDispatching("File '$expectedFile' not created", { myFixture.tempDirFixture.getFile(expectedFile) != null }, 20)
        } finally {
            prepareFunctions.remove(prepareFunction)
        }
    }

    fun testOpenInEditor() {
        directory("pck")
        IdeaEnvironment.callInIdeaEnvironment(project, "Create type") { env, progress ->
            env.writeResource("package pck; public class ToOpen {}", Path.of(myFixture.tempDirPath, "pck/ToOpen.java"), progress)
        }.thenAccept { m_action.openInEditor(project) { module.findTypeByName("pck.ToOpen") } }
        PlatformTestUtil.waitWithEventsDispatching("Editor not opened", { FileEditorManager.getInstance(project).openFiles.any { it.name == "ToOpen.java" } }, 20)
    }

    private fun createAndWait(dir: PsiDirectory, name: String) {
        m_action.completed = false
        m_action.create(dir, name)
        PlatformTestUtil.waitWithEventsDispatching("Element creation not completed", { m_action.completed }, 60)
    }

    private fun content(path: String): String {
        ManagingFS.getInstance().flushPendingUpdates() // the virtual file system writes to the disk with a delay
        return Files.readString(Path.of(myFixture.tempDirPath, path)).trim()
    }

    private fun directory(path: String): PsiDirectory {
        val dir = myFixture.tempDirFixture.findOrCreateDir(path)
        IndexingTestUtil.waitUntilIndexesAreReady(project)
        return psiManager.findDirectory(dir)!!
    }

    private class TestingOperation(val root: Path) : BiConsumer<IEnvironment, IProgress> {
        var name = ""
        var pkg: String? = null

        override fun accept(env: IEnvironment, progress: IProgress) {
            val dir = root.resolve(pkg!!.replace('.', '/'))
            env.writeResource("$pkg.$name", dir.resolve("$name.java"), progress)
            env.writeResource("$pkg.$name", dir.resolve("${name}Test.java"), progress)
        }
    }

    private class TestingAction : CreateElementAction<TestingOperation>() {
        @Volatile
        var completed = false

        init {
            templatePresentation.description = "Create test element"
        }

        fun packageFor(dir: PsiDirectory, name: String) = targetPackage(dir, name)

        fun validate(dir: PsiDirectory, name: String) = validateInput(dir, name)

        fun create(dir: PsiDirectory, name: String) = createElement(dir, name)

        override fun validateSourceFolderHelper(sourceFolderHelper: SourceFolderHelper, dir: PsiDirectory) = true

        override fun operationClass() = TestingOperation::class.java

        override fun psiClassToOpen(op: TestingOperation): () -> PsiClass? = { null }

        fun openInEditor(project: Project, psiSupplier: () -> PsiClass?) = super.openPsiInEditorLater(project, psiSupplier)

        override fun openPsiInEditorLater(project: Project, psiSupplier: () -> PsiClass?) {
            completed = true
        }
    }
}
