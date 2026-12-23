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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.eclipse.scout.sdk.core.java.ecj.JavaEnvironmentFactories.EmptyJavaEnvironmentFactory;
import org.eclipse.scout.sdk.core.java.model.api.Flags;
import org.eclipse.scout.sdk.core.java.model.api.IField;
import org.eclipse.scout.sdk.core.java.model.api.IJavaElement;
import org.eclipse.scout.sdk.core.java.model.api.IJavaEnvironment;
import org.eclipse.scout.sdk.core.java.model.api.IMetaValue;
import org.eclipse.scout.sdk.core.java.model.api.IMethod;
import org.eclipse.scout.sdk.core.java.model.api.IMethodParameter;
import org.eclipse.scout.sdk.core.java.model.api.IType;
import org.eclipse.scout.sdk.core.java.model.api.MissingTypeException;
import org.eclipse.scout.sdk.core.java.testing.context.ExtendWithJavaEnvironmentFactory;
import org.eclipse.scout.sdk.core.util.SourceRange;
import org.junit.jupiter.api.Test;

/**
 * Tests the Java model for compiled types and for the types declared in a compilation unit.
 */
public class EcjModelTest {

  @Test
  @ExtendWithJavaEnvironmentFactory(EmptyJavaEnvironmentFactory.class)
  public void testConstantsInAnnotations(IJavaEnvironment env) {
    register(env, "Constants", "class Constants { static final String X = \"x\"; enum Kind { ONE } }");
    register(env, "Anno", "@interface Anno { String text(); String[] array(); Constants.Kind kind(); int number(); }");
    register(env, "A", "@Anno(text = Constants.X, array = {Constants.X, \"b\"}, kind = Constants.Kind.ONE, number = Integer.MAX_VALUE) class A { }");
    for (var type : boundAndDeclared(env, "p.A")) {
      var annotation = type.annotations().first().orElseThrow();
      assertEquals("x", annotation.element("text").orElseThrow().value().as(String.class));
      assertEquals(List.of("x", "b"), List.of(annotation.element("array").orElseThrow().value().as(String[].class)));
      assertEquals("ONE", annotation.element("kind").orElseThrow().value().as(IField.class).elementName());
      assertEquals(Integer.MAX_VALUE, annotation.element("number").orElseThrow().value().as(Integer.class));
    }
  }

  @Test
  @ExtendWithJavaEnvironmentFactory(EmptyJavaEnvironmentFactory.class)
  public void testConstantValueOfFields(IJavaEnvironment env) {
    register(env, "Constants", "class Constants { static final String X = \"x\"; enum Kind { ONE } }");
    var expected = Map.of(
        "String a = \"l\"", "l",
        "String a = L", "l",
        "String a = Constants.X", "x",
        "String a = \"a\" + L", "al",
        "int a = -Integer.MAX_VALUE", "-2147483647",
        "byte a = (byte) 5", "5",
        "Class<?> a = Constants.class", "Constants.class",
        "Object a = Constants.Kind.ONE", "Kind.ONE",
        "Object a = Constants.X", "x",
        "Object a = new Object()", "-");
    expected.forEach((declaration, value) -> {
      register(env, "A", "class A { static final String L = \"l\"; static final " + declaration + "; }");
      env.reload();
      for (var type : boundAndDeclared(env, "p.A")) {
        assertEquals(value, type.fields().withName("a").first().orElseThrow().constantValue().map(IMetaValue::toString).orElse("-"), declaration);
      }
    });
  }

  @Test
  @ExtendWithJavaEnvironmentFactory(EmptyJavaEnvironmentFactory.class)
  public void testDeclaringTypeOfArrayLength(IJavaEnvironment env) {
    for (var name : List.of("int[]", "java.lang.String[]", "int[][]")) {
      var type = env.requireType(name);
      assertSame(type, type.fields().first().orElseThrow().requireDeclaringType());
    }
  }

  @Test
  @ExtendWithJavaEnvironmentFactory(EmptyJavaEnvironmentFactory.class)
  public void testDeclaringTypeAfterWildcard(IJavaEnvironment env) {
    register(env, "Target", "class Target { int f; void m() { } class Inner { } }");
    register(env, "A", "class A { java.util.List<? extends Target> list; }");
    var wildcard = env.requireType("p.A").fields().first().orElseThrow().dataType().typeArguments().findFirst().orElseThrow();
    var target = env.requireType("p.Target");
    assertTrue(wildcard.isWildcardType());
    for (var type : List.of(wildcard, target)) {
      assertSame(type, type.fields().first().orElseThrow().requireDeclaringType());
      assertSame(type, type.methods().first().orElseThrow().requireDeclaringType());
      assertSame(target, type.innerTypes().first().orElseThrow().declaringType().orElseThrow());
    }
  }

