/*
 * Copyright (c) 2010, 2027 BSI Business Systems Integration AG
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
package org.eclipse.scout.sdk.doc;

import static java.util.stream.Collectors.joining;

import java.util.Collection;

import org.eclipse.scout.sdk.core.java.model.api.IMethod;
import org.eclipse.scout.sdk.core.java.model.api.IType;
import org.eclipse.scout.sdk.core.s.derived.AbstractDerivedResourceHandler;
import org.eclipse.scout.sdk.core.s.derived.IDerivedResourceInput;
import org.eclipse.scout.sdk.core.s.environment.IEnvironment;
import org.eclipse.scout.sdk.core.s.environment.IFuture;
import org.eclipse.scout.sdk.core.s.environment.IProgress;

// tag::methodListUpdateHandler[]
public class MethodListUpdateHandler extends AbstractDerivedResourceHandler {

  public MethodListUpdateHandler(IDerivedResourceInput input) {
    super(input);
  }

  @Override
  protected Collection<? extends IFuture<?>> execute(IEnvironment env, IProgress progress) {
    return getInput().getSourceType(env) // <1>
        .flatMap(type -> getInput().getSourceFolderOf(type, env) // <2>
            .map(folder -> folder.path().resolve(type.elementName() + "Methods.txt"))
            .map(file -> env.writeResourceAsync(methodNames(type), file, progress))) // <3>
        .stream().toList();
  }

  private static String methodNames(IType type) {
    return type.methods().stream()
        .map(IMethod::elementName)
        .collect(joining("\n"));
  }

  @Override
  public String toString() {
    return "Method list of " + getInput(); // <4>
  }
}
// end::methodListUpdateHandler[]
