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
package org.eclipse.scout.sdk.s2i.dataobject

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.WriteAction
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.search.DelegatingGlobalSearchScope
import com.intellij.psi.search.GlobalSearchScope.fileScope
import com.intellij.psi.search.GlobalSearchScope.projectScope
import com.intellij.psi.search.SearchScope
import com.intellij.testFramework.PlatformTestUtil
import org.eclipse.scout.sdk.s2i.AbstractTestCaseWithRunningClasspathModule
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.dataObjectManager
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class DataObjectManagerTest : AbstractTestCaseWithRunningClasspathModule() {

    fun testOutdatedMethodsAreUpdated() {
        val file = addDataObject("SampleDo", "DoEntity", "name")
        update(fileScope(project, file))
        val updated = textOf(file)
        assertTrue(updated, updated.contains("SampleDo withName(String name)"))

        myFixture.saveText(file, updated.replace("SampleDo withName(String name)", "SampleDo withName(String old)"))
        update(fileScope(project, file))
        assertEquals(updated, textOf(file))
    }

    fun testScopeIsEvaluatedInReadAction() {
        val file = addDataObject("SampleDo", "DoEntity", "name")
        val withoutReadAccess = AtomicBoolean()
        update(object : DelegatingGlobalSearchScope(fileScope(project, file)) {
            override fun contains(file: VirtualFile): Boolean {
                if (!ApplicationManager.getApplication().isReadAccessAllowed) withoutReadAccess.set(true)
                return super.contains(file)
            }
        })
        assertFalse(withoutReadAccess.get())
        assertTrue(textOf(file).contains("SampleDo withName(String name)"))
    }

    fun testUpToDateFileIsNotWritten() {
        val file = addDataObject("SampleDo", "DoEntity", "name")
        update(fileScope(project, file))
        val updated = textOf(file)
        val differentFormat = updated.replace("return doValue(\"name\");", "return   doValue(  \"name\"  );")
        assertFalse(differentFormat == updated)
        myFixture.saveText(file, differentFormat)

        val stamp = file.modificationStamp
        update(fileScope(project, file))
        assertEquals(stamp, file.modificationStamp)
        assertEquals(differentFormat, textOf(file))
    }

    fun testSubclassesAreUpdated() {
        val base = addDataObject("BaseDo", "DoEntity", "base")
        val middle = addDataObject("MiddleDo", "BaseDo", "middle")
        val leaf = addDataObject("LeafDo", "MiddleDo", "leaf")
        val other = addDataObject("OtherDo", "DoEntity", "other")
        val otherText = textOf(other)
        update(fileScope(project, base))

        assertEquals(0, count(base, "@Override"))
        assertInherited(middle, "MiddleDo", "Base")
        assertInherited(leaf, "LeafDo", "Base", "Middle")
        assertEquals(otherText, textOf(other))

        myFixture.saveText(base, textOf(base).replace("DoValue<String> base()", "DoValue<String> renamed()").replace("doValue(\"base\")", "doValue(\"renamed\")"))
        update(fileScope(project, base))
        assertInherited(middle, "MiddleDo", "Renamed")
        assertInherited(leaf, "LeafDo", "Renamed", "Middle")
        assertFalse(textOf(leaf).contains("withBase"))
    }

    fun testSubclassInSameFile() {
        val file = myFixture.addFileToProject(
            "OuterDo.java", """
            import org.eclipse.scout.rt.dataobject.DoEntity;
            import org.eclipse.scout.rt.dataobject.DoValue;

            public class OuterDo extends DoEntity {
              public DoValue<String> name() {
                return doValue("name");
              }

              public static class InnerDo extends OuterDo {
              }
            }
            """.trimIndent()
        ).virtualFile
        update(projectScope(project))
        assertInherited(file, "InnerDo", "Name")

        val updated = textOf(file)
        update(projectScope(project))
        assertEquals(updated, textOf(file))
    }

    fun testSubclassesOfInnerClassAreUpdated() {
        val outer = myFixture.addFileToProject(
            "Outer.java", """
            import org.eclipse.scout.rt.dataobject.DoEntity;
            import org.eclipse.scout.rt.dataobject.DoValue;

            public class Outer {
              public static class InnerDo extends DoEntity {
                public DoValue<String> name() {
                  return doValue("name");
                }
              }
            }
            """.trimIndent()
        ).virtualFile
        val sub = addDataObject("SubDo", "Outer.InnerDo", "sub")
        update(fileScope(project, outer))
        assertTrue(textOf(outer), textOf(outer).contains("InnerDo withName(String name)"))
        assertInherited(sub, "SubDo", "Name")
    }

    fun testUnsavedChangeIsNotLost() {
        val file = addDataObject("SampleDo", "DoEntity", "name")
        val document = FileDocumentManager.getInstance().getDocument(file)!!
        WriteCommandAction.runWriteCommandAction(project) { document.insertString(document.textLength, "// typed") }
        update(fileScope(project, file))
        val text = textOf(file)
        assertTrue(text, text.contains("// typed") && text.contains("SampleDo withName(String name)"))
    }

    fun testWindowsLineSeparatorsArePreserved() {
        val file = addDataObject("SampleDo", "DoEntity", "name")
        val source = textOf(file).replaceFirst("{\n", "{\n  private static final String TEXT = \"\"\"\n    a\n    b\"\"\";\n\n")
        WriteAction.run<RuntimeException> { file.setBinaryContent(source.replace("\n", "\r\n").toByteArray()) }
        update(fileScope(project, file))
        val updated = Files.readString(file.toNioPath())
        assertTrue(updated, updated.contains("SampleDo withName(String name)"))
        assertFalse(updated.replace("\r\n", "").contains('\n'))

        val stamp = file.modificationStamp
        update(fileScope(project, file))
        assertEquals(stamp, file.modificationStamp)
    }

    fun testDataObjectAfterPackagePrivateClass() {
        val file = myFixture.addFileToProject(
            "SampleDo.java", """
            import org.eclipse.scout.rt.dataobject.DoEntity;
            import org.eclipse.scout.rt.dataobject.DoValue;

            class Helper {
            }

            public class SampleDo extends DoEntity {
              public DoValue<String> name() {
                return doValue("name");
              }
            }
            """.trimIndent()
        ).virtualFile
        update(fileScope(project, file))
        assertTrue(textOf(file), textOf(file).contains("SampleDo withName(String name)"))
    }

    /**
     * Asserts that the chained setters of inherited attributes override the ones of the super class and that no getters are created for them.
     */
    private fun assertInherited(file: VirtualFile, type: String, vararg attributes: String) {
        val text = textOf(file)
        attributes.forEach {
            assertTrue(text, Regex("@Override\\s+(@Generated\\([^)]*\\)\\s+)?public $type with$it\\(").containsMatchIn(text) || Regex("@Generated\\([^)]*\\)\\s+@Override\\s+public $type with$it\\(").containsMatchIn(text))
        }
        assertEquals(text, attributes.size, count(file, "@Override"))
    }

    private fun count(file: VirtualFile, text: String) = textOf(file).split(text).size - 1

    private fun addDataObject(name: String, superClass: String, attribute: String): VirtualFile = myFixture.addFileToProject(
        "$name.java", """
        import org.eclipse.scout.rt.dataobject.DoEntity;
        import org.eclipse.scout.rt.dataobject.DoValue;

        public class $name extends $superClass {
          public DoValue<String> $attribute() {
            return doValue("$attribute");
          }
        }
        """.trimIndent()
    ).virtualFile

    private fun update(scope: SearchScope) {
        val future = dataObjectManager(project).scheduleConvenienceMethodsUpdate(scope)
        PlatformTestUtil.waitWithEventsDispatching("Update did not finish", { future.isDone }, 60)
        future.get(1, TimeUnit.SECONDS)
        PsiDocumentManager.getInstance(project).commitAllDocuments()
    }

    private fun textOf(file: VirtualFile) = myFixture.psiManager.findFile(file)!!.text
}
