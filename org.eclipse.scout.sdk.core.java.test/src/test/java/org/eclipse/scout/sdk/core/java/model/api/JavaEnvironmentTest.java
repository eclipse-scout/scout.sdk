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

import static java.util.stream.Collectors.joining;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import org.eclipse.scout.sdk.core.java.JavaTypes;
import org.eclipse.scout.sdk.core.java.apidef.Api;
import org.eclipse.scout.sdk.core.java.apidef.ApiVersion;
import org.eclipse.scout.sdk.core.java.fixture.ChildClass;
import org.eclipse.scout.sdk.core.java.fixture.apidef.IJavaApi;
import org.eclipse.scout.sdk.core.java.fixture.apidef.JavaApiProvider;
import org.eclipse.scout.sdk.core.java.model.spi.MethodSpi;
import org.eclipse.scout.sdk.core.java.testing.FixtureHelper.CoreJavaEnvironmentBinaryOnlyFactory;
import org.eclipse.scout.sdk.core.java.testing.FixtureHelper.CoreJavaEnvironmentWithSourceFactory;
import org.eclipse.scout.sdk.core.java.testing.context.ExtendWithJavaEnvironmentFactory;
import org.junit.jupiter.api.Test;

/**
 * <h3>{@link JavaEnvironmentTest}</h3>
 *
 * @since 7.0.0
 */
@ExtendWithJavaEnvironmentFactory(CoreJavaEnvironmentWithSourceFactory.class)
public class JavaEnvironmentTest {

  @Test
  public void testRemoveCompilationUnitOverride(IJavaEnvironment env) {
    env.registerCompilationUnitOverride("package p; public class Tmp {}", "p", "Tmp.java");
    env.reload();
    assertTrue(env.exists("p.Tmp"));
    assertTrue(env.removeCompilationUnitOverride("p", "Tmp.java"));
    assertFalse(env.removeCompilationUnitOverride("p", "Tmp.java"));
    env.reload();
    assertFalse(env.exists("p.Tmp"));
  }

  @Test
  public void testSharedTypeAfterFirstUserHasBeenRemoved(IJavaEnvironment env) {
    env.registerCompilationUnitOverride("package p; public class Base<A, B> { public class Inner<C> { } }", "p", "Base.java");
    var references = List.of("Base<String, Long[]>", "Base<? extends Number, Base<? super int[], ?>>", "Base<String, Long>.Inner<Integer>", "Base", "Base<String, Long>[][]",
        "java.util.Map.Entry<String, Long>");
    var fields = IntStream.range(0, references.size())
        .mapToObj(i -> references.get(i) + " f" + i + ";")
        .collect(joining(" "));
    env.registerCompilationUnitOverride("package p; public class Tmp { " + fields + " }", "p", "Tmp.java");
    env.registerCompilationUnitOverride("package p; public class Existing { " + fields + " }", "p", "Existing.java");
    env.reload();

    var first = fieldTypes(env, "p.Tmp");
    var types = fieldTypes(env, "p.Existing");
    var expected = types.stream().map(IType::reference).toList();
    IntStream.range(0, types.size()).forEach(i -> assertSame(first.get(i), types.get(i), references.get(i)));

    env.removeCompilationUnitOverride("p", "Tmp.java");
    for (var i = 0; i < 2; i++) {
      env.reload();
      assertFalse(env.exists("p.Tmp"));
      types.forEach(t -> assertNotNull(t.unwrap()));
      assertEquals(expected, types.stream().map(IType::reference).toList());
      var existing = fieldTypes(env, "p.Existing");
      IntStream.range(0, types.size()).forEach(k -> assertSame(existing.get(k), types.get(k), references.get(k)));
    }

    env.removeCompilationUnitOverride("p", "Existing.java");
    env.removeCompilationUnitOverride("p", "Base.java");
    env.reload();
    assertNull(types.getFirst().unwrap());
  }

