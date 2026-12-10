/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.java.model.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;

import org.eclipse.scout.sdk.core.java.fixture.ChildClass;
import org.eclipse.scout.sdk.core.java.testing.FixtureHelper.CoreJavaEnvironmentWithSourceFactory;
import org.eclipse.scout.sdk.core.java.testing.context.ExtendWithJavaEnvironmentFactory;
import org.eclipse.scout.sdk.core.util.visitor.TreeVisitResult;
import org.junit.jupiter.api.Test;

/**
 * Traverses a compilation unit whose annotation types have not been resolved before. Contains only one test so that the
 * {@link IJavaEnvironment} is not used by any other test.
 */
@ExtendWithJavaEnvironmentFactory(CoreJavaEnvironmentWithSourceFactory.class)
public class AnnotationElementsInFreshEnvironmentTest {
  @Test
  public void testVisitUnresolvedAnnotations(IJavaEnvironment env) {
    var icu = env.requireType(ChildClass.class.getName()).requireCompilationUnit();
    var annotations = new ArrayList<IAnnotation>();
    icu.visit(a -> {
      annotations.add(a);
      return TreeVisitResult.CONTINUE;
    }, IAnnotation.class);

    assertEquals(4, annotations.size());
    var fieldAnnotation = annotations.stream()
        .filter(a -> a.owner() instanceof IField)
        .findAny().orElseThrow();
    assertEquals(3, fieldAnnotation.elements().size());
    assertTrue(fieldAnnotation.elements().values().stream().allMatch(IAnnotationElement::isDefault));
  }
}