  @Test
  @ExtendWithJavaEnvironmentFactory(EmptyJavaEnvironmentFactory.class)
  public void testSourceOfStaticInitializer(IJavaEnvironment env) {
    register(env, "A", "class A<T> { int a; { a = 1; } static { int b; } }");
    register(env, "InstanceOnly", "class InstanceOnly extends A<String> { int a; { a = 1; } }");
    register(env, "NoFields", "class NoFields { }");
    for (var type : boundAndDeclared(env, "p.A")) {
      assertEquals("static { int b; }", text(type.sourceOfStaticInitializer()));
    }
    for (var type : Stream.of("p.InstanceOnly", "p.NoFields").flatMap(name -> boundAndDeclared(env, name).stream()).toList()) {
      assertTrue(type.sourceOfStaticInitializer().isEmpty());
    }
    assertEquals("static { int b; }", text(env.requireType("p.InstanceOnly").requireSuperClass().sourceOfStaticInitializer()));
  }

  @Test
  @ExtendWithJavaEnvironmentFactory(EmptyJavaEnvironmentFactory.class)
  public void testSourceOfAnnotationElements(IJavaEnvironment env) {
    register(env, "Anno", "@interface Anno { String text() default \"d\"; Class<?>[] types(); Deprecated anno(); }");
    register(env, "A", "@Anno( text  =  \"1\"+\"2\", types = { int.class,  A.class }, anno = @Deprecated( since = \"5\" ) ) @SuppressWarnings( (\"x\") ) class A { }");
    for (var type : boundAndDeclared(env, "p.A")) {
      var source = type.requireCompilationUnit().source().orElseThrow().asCharSequence().toString();
      var expected = Map.of("text", "\"1\"+\"2\"", "types", "{ int.class,  A.class }", "anno", "@Deprecated( since = \"5\" )");
      var annotation = type.annotations().first().orElseThrow();
      expected.forEach((name, expression) -> {
        var element = annotation.element(name).orElseThrow();
        assertEquals(expression, text(element.sourceOfExpression()));
        assertEquals(source.indexOf(expression), element.sourceOfExpression().orElseThrow().start());
        assertTrue(text(element.source()).startsWith(name));
        assertTrue(text(element.source()).endsWith(expression));
      });
      assertEquals("(\"x\")", text(type.annotations().stream().toList().get(1).element("value").orElseThrow().source()));
    }
  }

  @Test
  @ExtendWithJavaEnvironmentFactory(EmptyJavaEnvironmentFactory.class)
  public void testReloadAnnotationsWithSameName(IJavaEnvironment env) {
    register(env, "Repeated", "@java.lang.annotation.Repeatable(Repeated.Container.class) @interface Repeated { String value(); @interface Container { Repeated[] value(); } }");
    register(env, "Deprecated", "@interface Deprecated { }");
    register(env, "A", "@Repeated(\"1\") @Repeated(\"2\") class A { }");
    register(env, "B", "@java.lang.Deprecated @p.Deprecated class B { }");
    var repeated = declared(env, "p.A").annotations().stream().toList();
    var bound = env.requireType("p.B").annotations().stream().toList();
    var declared = declared(env, "p.B").annotations().stream().toList();
    for (var i = 0; i < 3; i++) {
      assertEquals(List.of("1", "2"), repeated.stream().map(a -> a.element("value").orElseThrow().value().as(String.class)).toList());
      for (var annotations : List.of(bound, declared)) {
        assertEquals(List.of("java.lang.Deprecated", "p.Deprecated"), annotations.stream().map(a -> a.type().name()).toList());
      }
      env.reload();
    }
    register(env, "A", "@Repeated(\"1\") class A { }");
    env.reload();
    assertEquals("1", repeated.getFirst().element("value").orElseThrow().value().as(String.class));
    assertNull(repeated.get(1).unwrap());
  }

  @Test
  @ExtendWithJavaEnvironmentFactory(EmptyJavaEnvironmentFactory.class)
  public void testReloadWithUnresolvableAnnotation(IJavaEnvironment env) {
    register(env, "A", "@Deprecated class A { }");
    var annotations = boundAndDeclared(env, "p.A").stream().map(type -> type.annotations().first().orElseThrow()).toList();
    register(env, "A", "@Missing @Deprecated class A { }");
    env.reload();
    for (var annotation : annotations) {
      assertEquals(Deprecated.class.getName(), annotation.type().name());
    }
  }