  @Test
  public void testSharedTypeAfterFirstUserHasChanged(IJavaEnvironment env) {
    env.registerCompilationUnitOverride("package p; public class Base<A> { }", "p", "Base.java");
    var fields = "Base<String> a; String b; Base<String>[] c; Base<? extends String> d; String e;";
    env.registerCompilationUnitOverride("package p; public class First { " + fields + " }", "p", "First.java");
    env.registerCompilationUnitOverride("package p; public class Second { " + fields + " }", "p", "Second.java");
    env.reload();
    var first = fieldTypes(env, "p.First");
    var types = fieldTypes(env, "p.Second");
    var expected = types.stream().map(IType::reference).toList();
    IntStream.range(0, types.size()).forEach(i -> assertSame(first.get(i), types.get(i)));

    env.registerCompilationUnitOverride("package p; public class First { Base<Long> a; Long b; Base<Long>[] c; Base<? super Long> d; int e; }", "p", "First.java");
    for (var i = 0; i < 2; i++) {
      env.reload();
      assertEquals(expected, types.stream().map(IType::reference).toList());
      assertEquals(types, fieldTypes(env, "p.Second"));
      assertEquals("p.Base<java.lang.Long>", fieldTypes(env, "p.First").getFirst().reference());
    }
  }

  @Test
  public void testReloadWithTypeChangedToPrimitive(IJavaEnvironment env) {
    env.registerCompilationUnitOverride("package p; public class T { String a; }", "p", "T.java");
    env.reload();
    var type = fieldTypes(env, "p.T").getFirst();
    env.registerCompilationUnitOverride("package p; public class T { int a; }", "p", "T.java");
    env.reload();
    assertEquals(String.class.getName(), type.name());
    assertEquals(JavaTypes._int, fieldTypes(env, "p.T").getFirst().name());
  }

  @Test
  public void testDeclaringTypeAfterReload(IJavaEnvironment env) {
    env.registerCompilationUnitOverride("package p; public class T { static class Inner { class Nested { } } }", "p", "T.java");
    env.reload();
    var inner = env.requireType("p.T").innerTypes().first().orElseThrow();
    var nested = inner.innerTypes().first().orElseThrow();
    var entry = env.requireType(Map.Entry.class.getName());
    for (var i = 0; i < 3; i++) {
      assertSame(env.requireType("p.T"), inner.declaringType().orElseThrow());
      assertSame(inner, nested.declaringType().orElseThrow());
      assertSame(env.requireType(Map.class.getName()), entry.declaringType().orElseThrow());
      env.reload();
    }
  }

  private static List<IType> fieldTypes(IJavaEnvironment env, String typeName) {
    return env.requireType(typeName).fields().stream().map(IField::dataType).toList();
  }

  @Test
  public void testHashCodeAfterElementHasBeenRemoved(IJavaEnvironment env) {
    env.registerCompilationUnitOverride("package p; public class Tmp { int a; }", "p", "Tmp.java");
    env.reload();
    var field = env.requireType("p.Tmp").fields().first().orElseThrow();
    var hash = field.hashCode();
    env.registerCompilationUnitOverride("package p; public class Tmp { }", "p", "Tmp.java");
    env.reload();
    assertNull(field.unwrap());
    assertEquals(hash, field.hashCode());
    env.reload();
  }

  @Test
  public void testWrapReturnsSameInstanceConcurrently(IJavaEnvironment env) {
    for (var i = 0; i < 20; i++) {
      env.reload();
      var methods = env.requireType(String.class.getName()).unwrap().getMethods();
      var first = CompletableFuture.supplyAsync(() -> methods.stream().map(MethodSpi::wrap).toList());
      var second = methods.stream().map(MethodSpi::wrap).toList();
      var other = first.join();
      IntStream.range(0, second.size()).forEach(k -> assertSame(second.get(k), other.get(k)));
    }
  }

  @Test
  public void testInnerTypeQueryReusable(IJavaEnvironment env) {
    var query = env.requireType(Map.class.getName()).innerTypes();
    assertEquals(1, query.stream().count());
    assertEquals(1, query.stream().count());
    assertTrue(query.existsAny());
  }

