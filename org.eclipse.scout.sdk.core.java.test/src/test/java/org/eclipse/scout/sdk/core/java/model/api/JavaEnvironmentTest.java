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
import static org.junit.jupiter.api.Assertions.assertFalse;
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
