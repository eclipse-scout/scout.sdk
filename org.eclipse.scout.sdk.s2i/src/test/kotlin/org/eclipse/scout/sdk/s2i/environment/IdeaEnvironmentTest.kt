/*
 * Copyright (c) 2010, 2027 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.environment

import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.project.Project
import org.eclipse.scout.sdk.core.java.generator.type.PrimaryTypeGenerator
import org.eclipse.scout.sdk.core.s.environment.IFuture
import org.eclipse.scout.sdk.core.s.environment.IProgress
import org.eclipse.scout.sdk.core.s.environment.SdkFuture
import org.eclipse.scout.sdk.core.util.SdkException
import org.eclipse.scout.sdk.s2i.AbstractTestCaseWithRunningClasspathModule
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment.Factory.callInIdeaEnvironment
import org.eclipse.scout.sdk.s2i.useIdeaLogger
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit


class IdeaEnvironmentTest : AbstractTestCaseWithRunningClasspathModule() {

    fun testAsyncWriteOperationInheritsTransaction() {
        callInIdeaEnvironment(project, "Test") { env, progress ->
            val sourceFolder = env.toScoutJavaEnvironment(module)?.primarySourceFolder()?.orElse(null) ?: throw IllegalArgumentException("Could not find primary testing source folder")
            val generator = PrimaryTypeGenerator.create()
                .withElementName("Test")
                .withPackageName("a.b.c")
            env.writeCompilationUnitAsync(generator, sourceFolder, progress).awaitDoneThrowingOnError()

            assertEquals(1, TransactionManager.current().size()) // written compilation unit is registered in transaction of main thread
        }.awaitDoneThrowingOnError()
    }

    fun testDeleteOfAlreadyDeletedFile() {
        val virtualFile = myFixture.addFileToProject("a.txt", "content").virtualFile
        val file = virtualFile.toNioPath()
        val success = callInIdeaEnvironment(project, "Test") { env, progress ->
            env.deleteIfExists(file)
            env.deleteIfExists(file)
            TransactionManager.current().checkpoint(progress)
        }.awaitDoneThrowingOnError().result()
        assertTrue(success)
        assertFalse(virtualFile.isValid)
    }

    fun testJavaEnvironmentsAreClosedIfLoggerRethrowsCancellation() {
        useIdeaLogger(testRootDisposable)
        val cancellation = ProcessCanceledException()
        val env = FailingEnvironment(project, SdkException(cancellation))
        env.toScoutJavaEnvironment(module)
        assertEquals(1, env.numJavaEnvironments())
        env.writeResourceAsync("content", Path.of("any.txt"), null)
        assertSame(cancellation, runCatching { env.close() }.exceptionOrNull())
        assertEquals(0, env.numJavaEnvironments())
    }

    private class FailingEnvironment(project: Project, private val m_error: Throwable) : IdeaEnvironment(project) {

        fun numJavaEnvironments() = javaEnvironments().size

        override fun doWriteResource(content: CharSequence, filePath: Path, progress: IProgress?, sync: Boolean): IFuture<Void> = FailingFuture(m_error)
    }

    private class FailingFuture(error: Throwable) : SdkFuture<Void>() {
        init {
            CompletableFuture.delayedExecutor(500, TimeUnit.MILLISECONDS).execute { doCompletion(false, error) { null } }
        }
    }
}
