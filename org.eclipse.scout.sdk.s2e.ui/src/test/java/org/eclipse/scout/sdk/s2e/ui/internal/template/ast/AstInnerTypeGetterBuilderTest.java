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
package org.eclipse.scout.sdk.s2e.ui.internal.template.ast;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Map;

import org.eclipse.jdt.core.JavaCore;
import org.eclipse.jdt.core.dom.AST;
import org.eclipse.jdt.core.dom.ASTParser;
import org.eclipse.jdt.core.dom.CompilationUnit;
import org.eclipse.jdt.core.dom.MethodDeclaration;
import org.eclipse.jdt.core.dom.TypeDeclaration;
import org.junit.jupiter.api.Test;

public class AstInnerTypeGetterBuilderTest {

  private static final String INNER_TYPES = "class Alpha {class Nested {}} class Beta {} class Gamma {} class NewHandler {}";
  private static final String NO_CANDIDATES = "static int s_static; int m_member; enum State {A} Fixture() {} String getConfiguredTitle() {return null;} void execInit() {} "
      + "void startNew() {} @Override public boolean isValid() {return true;} @org.eclipse.scout.rt.client.dto.FormData public Long getId() {return null;} ";

  @Test
  public void testNextInnerTypeGetter() {
    assertEquals("getGamma", siblingOfGetBeta("Gamma getGamma() {return null;} Alpha getAlpha() {return null;} " + INNER_TYPES));
    assertEquals("getNested", siblingOfGetBeta("void other() {} Alpha.Nested getNested() {return null;} " + INNER_TYPES));
  }

  @Test
  public void testLastInnerTypeGetterIfNoneFollows() {
    assertEquals("getAlpha", siblingOfGetBeta("String getName() {return null;} Alpha getAlpha() {return null;} " + INNER_TYPES));
  }

  @Test
  public void testPropertyMethodIfNoInnerTypeGetter() {
    assertEquals("getName", siblingOfGetBeta(NO_CANDIDATES + "void other() {} void setZip(String s) {} void setName(String s) {} String getName() {return null;} " + INNER_TYPES));
  }

  @Test
  public void testFirstMethodIfNoPropertyMethod() {
    assertEquals("other", siblingOfGetBeta(NO_CANDIDATES + "void other() {} void another() {} " + INNER_TYPES));
    assertEquals("startEdit", siblingOfGetBeta(NO_CANDIDATES + "void startEdit() {} " + INNER_TYPES));
  }

  @Test
  public void testFirstInnerTypeIfNoMethod() {
    assertEquals("Alpha", siblingOfGetBeta(NO_CANDIDATES + INNER_TYPES));
  }

  @Test
  public void testNoSibling() {
    assertNull(siblingOfGetBeta("static int s_static; enum State {A} Fixture() {} "));
  }

  private static String siblingOfGetBeta(String classBody) {
    var parser = ASTParser.newParser(AST.getJLSLatest());
    parser.setCompilerOptions(Map.of(JavaCore.COMPILER_SOURCE, JavaCore.latestSupportedJavaVersion()));
    parser.setSource(("class Fixture {" + classBody + '}').toCharArray());
    var type = (TypeDeclaration) ((CompilationUnit) parser.createAST(null)).types().getFirst();
    var sibling = AstInnerTypeGetterBuilder.getSiblingForGetter("getBeta", type);
    return switch (sibling) {
      case MethodDeclaration method -> method.getName().getIdentifier();
      case TypeDeclaration innerType -> innerType.getName().getIdentifier();
      case null, default -> null;
    };
  }
}