  @Test
  @ExtendWithJavaEnvironmentFactory(EmptyJavaEnvironmentFactory.class)
  public void testReloadNestedDeclaredTypes(IJavaEnvironment env) {
    register(env, "A", "class A { class Inner { int f; class Nested { void m() { } } } }");
    var inner = declared(env, "p.A").innerTypes().first().orElseThrow();
    var field = inner.fields().first().orElseThrow();
    var nested = inner.innerTypes().first().orElseThrow();
    var method = nested.methods().first().orElseThrow();
    for (var i = 0; i < 2; i++) {
      env.reload();
      assertSame(inner, declared(env, "p.A").innerTypes().first().orElseThrow());
      assertSame(inner, field.requireDeclaringType());
      assertSame(inner, nested.declaringType().orElseThrow());
      assertSame(nested, method.requireDeclaringType());
    }
    register(env, "A", "class A { class Inner { } }");
    env.reload();
    assertEquals("p.A$Inner", inner.name());
    assertNull(nested.unwrap());
    assertNull(method.unwrap());
  }

  @Test
  @ExtendWithJavaEnvironmentFactory(EmptyJavaEnvironmentFactory.class)
  public void testSourceOfParameterizedType(IJavaEnvironment env) {
    register(env, "Base", "/** type */ class Base<T> { /** field */ T f = null; }");
    register(env, "A", "class A extends Base<String> { }");
    var base = env.requireType("p.A").requireSuperClass();
    var field = base.fields().first().orElseThrow();
    assertEquals("/** type */", text(base.javaDoc()));
    assertEquals("/** field */ T f = null;", text(field.source()));
    assertEquals("/** field */", text(field.javaDoc()));
    assertEquals("null", text(field.sourceOfInitializer()));
  }

  @Test
  @ExtendWithJavaEnvironmentFactory(EmptyJavaEnvironmentFactory.class)
  public void testSourceOfParameterAnnotations(IJavaEnvironment env) {
    register(env, "A", "class A { void m(int a, @Deprecated(since = \"1\") int b) { } }");
    for (var type : boundAndDeclared(env, "p.A")) {
      var annotation = type.methods().first().orElseThrow().parameters().stream().toList().get(1).annotations().first().orElseThrow();
      assertEquals("@Deprecated(since = \"1\")", text(annotation.source()));
      assertEquals("\"1\"", text(annotation.element("since").orElseThrow().sourceOfExpression()));
    }
  }

  @Test
  @ExtendWithJavaEnvironmentFactory(EmptyJavaEnvironmentFactory.class)
  public void testSourceOfTypeParameters(IJavaEnvironment env) {
    register(env, "A", "class A<K> { <X extends Number, Y> void m() { } }");
    register(env, "B", "class B extends A<String> { <Z> B() { } }");
    for (var type : boundAndDeclared(env, "p.A")) {
      assertEquals(List.of("K"), type.typeParameters().map(p -> text(p.source())).toList());
      assertEquals(List.of("X extends Number", "Y"), type.methods().first().orElseThrow().typeParameters().map(p -> text(p.source())).toList());
    }
    for (var type : boundAndDeclared(env, "p.B")) {
      assertEquals(List.of("Z"), type.methods().first().orElseThrow().typeParameters().map(p -> text(p.source())).toList());
    }
    var base = env.requireType("p.B").requireSuperClass();
    assertEquals(List.of("K"), base.typeParameters().map(p -> text(p.source())).toList());
    assertEquals(List.of("X extends Number", "Y"), base.methods().first().orElseThrow().typeParameters().map(p -> text(p.source())).toList());
  }

  @Test
  @ExtendWithJavaEnvironmentFactory(EmptyJavaEnvironmentFactory.class)
  public void testRecords(IJavaEnvironment env) {
    register(env, "A", "record A(@Deprecated int x, String... y) { A { } static final int Q = 1; }");
    register(env, "B", "record B(int x) { }");
    for (var type : boundAndDeclared(env, "p.A")) {
      var constructor = type.methods().stream().filter(IMethod::isConstructor).findFirst().orElseThrow();
      var parameters = constructor.parameters().stream().toList();
      assertEquals(List.of("x", "y"), parameters.stream().map(IJavaElement::elementName).toList());
      assertEquals(List.of("int", "java.lang.String[]"), parameters.stream().map(IMethodParameter::dataType).map(IType::name).toList());
      assertEquals("A(int,java.lang.String[])", constructor.identifier());
      assertTrue(Flags.isVarargs(constructor.flags()));
      assertEquals("@Deprecated int x", text(parameters.getFirst().source()));
      assertEquals("@Deprecated", text(parameters.getFirst().annotations().first().orElseThrow().source()));
      assertEquals("1", type.fields().withName("Q").first().orElseThrow().constantValue().orElseThrow().toString());
    }
    var a = env.requireType("p.A");
    assertTrue(a.fields().withName("x").first().orElseThrow().constantValue().isEmpty());
    assertTrue(env.requireType("p.B").methods().stream().allMatch(m -> m.identifier().startsWith(m.elementName())));
  }

