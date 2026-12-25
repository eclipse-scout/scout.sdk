/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.environment

import org.eclipse.scout.sdk.core.java.generator.type.PrimaryTypeGenerator
import org.eclipse.scout.sdk.s2i.AbstractTestCaseWithRunningClasspathModule
import org.eclipse.scout.sdk.s2i.environment.IdeaEnvironment.Factory.callInIdeaEnvironment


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
}