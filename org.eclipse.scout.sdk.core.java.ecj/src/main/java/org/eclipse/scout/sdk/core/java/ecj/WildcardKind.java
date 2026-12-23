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
package org.eclipse.scout.sdk.core.java.ecj;

import org.eclipse.jdt.internal.compiler.ast.Wildcard;
import org.eclipse.jdt.internal.compiler.lookup.WildcardBinding;

/**
 * Specifies if and how a type is bound to a wildcard.
 */
public enum WildcardKind {
  /**
   * no wildcard
   */
  NONE,
  /**
   * {@code ? extends Type}
   */
  EXTENDS,
  /**
   * {@code ? super Type}
   */
  SUPER;

  static WildcardKind of(WildcardBinding binding) {
    return binding.boundKind == Wildcard.SUPER ? SUPER : EXTENDS;
  }
}
