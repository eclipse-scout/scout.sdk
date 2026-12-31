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

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.NonBlockingReadAction
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.module.Module
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectRootManager
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.findVirtualFileOrDirectory
import com.intellij.openapi.vfs.refreshAndFindVirtualFileOrDirectory
import com.intellij.psi.search.GlobalSearchScope.allScope
import com.intellij.util.concurrency.AppExecutorUtil
import org.eclipse.scout.sdk.core.builder.BuilderContext
import org.eclipse.scout.sdk.core.builder.IBuilderContext
import org.eclipse.scout.sdk.core.builder.ISourceBuilder
import org.eclipse.scout.sdk.core.builder.MemorySourceBuilder
import org.eclipse.scout.sdk.core.generator.ISourceGenerator
import org.eclipse.scout.sdk.core.java.builder.JavaBuilderContext
import org.eclipse.scout.sdk.core.java.model.CompilationUnitInfoWithClasspath
import org.eclipse.scout.sdk.core.java.model.api.IClasspathEntry
import org.eclipse.scout.sdk.core.java.model.api.IJavaEnvironment
import org.eclipse.scout.sdk.core.java.model.api.IType
import org.eclipse.scout.sdk.core.java.model.spi.JavaEnvironmentSpi
import org.eclipse.scout.sdk.core.log.SdkLog
import org.eclipse.scout.sdk.core.s.environment.AbstractEnvironment
import org.eclipse.scout.sdk.core.s.environment.IFuture
import org.eclipse.scout.sdk.core.s.environment.IProgress
import org.eclipse.scout.sdk.core.s.environment.SdkFuture
import org.eclipse.scout.sdk.core.util.CoreUtils.toStringIfOverwritten
import org.eclipse.scout.sdk.core.util.Ensure
import org.eclipse.scout.sdk.core.util.Ensure.newFail
import org.eclipse.scout.sdk.core.util.FinalValue
import org.eclipse.scout.sdk.core.util.PropertySupport
import org.eclipse.scout.sdk.core.util.Strings
import org.eclipse.scout.sdk.s2i.*
import org.eclipse.scout.sdk.s2i.EclipseScoutBundle.message
import org.eclipse.scout.sdk.s2i.environment.model.JavaEnvironmentWithIdea
import org.jetbrains.concurrency.CancellablePromise
import java.nio.file.Path
import java.util.*
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import kotlin.jvm.optionals.getOrNull
import kotlin.streams.asStream


open class IdeaEnvironment protected constructor(val project: Project) : AbstractEnvironment() {

    companion object Factory {

        /**
         * Executes the [task] synchronously in the current thread
         */
        fun <T> callInIdeaEnvironmentSync(project: Project, progressIndicator: IdeaProgress, task: (IdeaEnvironment, IdeaProgress) -> T): T =
            IdeaEnvironment(project).use {
                return task(it, progressIndicator)
            }

        /**
         * Asynchronously executes the given [task] in a [OperationTask]. The task is executed with an active [TransactionManager].
         * @param title The description of the async task. Will be displayed to the user. If empty, the [toString] method of the task is used (if available).
         */
        fun <T> callInIdeaEnvironment(project: Project, title: String, task: (IdeaEnvironment, IdeaProgress) -> T): IFuture<T> {
            val result = FinalValue<T>()
            val name = Strings.notBlank(title).getOrNull() ?: toStringIfOverwritten(task).getOrNull() ?: message("unnamed.task.x", task)
            val job = OperationTask(name, project) { progress ->
                callInIdeaEnvironmentSync(project, progress) { e, p ->
                    result.setIfAbsent(task(e, p))
                }
            }
            return job.schedule({ result.get() })
        }

        /**
         * Like [computeInReadActionAsync] but the calling thread is blocked until the result is available.
         */
        fun <T> computeInReadAction(project: Project, requireSmartMode: Boolean = true, progress: ProgressIndicator? = null, callable: Callable<T>): T {
            if (ApplicationManager.getApplication().isReadAccessAllowed) {
                // already in read action: don't submit non-blocking read-action (could end up in a deadlock). Instead, directly execute
                // also don't repeat until indexes are ready. If here the read-lock is already held, it must be released so that the dump mode can end
                return callable.call()
            }
            return createReadAction(project, requireSmartMode, progress, callable).executeSynchronously()
        }


        /**
         * Executes the given [callable] in a read action. If the method is invoked when already holding the read lock, it is directly executed in the calling thread.
         * Otherwise, it is executed in an asynchronous action bound to the given [Project].
         * @param requireSmartMode If true, the read action waits until smart mode is available and is repeated until successful while in smart mode.
         * @param progress An optional [ProgressIndicator] to use if executed asynchronously.
         * @return A [CancellablePromise] representing the asynchronous computation.
         */
        fun <T> computeInReadActionAsync(project: Project, requireSmartMode: Boolean = true, progress: ProgressIndicator? = null, callable: Callable<T>): CancellablePromise<T> =
            createReadAction(project, requireSmartMode, progress, callable).submit(AppExecutorUtil.getAppExecutorService())

        private fun <T> createReadAction(project: Project, requireSmartMode: Boolean = true, progress: ProgressIndicator? = null, callable: Callable<T>): NonBlockingReadAction<T> {
            val disposable = EclipseScoutBundle.derivedResourceManager(project)
            var action = ReadAction.nonBlocking(callable).expireWith(disposable)
            if (progress != null) {
                action = action.wrapProgress(progress)
            }
            if (requireSmartMode) {
                action = action.inSmartMode(project)
            }
            return action
        }
    }

