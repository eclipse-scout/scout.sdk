/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.derived.java

import org.eclipse.scout.sdk.s2i.derived.DependentSourceSearch
import org.eclipse.scout.sdk.s2i.derived.DerivedResourceHandlerFactory

/**
 * A [DerivedResourceHandlerFactory] for resources derived from Java classes using a [DerivedResourceInputWithIdea].
 */
abstract class JavaDerivedResourceHandlerFactory : DerivedResourceHandlerFactory {

    override val dependentSourceSearch: DependentSourceSearch get() = JavaDependentSourceSearch
}
