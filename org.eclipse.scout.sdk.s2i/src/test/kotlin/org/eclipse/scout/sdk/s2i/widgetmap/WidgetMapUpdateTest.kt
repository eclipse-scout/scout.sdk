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
package org.eclipse.scout.sdk.s2i.widgetmap

import com.intellij.notification.Notification
import com.intellij.notification.Notifications
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.service
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.search.GlobalSearchScope.fileScope
import com.intellij.psi.search.GlobalSearchScope.projectScope
import com.intellij.psi.search.SearchScope
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.JavaCodeInsightFixtureTestCase
import org.eclipse.scout.sdk.core.log.SdkConsole
import org.eclipse.scout.sdk.core.testing.CoreTestingUtils.normalizeWhitespace
import org.eclipse.scout.sdk.s2i.IdeaLogger
import java.nio.file.Files
import java.nio.file.Paths
import java.util.concurrent.ConcurrentLinkedQueue

class WidgetMapUpdateTest : JavaCodeInsightFixtureTestCase() {

    private val m_notifications = ConcurrentLinkedQueue<String>()

    override fun getTestDataPath() = Paths.get("src/test/resources/widgetmap").toAbsolutePath().toString()

    override fun setUp() {
        super.setUp()
        SdkConsole.setConsoleSpi(IdeaLogger())
        ApplicationManager.getApplication().messageBus.connect(testRootDisposable).subscribe(Notifications.TOPIC, object : Notifications {
            override fun notify(notification: Notification) {
                m_notifications.add(notification.content)
            }
        })
        myFixture.addFileToProject("package.json", """{"name": "@test/app", "version": "1.0.0", "main": "./src/index.ts", "dependencies": {"@eclipse-scout/core": "1.0.0"}}""")
    }

    override fun tearDown() {
        try {
            SdkConsole.setConsoleSpi(null)
        } finally {
            super.tearDown()
        }
    }

    fun testMapsAndDeclarationsAreCreated() {
        installPackages()
        val box = addWidget("InnerBox", "GroupBox")
        addIndex("InnerBox")
        update(fileScope(project, model(box)))
        assertContains(model(box), "export type InnerBoxWidgetMap = { 'InnerBoxField': StringField; };")
        assertContains(box, "declare widgetMap: InnerBoxWidgetMap; protected")
        assertContains(box, "InnerBoxWidgetMap}")
        assertTrue(m_notifications.toString(), m_notifications.isEmpty())
    }

    fun testDeclarationIsAddedToClassOwningTheModel() {
        installPackages()
        val box = addWidget("InnerBox", "GroupBox")
        addIndex("InnerBox")
        val otherTypes = "type Handle = {\n  visible?: boolean;\n};\n\ninterface Other {\n  a: string;\n}\n\nclass Helper {\n  b: string;\n}\n\n"
        myFixture.saveText(box, textOf(box).replace("export class", "${otherTypes}export class"))
        update(fileScope(project, box))
        assertContains(box, otherTypes)
        assertContains(box, "export class InnerBox extends GroupBox { declare widgetMap: InnerBoxWidgetMap;")
    }

    fun testUpToDateFilesAreNotWritten() {
        installPackages()
        val box = addWidget("InnerBox", "GroupBox")
        addIndex("InnerBox")
        update(projectScope(project))
        myFixture.saveText(model(box), textOf(model(box)).replace("'InnerBoxField': StringField;", "'InnerBoxField':   StringField;"))
        val stamps = listOf(box, model(box)).map { it.modificationStamp }
        update(projectScope(project))
        assertEquals(stamps, listOf(box, model(box)).map { it.modificationStamp })
    }

    fun testWhitespaceInIdIsRelevant() {
        installPackages()
        val box = addWidget("InnerBox", "GroupBox")
        addIndex("InnerBox")
        myFixture.saveText(model(box), textOf(model(box)).replace("'InnerBoxField'", "'Inner BoxField'"))
        update(projectScope(project))
        assertContains(model(box), "'Inner BoxField': StringField;")
        myFixture.saveText(model(box), textOf(model(box)).replace("id: 'Inner BoxField'", "id: 'InnerBoxField'"))
        update(projectScope(project))
        assertContains(model(box), "'InnerBoxField': StringField;")
    }

    fun testCodeOutsideOfSelectedScopeIsPreserved() {
        installPackages()
        val box = addWidget("InnerBox", "GroupBox")
        val outer = addWidget("OuterBox", "GroupBox", "InnerBox")
        addIndex("InnerBox", "OuterBox")
        val ownCode = "// own comment\nexport type OuterEvents = {\n  a: string;\n};\n\nexport const MAX = 3;\n"
        myFixture.saveText(model(outer), "${textOf(model(outer))}\nexport type OuterBoxWidgetMap = {\n  'Old': string;\n};\n\n$ownCode")
        update(fileScope(project, model(box)))
        val text = textOf(model(outer))
        assertContains(model(outer), "$ownCode\n${WidgetMapSourceEditor.GENERATED_WIDGET_MAPS_MARKER_COMMENT}\n\nexport type OuterBoxWidgetMap = {")
        assertEquals(text, 2, text.split("export type OuterBoxWidgetMap").size)
        assertFalse(text, text.contains("'Old'"))
        update(projectScope(project))
        assertEquals(text, textOf(model(outer)))
    }