    private val m_envs = ConcurrentHashMap<String, JavaEnvironmentWithIdea>()

    override fun close() {
        try {
            super.close()
        } finally {
            m_envs.values.forEach(this::closeSafe)
            m_envs.clear()
        }
    }

    private fun closeSafe(closable: AutoCloseable) {
        try {
            closable.close()
        } catch (e: Exception) {
            SdkLog.info("Unable to close java environment.", e)
        }
    }

    override fun findType(fqn: String) = project
        .findTypesByName(Ensure.notBlank(fqn), allScope(project))
        .mapNotNull { it.toScoutType(this) }
        .asStream()

    override fun findJavaEnvironment(root: Path?): Optional<IJavaEnvironment> {
        var path = root
        while (path != null) {
            val currentPath = path
            val module = computeInReadAction(project) { currentPath.findVirtualFileOrDirectory()?.containingModule(project) }
            val env = module?.let { toScoutJavaEnvironment(it) }
            if (env != null) {
                return Optional.of(env)
            }
            path = path.parent
        }
        return Optional.empty()
    }

    override fun rootOfJavaEnvironment(environment: IJavaEnvironment?): Path {
        val spi = environment?.unwrap() ?: throw newFail("Java environment must not be null")
        val ideaEnv = spi as JavaEnvironmentWithIdea
        return ideaEnv.module.moduleDirPath()
    }

    fun toScoutJavaEnvironment(module: Module?): IJavaEnvironment? = module
        ?.takeIf { it.isJavaModule() }
        ?.let { getOrCreateEnv(it) }
        ?.wrap()

    fun findClasspathEntry(classpathRoot: VirtualFile?): IClasspathEntry? = classpathRoot
        ?.let {
            computeInReadAction(project) { ProjectRootManager.getInstance(project).fileIndex.getModuleForFile(it) }
        }
        ?.let { toScoutJavaEnvironment(it) }
        ?.let { findClasspathEntry(classpathRoot, it) }

    protected fun findClasspathEntry(file: VirtualFile, env: IJavaEnvironment) = file.resolveLocalPath()?.let { filePath ->
        env.sourceFolders()
            .filter { it.path().startsWith(filePath) }
            .findAny()
            .orElse(null)
    }

    protected fun getOrCreateEnv(module: Module): JavaEnvironmentWithIdea {
        m_envs[module.name]?.let { return it }
        val created = createNewJavaEnvironmentFor(module) // not within computeIfAbsent: waiting for a read action while holding the lock of the map might end in a deadlock
        val existing = m_envs.putIfAbsent(module.name, created) ?: return created
        closeSafe(created)
        return existing
    }

    protected fun createNewJavaEnvironmentFor(module: Module): JavaEnvironmentWithIdea = initNewJavaEnvironment(computeInReadAction(project, false) { JavaEnvironmentWithIdea(module) })

    override fun runGenerator(generator: ISourceGenerator<ISourceBuilder<*>>, context: IJavaEnvironment, filePath: Path): StringBuilder {
        val env = context.unwrap() as JavaEnvironmentWithIdea
        val props = PropertySupport(2)
        props.setProperty(IBuilderContext.PROPERTY_MODULE, env.module)
        props.setProperty(IBuilderContext.PROPERTY_TARGET_PATH, filePath)

        // must be \n! see https://www.jetbrains.org/intellij/sdk/docs/basics/architectural_overview/modifying_psi.html
        // do not use CodeStyle.getSettings(project).lineSeparator because the CompilationUnitWriter uses createFileFromText
        val ctx = BuilderContext("\n", props)
        val builder = MemorySourceBuilder.create(JavaBuilderContext(ctx, context))
        generator.generate(builder)
        return builder.source()
    }

    override fun doWriteResource(content: CharSequence, filePath: Path, progress: IProgress?, sync: Boolean): IFuture<Void> {
        // No need for async support here as the FileWriter is just registered and no actual action is performed yet
        // The real write is done on transaction commit
        TransactionManager.current().register(FileWriter(filePath, content, project))
        return SdkFuture.completed(null)
    }

    override fun deleteIfExists(file: Path) {
        val toDelete = file.refreshAndFindVirtualFileOrDirectory() ?: return
        TransactionManager.current().register(object : TransactionMember {
            override fun file() = file

            override fun commit(progress: IdeaProgress): Boolean {
                if (toDelete.isValid) toDelete.delete(this@IdeaEnvironment)
                return true
            }
        })
    }

    override fun doWriteCompilationUnit(code: CharSequence, cuInfo: CompilationUnitInfoWithClasspath, progress: IProgress?, sync: Boolean): IFuture<IType?> {
        val writer = CompilationUnitWriteOperation(project, code, cuInfo)
        val supplier = { registerCompilationUnit(writer.formattedSource /* use formatted source! better performance in array equals of JavaEnvironmentWithEcj.isLoadedInCompiler */, cuInfo) }
        if (sync) {
            return writer.run(progress.toIdea(), supplier)
        }
        return writer.schedule(supplier)
    }

    override fun javaEnvironments(): MutableCollection<out JavaEnvironmentSpi> = m_envs.values
}