  @Test
  public void testApiProviderAccessingEnvironmentDuringReload(IJavaEnvironment env) {
    var provider = new JavaApiProvider() {
      @Override
      public Optional<ApiVersion> version(IJavaEnvironment context) {
        var otherThread = CompletableFuture.supplyAsync(() -> context.findType(List.class.getName()));
        assertTrue(otherThread.orTimeout(10, TimeUnit.SECONDS).join().isPresent());
        var reload = CompletableFuture.runAsync(context::reload);
        reload.orTimeout(10, TimeUnit.SECONDS).join();
        return super.version(context);
      }
    };
    Api.registerProvider(IJavaApi.class, provider);
    try {
      env.api(IJavaApi.class);
    }
    finally {
      Api.unregisterProvider(IJavaApi.class);
    }
  }

  @Test
  public void testReloadOfIcuMultipleTimes(IJavaEnvironment env) {
    var packageName = "org.test";
    var fileName = "TestClass.java";

    var firstSrc = """
        package org.test;

        public class TestClass {
        }
        """;

    var secondSrc = """
        package org.test;

        public class TestClass {
        int a = 0;}
        """;

    var reload = env.registerCompilationUnitOverride(firstSrc, packageName, fileName);
    assertFalse(reload);
    var testClass = env.requireType(packageName + ".TestClass");
    assertFalse(testClass.fields().existsAny());

    reload = env.registerCompilationUnitOverride(firstSrc, packageName, fileName);
    assertFalse(reload);

    reload = env.registerCompilationUnitOverride(secondSrc, packageName, fileName);
    assertTrue(reload);
    assertFalse(testClass.fields().existsAny());
    env.reload();
    assertTrue(testClass.fields().existsAny());

    reload = env.registerCompilationUnitOverride(secondSrc, packageName, fileName);
    assertFalse(reload);
  }

  @Test
  public void testReloadWithParameterizedTypeReferences(IJavaEnvironment env) {
    var javaUtilSet = env.requireType(Set.class.getName());
    var childClass = env.requireType(ChildClass.class.getName());
    var javaUtilSetWithArgs = childClass.methods().withName("firstCase").first().orElseThrow().requireReturnType().leafComponentType().orElseThrow();
    assertNotSame(javaUtilSet, javaUtilSetWithArgs);
    assertNotSame(javaUtilSet.unwrap(), javaUtilSetWithArgs.unwrap());
    assertEquals(Set.class.getName(), javaUtilSet.name());
    assertEquals(Set.class.getName(), javaUtilSetWithArgs.name());

    env.reload();
    assertNotSame(javaUtilSet, javaUtilSetWithArgs);
    assertNotSame(javaUtilSet.unwrap(), javaUtilSetWithArgs.unwrap());
    assertEquals(Set.class.getName(), javaUtilSet.name());
    assertEquals(Set.class.getName(), javaUtilSetWithArgs.name());
  }

  @Test
  public void testReloadOfSourceType(IJavaEnvironment env) {
    testReloadOfType(env);
  }

  @Test
  public void testReloadOfBinaryType() {
    new CoreJavaEnvironmentBinaryOnlyFactory().accept(JavaEnvironmentTest::testReloadOfType);
  }

  protected static void testReloadOfType(IJavaEnvironment env) {
    var packageName = "org.eclipse.scout.test";
    var className = "ReloadTest";

    var firstSrc = "package " + packageName + ";\n\n"
        + "public class " + className + " {\n"
        + "}\n";

    var secondSrc = "package " + packageName + ";\n\n"
        + "public class " + className + " {\n"
        + "  long a = 0;"
        + "}\n";

    assertFalse(env.registerCompilationUnitOverride(firstSrc, packageName, className + JavaTypes.JAVA_FILE_SUFFIX));
    var longType = env.requireType(packageName + '.' + className);
    assertFalse(longType.fields().withName("a").existsAny());

    assertTrue(env.registerCompilationUnitOverride(secondSrc, packageName, className + JavaTypes.JAVA_FILE_SUFFIX));
    env.reload();
    assertTrue(longType.fields().withName("a").existsAny());
  }
}
