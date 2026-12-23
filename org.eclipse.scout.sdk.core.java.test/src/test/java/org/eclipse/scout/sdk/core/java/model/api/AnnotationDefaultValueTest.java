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
package org.eclipse.scout.sdk.core.java.model.api;

import static org.eclipse.scout.sdk.core.java.testing.SdkJavaAssertions.assertNoCompileErrors;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.format.FormatStyle;
import java.util.jar.JarOutputStream;
import java.util.zip.CheckedInputStream;
import java.util.zip.ZipOutputStream;

import org.eclipse.scout.sdk.core.java.ecj.JavaEnvironmentFactories.RunningJavaEnvironmentFactory;
import org.eclipse.scout.sdk.core.java.ecj.JavaEnvironmentWithEcjBuilder;
import org.eclipse.scout.sdk.core.java.testing.context.ExtendWithJavaEnvironmentFactory;
import org.junit.jupiter.api.Test;

@ExtendWithJavaEnvironmentFactory(RunningJavaEnvironmentFactory.class)
public class AnnotationDefaultValueTest {

  @Test
  public void testNonLiteralValues(IJavaEnvironment env) {
    register(env, """
        package p;
        public @interface T {
          String P = "a";
          int a() default 60 * 1000;
          String[] b() default {P, "b"};
          String c() default T.P + "c";
          Thread.State d() default Thread.State.NEW;
          Class<?>[] e() default {String.class, int[].class};
          long f() default -1;
          int[] g() default 1;
          int[] h() default {};
        }
        """);
    var type = env.requireType("p.T");
    assertEquals(60000, defaultValue(type, "a").as(Integer.class));
    assertArrayEquals(new String[]{"a", "b"}, defaultValue(type, "b").as(String[].class));
    assertEquals("ac", defaultValue(type, "c").as(String.class));
    assertEquals("NEW", defaultValue(type, "d").as(IField.class).elementName());
    assertEquals("java.lang.String", defaultValue(type, "e").as(IType[].class)[0].name());
    assertEquals(-1L, defaultValue(type, "f").as(Long.class));
    assertNotNull(defaultValue(type, "g"));
    assertEquals(0, defaultValue(type, "h").as(String[].class).length);

    var src = type.requireCompilationUnit().toWorkingCopy().toJavaSource(env).toString();
    assertTrue(src.contains("int a() default 60000;"), src);
    assertTrue(src.contains("default {\"a\", \"b\"};"), src);
    assertNoCompileErrors(env, src, "p", "T");
  }

  @Test
  public void testAnnotationAsDefaultValueSurvivesReload(IJavaEnvironment env) {
    register(env, """
        package p;
        public class T {
          @interface Sub { int value() default 0; }
          @interface Wrapper { Sub value(); }
          @interface A {
            @Sub(2) Sub single() default @Sub(1);
            @Sub Sub marker() default @Sub;
            Sub[] array() default {@Sub(3), @Sub(4)};
            Wrapper nested() default @Wrapper(@Sub(5));
          }
          @A int member;
        }
        """);
    var type = env.requireType("p.T");
    var a = type.innerTypes().withSimpleName("A").first().orElseThrow();
    var single = defaultValue(a, "single").as(IAnnotation.class);
    var direct = a.methods().withName("single").first().orElseThrow().annotations().first().orElseThrow();
    var marker = defaultValue(a, "marker").as(IAnnotation.class);
    var second = defaultValue(a, "array").as(IAnnotation[].class)[1];
    var nested = defaultValue(a, "nested").as(IAnnotation.class).element("value").orElseThrow().value().as(IAnnotation.class);
    var inherited = type.fields().first().orElseThrow().annotations().first().orElseThrow().element("single").orElseThrow().value().as(IAnnotation.class);
    for (var i = 0; i < 3; i++) {
      assertEquals(1, intValue(single));
      assertEquals(2, intValue(direct));
      assertEquals(0, intValue(marker));
      assertEquals(4, intValue(second));
      assertEquals(5, intValue(nested));
      assertEquals(1, intValue(inherited));
      env.reload();
    }

    register(env, "package p; public class T { @interface Sub { int value() default 0; } @interface A { @Sub(2) Sub single(); } }");
    assertNull(single.unwrap());
    assertEquals(2, intValue(direct));
  }

