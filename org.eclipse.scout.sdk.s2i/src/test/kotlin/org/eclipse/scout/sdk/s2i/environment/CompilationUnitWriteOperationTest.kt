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
package org.eclipse.scout.sdk.s2i.environment

import com.intellij.lang.ImportOptimizer
import com.intellij.lang.LanguageImportStatements
import com.intellij.lang.java.JavaLanguage
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.WriteAction
import com.intellij.openapi.editor.Document
import com.intellij.openapi.fileEditor.FileDocumentManagerListener
import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.JavaPsiFacade
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiFile
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.JavaCodeInsightFixtureTestCase
import org.eclipse.scout.sdk.core.java.model.CompilationUnitInfo
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class CompilationUnitWriteOperationTest : JavaCodeInsightFixtureTestCase() {

    /**
     * The first attempt is interrupted by a write action after the content has been modified.
     */
    fun testInterruptedFormattingStartsWithOriginalSource() {
        val attempts = AtomicInteger()
        LanguageImportStatements.INSTANCE.addExplicitExtension(JavaLanguage.INSTANCE, object : ImportOptimizer {
            override fun supports(file: PsiFile) = true

            override fun processFile(file: PsiFile) = Runnable {
                file.add(JavaPsiFacade.getElementFactory(project).createCommentFromText("// marker", null))
                if (attempts.incrementAndGet() > 1) return@Runnable
                ApplicationManager.getApplication().invokeLater { WriteAction.run<RuntimeException> { } }
                val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
                while (System.nanoTime() < end) {
                    ProgressManager.checkCanceled()
                    Thread.sleep(5)
                }
            }
        }, testRootDisposable)

        val target = myFixture.addFileToProject("Test.java", "").virtualFile.toNioPath()
        val operation = CompilationUnitWriteOperation(project, "class Test { }", CompilationUnitInfo(target.parent, null, "Test.java"))
        val future = ApplicationManager.getApplication().executeOnPooledThread {
            TransactionManager.callInNewTransaction(project, "Test") { operation.run(IdeaProgress.empty()) { null } }
        }
        PlatformTestUtil.waitForFuture(future, 30_000)
        assertEquals(2, attempts.get())
        assertEquals(operation.formattedSource, 2, operation.formattedSource.split("// marker").size)
    }

    fun testPsiIsCommittedBeforeFileIsSaved() {
        val psi = myFixture.addFileToProject("Test.java", "class Test { }")
        val psiDocumentManager = PsiDocumentManager.getInstance(project)
        val committedOnSave = ArrayList<Boolean>()
        ApplicationManager.getApplication().messageBus.connect(testRootDisposable).subscribe(FileDocumentManagerListener.TOPIC, object : FileDocumentManagerListener {
            override fun beforeDocumentSaving(document: Document) {
                committedOnSave.add(psiDocumentManager.isCommitted(document))
            }
        })

        val writer = FileWriter(psi.virtualFile.toNioPath(), "import java.util.List;\nclass Test { }", project)
        TransactionManager.callInNewTransaction(project, "Test") { TransactionManager.current().register(writer) }
        assertEquals(listOf(true), committedOnSave)
        assertEquals(writer.content, psi.text)
    }
}
