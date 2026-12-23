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
package org.eclipse.scout.sdk.core.java.generator;

import static org.eclipse.scout.sdk.core.java.testing.SdkJavaAssertions.assertNoCompileErrors;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.eclipse.scout.sdk.core.java.ecj.JavaEnvironmentFactories.EmptyJavaEnvironmentFactory;
import org.eclipse.scout.sdk.core.java.generator.field.FieldGenerator;
import org.eclipse.scout.sdk.core.java.model.api.IJavaEnvironment;
import org.eclipse.scout.sdk.core.java.testing.context.ExtendWithJavaEnvironmentFactory;
import org.junit.jupiter.api.Test;

@ExtendWithJavaEnvironmentFactory(EmptyJavaEnvironmentFactory.class)
public class WorkingCopySourceTest {

  @Test
  public void testImports(IJavaEnvironment env) {
    var src = roundtrip(env, """
        package p;
        import static java.lang.Math.*;
        import static java.lang.Math.max;
        import static java.util.Collections.*;
        import static java.util.Collections.max;
        import java.io.*;
        import java.util.*;
        public class T { List<File> f; int a = abs(max(1, 2)); List<String> l = emptyList(); }
        """);
    List.of("static java.lang.Math.*", "static java.lang.Math.max", "static java.util.Collections.*", "static java.util.Collections.max", "java.io.*", "java.util.*")
        .forEach(i -> assertTrue(src.contains("import " + i + ";"), i));
  }

  @Test
  public void testInterfaceMethodBodies(IJavaEnvironment env) {
    var src = roundtrip(env, """
        package p;
        public interface T { static int x() { return 1; } private int y() { return x(); } default int z() { return y(); } void q(); }
        """);
    assertTrue(src.contains("return 1;"));
    assertTrue(src.contains("return x();"));
    assertTrue(src.contains("return y();"));
  }

  @Test
  public void testLowerBoundWildcard(IJavaEnvironment env) {
    var src = roundtrip(env, """
        package p;
        import java.util.Comparator;
        public class T { void a(Comparator<? super String> a, Comparator<? extends String> b, Comparator<?> c, Comparator<? super int[]> d) { } }
        """);
    assertTrue(src.contains("Comparator<? super String> a, Comparator<? extends String> b, Comparator<?> c, Comparator<? super int[]> d"), src);

    env.reload();
    var parameterType = env.requireType("p.T").methods().first().orElseThrow().parameters().first().orElseThrow().dataType();
    var argument = parameterType.typeArguments().findAny().orElseThrow();
    assertTrue(argument.isWildcardType());
    assertTrue(argument.isSuperWildcardType());
    env.reload();
    assertTrue(argument.isSuperWildcardType());
  }

  @Test
  public void testConstants(IJavaEnvironment env) {
    assertEquals("public static final float NaN = 0.0f / 0.0f;", fieldSource(env, Float.class, "NaN"));
    assertEquals("public static final double NEGATIVE_INFINITY = -1.0 / 0.0;", fieldSource(env, Double.class, "NEGATIVE_INFINITY"));
    var src = roundtrip(env, """
        package p;
        public class T { @interface X { char value(); } @X('\\'') int a; @X('\\n') int b; @X('\\\\') int c; @X('"') int d; }
        """);
    List.of("@X('\\'')", "@X('\\n')", "@X('\\\\')", "@X('\"')").forEach(s -> assertTrue(src.contains(s), s + "\n" + src));
  }

  private static String fieldSource(IJavaEnvironment env, Class<?> type, String name) {
    var field = env.requireType(type.getName()).fields().withName(name).first().orElseThrow();
    return FieldGenerator.create(field, null).toJavaSource(env).toString();
  }

  private static String roundtrip(IJavaEnvironment env, String source) {
    env.registerCompilationUnitOverride(source, "p", "T.java");
    env.reload();
    var generator = env.requireType("p.T").requireCompilationUnit().toWorkingCopy();
    var result = generator.toJavaSource(env).toString();
    assertNoCompileErrors(env, result, "p", "T");
    return result;
  }
}