  @Test
  public void testReloadWithChangedArrayValues(IJavaEnvironment env) {
    var template = """
        package p;
        public class T {
          @interface Inner { int value(); }
          @interface Outer { Inner[] value(); }
          @interface Types { Class<?>[] value(); }
          @Outer(%s) int annotations;
          @Types(%s) int types;
        }
        """;
    register(env, template.formatted("{@Inner(1), @Inner(2)}", "{String.class, Long.class}"));
    var type = env.requireType("p.T");
    var annotations = fieldValue(type, "annotations").as(IAnnotation[].class);
    var types = fieldValue(type, "types").as(IType[].class);

    register(env, template.formatted("@Inner(1)", "String.class"));
    assertEquals(1, intValue(annotations[0]));
    assertNull(annotations[1].unwrap());
    assertEquals(String.class.getName(), types[0].name());
    assertEquals(Long.class.getName(), types[1].name());
    var single = fieldValue(type, "annotations").as(IAnnotation.class);
    var singleType = fieldValue(type, "types").as(IType.class);

    register(env, template.formatted("{@Inner(1), @Inner(2)}", "{String.class, Long.class}"));
    assertEquals(1, intValue(annotations[0]));
    assertEquals(1, intValue(single));
    assertEquals(String.class.getName(), types[0].name());
    assertEquals(String.class.getName(), singleType.name());

    register(env, template.formatted("{}", "{}"));
    assertNull(annotations[0].unwrap());
    assertNull(single.unwrap());
    assertEquals(String.class.getName(), types[0].name());
  }

  @Test
  public void testAnnotationAsDefaultValueOfBinaryTypeSurvivesReload(IJavaEnvironment env) {
    var type = env.requireType(BinaryFixture.class.getName());
    var sub = defaultValue(type, "sub").as(IAnnotation.class);
    assertEquals(1, intValue(sub));
    env.reload();
    assertEquals(1, intValue(sub));
    env.reload();
    assertEquals(1, intValue(sub));
  }

  @Test
  public void testClassLiteralsOfBinaryType() {
    new JavaEnvironmentWithEcjBuilder<>().withoutScoutSdk().withSourcesIncluded(false).accept(env -> {
      var type = env.requireType(BinaryFixture.class.getName());
      assertTrue(type.source().isEmpty());
      var first = defaultValue(type, "types").as(IType[].class)[0];
      var second = defaultValue(type, "types").as(IType[].class)[1].leafComponentType().orElseThrow();
      var arrayType = defaultValue(type, "arrayType").as(IType.class).leafComponentType().orElseThrow();
      for (var i = 0; i < 2; i++) {
        assertSame(env.requireType(ZipOutputStream.class.getName()).unwrap(), first.unwrap());
        assertTrue(first.methods().withName("putNextEntry").existsAny());
        assertTrue(second.methods().withName("putNextEntry").existsAny());
        assertTrue(arrayType.methods().withName("getChecksum").existsAny());
        assertEquals("FULL", defaultValue(type, "enums").as(IField[].class)[1].elementName());
        env.reload();
      }
    });
  }

  private static int intValue(IAnnotation annotation) {
    return annotation.element("value").orElseThrow().value().as(Integer.class);
  }

  private static IMetaValue fieldValue(IType type, String field) {
    return type.fields().withName(field).first().orElseThrow().annotations().first().orElseThrow().element("value").orElseThrow().value();
  }

  private static IMetaValue defaultValue(IType annotation, String method) {
    return annotation.methods().withName(method).first().orElseThrow().defaultValue().orElseThrow(() -> new AssertionError("No default value for " + method));
  }

  private static void register(IJavaEnvironment env, String source) {
    env.registerCompilationUnitOverride(source, "p", "T.java");
    env.reload();
  }

  public @interface BinaryFixture {
    Class<?>[] types() default {ZipOutputStream.class, JarOutputStream[].class};

    Class<?> arrayType() default CheckedInputStream[].class;

    FormatStyle[] enums() default {FormatStyle.SHORT, FormatStyle.FULL};

    @Sub(2)
    Sub sub() default @Sub(1);
  }

  public @interface Sub {
    int value();
  }
}
