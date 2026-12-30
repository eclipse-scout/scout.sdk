/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.dataobject

import org.eclipse.scout.sdk.core.java.model.api.IType
import org.eclipse.scout.sdk.core.s.dataobject.DoConvenienceMethodsUpdateOperation
import org.eclipse.scout.sdk.core.s.derived.AbstractDerivedResourceHandler
import org.eclipse.scout.sdk.core.s.environment.IEnvironment
import org.eclipse.scout.sdk.core.s.environment.IFuture
import org.eclipse.scout.sdk.core.s.environment.IProgress
import org.eclipse.scout.sdk.core.s.java.apidef.IScoutApi
import org.eclipse.scout.sdk.core.util.Strings
import org.eclipse.scout.sdk.s2i.derived.DerivedResourceEnvironment
import org.eclipse.scout.sdk.s2i.derived.java.DerivedResourceInputWithIdea
import java.nio.file.Path
import kotlin.jvm.optionals.getOrNull
import kotlin.streams.asSequence

/**
 * Updates the convenience methods of all data objects in the file of the input type.
 */
internal class DoConvenienceMethodsUpdateHandler(input: DerivedResourceInputWithIdea, private val m_file: Path) : AbstractDerivedResourceHandler(input) {

    override fun execute(env: IEnvironment, progress: IProgress): Collection<IFuture<*>> {
        val primaryType = input.getSourceType(env).getOrNull() ?: return emptyList()
        val compilationUnit = primaryType.requireCompilationUnit()
        val iDoEntity = primaryType.javaEnvironment().api(IScoutApi::class.java).getOrNull()?.IDoEntity() ?: return emptyList()
        val dataObjects = compilationUnit.types().stream().asSequence()
            .flatMap { sequenceOf(it) + it.innerTypes().withRecursiveInnerTypes(true).stream().asSequence() }
            .filter { it.isInstanceOf(iDoEntity) }
            .toList()
        if (dataObjects.isEmpty()) return emptyList()
        return listOfNotNull(UpdateOperation().updateFile(dataObjects, env, progress))
    }

    override fun toString() = m_file.fileName.toString()

    private inner class UpdateOperation : DoConvenienceMethodsUpdateOperation() {

        init {
            withLineSeparator("\n") // always use \n for IntelliJ. Line separators are cleaned on file write anyway.
        }

        fun updateFile(dataObjects: List<IType>, env: IEnvironment, progress: IProgress): IFuture<IType>? =
            updateCompilationUnit(dataObjects.first().requireCompilationUnit(), dataObjects, env, progress).getOrNull()

        override fun write(newSource: CharSequence, dataObjectType: IType, environment: IEnvironment, progress: IProgress): IFuture<IType> {
            val source = dataObjectType.requireCompilationUnit().source().map { Strings.normalizeNewLines(it.asCharSequence()) }.getOrNull()
            (environment as DerivedResourceEnvironment).requireContent(m_file, source)
            return super.write(newSource, dataObjectType, environment, progress)
        }
    }
}
