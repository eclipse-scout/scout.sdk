/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.typescript.model.api;

import org.eclipse.scout.sdk.core.util.Ensure;

/**
 * JavaScript and TypeScript modifiers with the corresponding source keyword. The constants are declared in the order in
 * which the keywords must appear in source code.
 */
public enum Modifier {
  EXPORT("export"),
  DECLARE("declare"),
  ABSTRACT("abstract"),
  STATIC("static"),
  OVERRIDE("override"),
  READONLY("readonly"),
  CONST("const"),
  ASYNC("async"),
  GET("get"),
  SET("set"),
  GENERATOR("*"),
  IN("in"),
  OUT("out"),
  DYNAMIC("dynamic"),
  NATIVE("native"),
  PROTO("proto"),
  FINAL("final"),
  VIRTUAL("virtual");

  public final String keyword;

  Modifier(String keyword) {
    this.keyword = Ensure.notNull(keyword);
  }

  /**
   * @return The keyword of this modifier as it occurs in the source code.
   */
  public String keyword() {
    return keyword;
  }
}