  @Test
  @ExtendWithJavaEnvironmentFactory(EmptyJavaEnvironmentFactory.class)
  public void testArrayOfUnboundedWildcard(IJavaEnvironment env) {
    register(env, "A", "class A<E> { void m(E[] x) { } A<?> f; }");
    var method = env.requireType("p.A").fields().first().orElseThrow().dataType().methods().first().orElseThrow();
    assertEquals("?[]", method.parameters().first().orElseThrow().dataType().name());
    assertEquals("m(?[])", method.identifier());
    env.reload();
    assertEquals("m(?[])", method.identifier());
  }

  @Test
  @ExtendWithJavaEnvironmentFactory(EmptyJavaEnvironmentFactory.class)
  public void testFlagsWithUnresolvableAnnotation(IJavaEnvironment env) {
    register(env, "A", "@Missing @Deprecated interface A { @Missing int F = 1; @Missing void m(@Missing int p); }");
    for (var type : boundAndDeclared(env, "p.A")) {
      assertTrue(Flags.isInterface(type.flags()));
      assertTrue(Flags.isDeprecated(type.flags()));
      var method = type.methods().first().orElseThrow();
      var parameter = method.parameters().first().orElseThrow();
      assertFalse(Flags.isDeprecated(type.fields().first().orElseThrow().flags()));
      assertFalse(Flags.isDeprecated(method.flags()));
      assertFalse(Flags.isDeprecated(parameter.flags()));
      for (var owner : List.of(type, method, parameter)) {
        var annotation = owner.annotations().stream().toList().getFirst();
        assertThrows(MissingTypeException.class, annotation::type);
      }
    }
  }

  @Test
  @ExtendWithJavaEnvironmentFactory(EmptyJavaEnvironmentFactory.class)
  public void testDefaultPackage(IJavaEnvironment env) {
    assertSame(env.unwrap().getPackage(null), env.unwrap().getPackage(""));
    assertNull(env.unwrap().getPackage("").getElementName());
  }

  @Test
  public void testConcurrentConstantValues() {
    var numClasses = 40;
    var numThreads = 4;
    for (var round = 0; round < 15; round++) {
      new EmptyJavaEnvironmentFactory().accept(env -> {
        for (var i = 0; i < numClasses; i++) {
          var next = "C" + (i + 1) % numClasses;
          register(env, "C" + i, "import java.util.*; @SuppressWarnings(C" + i + ".A) class C" + i + "<T extends Comparable<T>> { static final String A = \"" + i + "\" + Integer.MAX_VALUE; "
              + "static final String B = " + next + ".A + Long.MIN_VALUE; final Map<String, List<T>> m = new HashMap<>(); static final " + next + "<?> N = new " + next + "<>(); }");
        }
        assertDoesNotThrow(() -> {
          try (var executor = Executors.newFixedThreadPool(numThreads)) {
            var barrier = new CyclicBarrier(numThreads);
            Callable<Void> task = () -> {
              barrier.await();
              for (var i = 0; i < numClasses; i++) {
                for (var type : boundAndDeclared(env, "p.C" + i)) {
                  var constants = type.fields().stream().map(f -> f.constantValue().map(IMetaValue::toString).orElse("-")).toList();
                  assertEquals(List.of(i + "2147483647", (i + 1) % numClasses + "2147483647-9223372036854775808", "-", "-"), constants);
                  assertEquals(i + "2147483647", type.annotations().first().orElseThrow().element("value").orElseThrow().value().as(String[].class)[0]);
                }
              }
              return null;
            };
            for (var future : executor.invokeAll(IntStream.range(0, numThreads).mapToObj(i -> task).toList())) {
              future.get();
            }
          }
        });
      });
    }
  }

  private static void register(IJavaEnvironment env, String name, String source) {
    env.registerCompilationUnitOverride("package p; " + source, "p", name + ".java");
  }

  private static IType declared(IJavaEnvironment env, String fqn) {
    return env.requireType(fqn).requireCompilationUnit().types().first().orElseThrow();
  }

  /**
   * @return The compiled type and the type of its compilation unit
   */
  private static List<IType> boundAndDeclared(IJavaEnvironment env, String fqn) {
    return List.of(env.requireType(fqn), declared(env, fqn));
  }

  @SuppressWarnings("OptionalUsedAsFieldOrParameterType")
  private static String text(Optional<SourceRange> range) {
    return range.orElseThrow().asCharSequence().toString();
  }
}
