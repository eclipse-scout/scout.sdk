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
package org.eclipse.scout.sdk.s2i.nls.inspection

import com.intellij.analysis.AnalysisScope
import com.intellij.codeInspection.CommonProblemDescriptor
import com.intellij.codeInspection.InspectionManager
import com.intellij.codeInspection.ProblemDescriptionsProcessor
import com.intellij.codeInspection.reference.RefEntity
import com.intellij.openapi.roots.ModuleRootModificationUtil
import com.intellij.openapi.roots.OrderEnumerator
import com.intellij.openapi.util.io.IoTestUtil
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.testFramework.IndexingTestUtil
import com.intellij.testFramework.PlatformTestUtil
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.eclipse.scout.sdk.s2i.findTypesByName
import org.eclipse.scout.sdk.s2i.nls.AbstractTranslationFileTest
import org.eclipse.scout.sdk.s2i.refreshTempDir
import java.nio.file.Files
import java.nio.file.Path

class UnusedTranslationInspectionTest : AbstractTranslationFileTest() {

    fun testFindsAndRemovesUnusedKeysOnly() {
        createTranslations("usedKey=a\nunusedKey=b\notherUnusedKey=c\n")
        myFixture.addClass("package texts; class User { String s = org.eclipse.scout.rt.platform.text.TEXTS.get(\"usedKey\"); }")
        IndexingTestUtil.waitUntilIndexesAreReady(project)

        val problems = runInspection()
        assertEquals(setOf("unusedKey", "otherUnusedKey").map { message("translation.x.not.used", it) }.toSet(), problems.map { it.descriptionTemplate }.toSet())

        var viewsRefreshed = false
        val quickFix = problems.first().fixes!!.first() as RemoveUnusedTranslationQuickFix
        assertFalse(quickFix.startInWriteAction())
        quickFix.applyFix(project, problems, emptyList()) { viewsRefreshed = true }
        PlatformTestUtil.waitWithEventsDispatching("Quick fix not completed", { viewsRefreshed }, 20)
        assertEquals(setOf("usedKey"), storedKeys())
    }

    fun testUnusedKeyInSeveralStores() {
        createTranslations("unusedKey=a\n")
        myFixture.addFileToProject("other/Texts.properties", "unusedKey=b\n")
        myFixture.addClass(
            """
            package other;
            public class OtherTextProviderService extends org.eclipse.scout.rt.platform.text.AbstractDynamicNlsTextProviderService {
              @Override
              public String getDynamicNlsBaseName() {
                return "other.Texts";
              }
            }
            """.trimIndent()
        )
        IndexingTestUtil.waitUntilIndexesAreReady(project)
        val stores = runInspection().map { (it.fixes!!.single() as RemoveUnusedTranslationQuickFix).store.service().type().name() }
        assertEquals(setOf("texts.MyTextProviderService", "other.OtherTextProviderService"), stores.toSet())
        assertEquals(2, stores.size)
    }

    fun testKeyIsReportedOnceWithSeveralScoutVersions() {
        createTranslations("unusedKey=a\n")
        val platformJar = OrderEnumerator.orderEntries(module).classes().pathsList.pathList.first { it.contains("org.eclipse.scout.rt.platform-") }
        val otherVersion = Files.copy(Path.of(platformJar), Path.of(myFixture.tempDirPath, "other-version.jar"))
        refreshTempDir(myFixture)
        ModuleRootModificationUtil.addModuleLibrary(module, VfsUtil.getUrlForLibraryRoot(otherVersion))
        IndexingTestUtil.waitUntilIndexesAreReady(project)
        assertEquals(2, project.findTypesByName("org.eclipse.scout.rt.platform.text.AbstractDynamicNlsTextProviderService").count())
        assertEquals(listOf(message("translation.x.not.used", "unusedKey")), runInspection().map { it.descriptionTemplate })
    }

    fun testUnreadableFileIsSkipped() {
        if (!IoTestUtil.isSymLinkCreationSupported) return // requires special privileges on Windows
        createTranslations("unusedKey=a\n")
        val link = Path.of(myFixture.tempDirPath, "broken.js")
        Files.createSymbolicLink(link, link.resolveSibling("missing.js"))
        refreshTempDir(myFixture)
        assertEquals(listOf(message("translation.x.not.used", "unusedKey")), runInspection().map { it.descriptionTemplate })
    }

    private fun runInspection(): Array<CommonProblemDescriptor> {
        val problems = ArrayList<CommonProblemDescriptor>()
        val processor = object : ProblemDescriptionsProcessor {
            override fun addProblemElement(refEntity: RefEntity?, vararg descriptors: CommonProblemDescriptor) {
                problems.addAll(descriptors)
            }
        }
        val inspectionManager = InspectionManager.getInstance(project)
        UnusedTranslationInspection().runInspection(AnalysisScope(project), inspectionManager, inspectionManager.createNewGlobalContext(), processor)
        return problems.toTypedArray()
    }
}
