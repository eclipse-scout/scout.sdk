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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.annotation.Annotation;
import java.util.List;

import org.eclipse.scout.sdk.core.java.ecj.JavaEnvironmentFactories.EmptyJavaEnvironmentFactory;
import org.eclipse.scout.sdk.core.java.generator.field.FieldGenerator;
import org.eclipse.scout.sdk.core.java.model.api.Flags;
import org.eclipse.scout.sdk.core.java.model.api.IJavaEnvironment;
import org.eclipse.scout.sdk.core.java.model.api.IType;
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
  public void testAnnotationDefaultValues(IJavaEnvironment env) {
    var src = roundtrip(env, """
        package p;
        public @interface T { String value() default "x"; int[] n() default {1, 2}; Class<?> c() default String.class; int none(); }
        """);
    assertTrue(src.contains("String value() default \"x\";"));
    assertTrue(src.contains("int none();"));

    var type = env.requireType("p.T");
    assertEquals("x", type.methods().withName("value").first().orElseThrow().defaultValue().orElseThrow().as(String.class));
    assertTrue(type.methods().withName("none").first().orElseThrow().defaultValue().isEmpty());
  }

  @Test
  public void testDefaultValueOfBinaryAnnotation(IJavaEnvironment env) {
    var annotation = env.requireType(Deprecated.class.getName());
    assertEquals(false, annotation.methods().withName("forRemoval").first().orElseThrow().defaultValue().orElseThrow().as(Boolean.class));
    assertTrue(env.requireType(Object.class.getName()).methods().first().orElseThrow().defaultValue().isEmpty());
  }

  @Test
  public void testImplicitSuperInterfaceOfAnnotation(IJavaEnvironment env) {
    env.registerCompilationUnitOverride("package p; public class T { @interface X { char value() default 'a'; } @X int a; }", "p", "T.java");
    env.reload();
    var type = env.requireType("p.T");
    var annotation = type.innerTypes().first().orElseThrow();
    assertEquals(List.of(Annotation.class.getName()), annotation.superInterfaces().map(IType::name).toList());

    var src = "package p;\n" + type.toWorkingCopy().toJavaSource(env);
    assertTrue(src.contains("@interface X {"), src);
    assertNoCompileErrors(env, src, "p", "T");

    var binarySrc = env.requireType(Deprecated.class.getName()).toWorkingCopy().toJavaSource(env).toString();
    assertTrue(binarySrc.contains("@interface Deprecated {"), binarySrc);
  }

  @Test
  public void testSealedTypes(IJavaEnvironment env) {
    var src = roundtrip(env, """
        package p;
        public sealed interface T permits T.A, T.B, Other {
          sealed interface S permits C, S.D { non-sealed class D implements S { } }
          final class C implements S { }
          final class A implements T { final int blank; A() { blank = 1; } }
          non-sealed class B implements T { }
        }
        final class Other implements T { }
        """);
    assertTrue(src.contains("sealed interface T permits T.A, T.B, Other"));
    assertTrue(src.contains("sealed interface S permits C, S.D"));
    assertTrue(src.contains("non-sealed class B"));
    assertEquals(2, src.split("non-sealed", -1).length - 1); // not added to blank final fields

    var type = env.requireType("p.T");
    assertTrue(Flags.isSealed(type.flags()));
    assertEquals(List.of("p.T$A", "p.T$B", "p.Other"), type.permittedTypes().map(IType::name).toList());
    assertTrue(env.requireType("p.T$A").permittedTypes().findAny().isEmpty());
  }

  @Test
  public void testSealedTypeWithRemovedMembers(IJavaEnvironment env) {
    register(env, """
        package p;
        public sealed interface T {
          final class A implements T, S { }
          final class B implements T, S { }
          sealed interface S permits A, B { }
        }
        """);
    var generator = env.requireType("p.T").requireCompilationUnit().toWorkingCopy();
    generator.mainType().orElseThrow().withoutType("A");
    var src = generator.toJavaSource(env).toString();
    assertTrue(src.contains("interface T permits T.B {"), src);
    assertTrue(src.contains("interface S permits B {"), src);
    assertNoCompileErrors(env, src, "p", "T");

    register(env, "package p; public sealed interface T permits A, B { } final class A implements T { } final class B implements T { }");
    generator = env.requireType("p.T").requireCompilationUnit().toWorkingCopy();
    generator.mainType().orElseThrow().withoutPermittedType("p.A");
    generator.withoutType(t -> "A".equals(t.elementName().orElseThrow()));
    src = generator.toJavaSource(env).toString();
    assertTrue(src.contains("interface T permits B {"), src);
    assertNoCompileErrors(env, src, "p", "T");
  }

  @Test
  public void testDeclarationWithMemberTypes(IJavaEnvironment env) {
    env.registerCompilationUnitOverride("package p; public interface Base { non-sealed interface X extends T { } }", "p", "Base.java");
    roundtrip(env, "package p; public sealed interface T extends Base permits Base.X { X x(); }");

    env.registerCompilationUnitOverride("package p; public class Base<P> { public interface Y { } }", "p", "Base.java");
    roundtrip(env, """
        package p;
        public class T extends Base<T.I> implements Base.Y {
          Y y;
          I i;
          static class I { }
          static class N extends Base<N.O> implements Base.Y { O o; static class O { } }
        }
        """);
  }

  @Test
  public void testBinarySealedType(IJavaEnvironment env) {
    var type = env.requireType("java.lang.constant.ConstantDesc");
    assertTrue(Flags.isSealed(type.flags()));
    assertTrue(type.permittedTypes().map(IType::name).toList().contains(String.class.getName()));
    assertFalse(Flags.isSealed(env.requireType(String.class.getName()).flags()));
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

  private static void register(IJavaEnvironment env, String source) {
    env.registerCompilationUnitOverride(source, "p", "T.java");
    env.reload();
  }

  private static String roundtrip(IJavaEnvironment env, String source) {
    register(env, source);
    var generator = env.requireType("p.T").requireCompilationUnit().toWorkingCopy();
    var result = generator.toJavaSource(env).toString();
    assertNoCompileErrors(env, result, "p", "T");
    return result;
  }
}