    fun testMissingImportIsAdded() {
        installPackages()
        val box = addWidget("InnerBox", "GroupBox")
        addIndex("InnerBox")
        update(projectScope(project))
        val expected = textOf(box)
        myFixture.saveText(box, expected.lines().filterNot { it.startsWith("import") && it.contains("InnerBoxWidgetMap") }.joinToString("\n"))
        update(fileScope(project, box))
        assertContains(box, "InnerBoxWidgetMap}")
    }

    fun testModelsUsingChangedWidgetMapAreUpdated() {
        installPackages()
        val box = addWidget("InnerBox", "GroupBox")
        val outer = addWidget("OuterBox", "GroupBox", "InnerBox")
        val other = addWidget("OtherBox", "GroupBox")
        addIndex("InnerBox", "OuterBox", "OtherBox")
        update(fileScope(project, box))
        assertContains(model(outer), "} & InnerBoxWidgetMap;")
        assertContains(outer, "declare widgetMap: OuterBoxWidgetMap;")
        assertFalse(textOf(other).contains("widgetMap"))

        // a new entry does not affect the other models
        val outerText = textOf(outer)
        myFixture.saveText(outer, outerText.replace("declare widgetMap: OuterBoxWidgetMap;", ""))
        myFixture.saveText(model(box), textOf(model(box)).replace("id: 'InnerBoxField'", "id: 'RenamedField'"))
        update(fileScope(project, model(box)))
        assertContains(model(box), "'RenamedField': StringField;")
        assertFalse(textOf(outer).contains("widgetMap"))
    }

    fun testModelsOfSubclassesAreUpdated() {
        installPackages()
        val base = addWidget("BaseBox", "GroupBox")
        myFixture.addFileToProject("src/MiddleBox.ts", "import {BaseBox} from './index';\n\nexport class MiddleBox extends BaseBox {\n}\n")
        val leaf = addWidget("LeafBox", "MiddleBox")
        addIndex("BaseBox", "MiddleBox", "LeafBox")
        update(fileScope(project, base))
        assertContains(model(leaf), "} & BaseBoxWidgetMap;")
    }

    fun testUnusedWidgetMapIsRemoved() {
        installPackages()
        val box = addWidget("InnerBox", "GroupBox")
        addIndex("InnerBox")
        update(projectScope(project))
        myFixture.saveText(model(box), textOf(model(box)).replace("id: 'InnerBoxField',", ""))
        update(projectScope(project))
        assertFalse(textOf(model(box)).contains("InnerBoxWidgetMap"))
        assertFalse(textOf(box).contains("InnerBoxWidgetMap"))
    }

    fun testModuleWithoutInstalledPackagesIsSkipped() {
        val box = addWidget("InnerBox", "GroupBox")
        addIndex("InnerBox")
        val text = textOf(model(box)) + "\n${WidgetMapSourceEditor.GENERATED_WIDGET_MAPS_MARKER_COMMENT}\n\nexport type InnerBoxWidgetMap = {\n  'InnerBoxField': StringField;\n};\n"
        myFixture.saveText(model(box), text)
        update(projectScope(project))
        assertEquals(text, textOf(model(box)))
        assertEquals(1, m_notifications.count { it.contains("not installed") && it.contains(module.name) })
    }

    private fun installPackages() {
        myFixture.copyDirectoryToProject("scout", "node_modules/@eclipse-scout/core")
    }

    /**
     * @param child The class of a nested widget.
     */
    private fun addWidget(name: String, superClass: String, child: String = "StringField"): VirtualFile {
        val importOf: (String) -> String = { if (it == "GroupBox" || it == "StringField") "@eclipse-scout/core" else "./index" }
        myFixture.addFileToProject(
            "src/${name}Model.ts", """
            import {GroupBox} from '@eclipse-scout/core';
            import {$child} from '${importOf(child)}';

            export default () => ({
              objectType: GroupBox,
              fields: [
                {
                  id: '${name}Field',
                  objectType: $child
                }
              ]
            });

            """.trimIndent()
        )
        return myFixture.addFileToProject(
            "src/$name.ts", """
            import {$superClass} from '${importOf(superClass)}';
            import model from './${name}Model';

            export class $name extends $superClass {

              protected _jsonModel() {
                return model();
              }
            }

            """.trimIndent()
        ).virtualFile
    }

    private fun addIndex(vararg names: String) {
        val models = names.map { "${it}Model" }.filter { myFixture.tempDirFixture.getFile("src/$it.ts") != null }
        myFixture.addFileToProject("src/index.ts", (names.toList() + models).joinToString("\n") { "export * from './$it';" })
    }

    private fun model(widget: VirtualFile) = widget.parent.findChild("${widget.nameWithoutExtension}Model.ts")!!

    private fun textOf(file: VirtualFile) = Files.readString(file.toNioPath())

    private fun assertContains(file: VirtualFile, expected: String) = textOf(file).let { assertTrue(it, normalizeWhitespace(it).contains(normalizeWhitespace(expected))) }

    private fun update(scope: SearchScope) {
        val future = project.service<WidgetMapUpdater>().scheduleUpdate(scope)
        PlatformTestUtil.waitWithEventsDispatching("update not finished", { future.isDone }, 60)
        future.awaitDoneThrowingOnErrorOrCancel()
        PlatformTestUtil.dispatchAllInvocationEventsInIdeEventQueue() // deliver notifications
    }
}
