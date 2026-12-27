/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.template

import com.intellij.codeInsight.template.Expression

data class VariableDescriptor(val name: String, val expression: String?, val defaultValueExpression: String? = null, val templateExpression: Expression? = null)