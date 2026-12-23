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

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;

import org.eclipse.jdt.core.compiler.batch.BatchCompiler;
import org.eclipse.scout.sdk.core.java.ecj.JavaEnvironmentFactories.EmptyJavaEnvironmentFactory;
import org.eclipse.scout.sdk.core.java.model.api.IAnnotatable;
import org.eclipse.scout.sdk.core.java.model.api.IAnnotation;
import org.eclipse.scout.sdk.core.java.model.api.IField;
import org.eclipse.scout.sdk.core.java.model.api.IJavaElement;
import org.eclipse.scout.sdk.core.java.model.api.IJavaEnvironment;
import org.eclipse.scout.sdk.core.java.model.api.IMetaValue;
import org.eclipse.scout.sdk.core.java.model.api.IMethod;
import org.eclipse.scout.sdk.core.java.model.api.IMethodParameter;
import org.eclipse.scout.sdk.core.java.model.api.IType;
import org.eclipse.scout.sdk.core.java.model.api.ITypeParameter;
import org.eclipse.scout.sdk.core.java.model.api.MissingTypeException;
import org.eclipse.scout.sdk.core.java.testing.FixtureHelper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests that the Java model does not depend on the order in which its elements are accessed and that it stays usable if
 * types are changed or removed. Compiled types and the types declared in a compilation unit are accessed in separate
 * environments.
 */
@SuppressWarnings({"FoldExpressionIntoStream", "Convert2streamapi", "DynamicRegexReplaceableByCompiledPattern"})
public class EcjModelResolutionTest {

  @Test
  public void testConstantValueOfFields() {
    var expected = Map.of(
        "static final String a = \"x\"", "x",
        "static final String a = L", "l",
        "static final String a = \"a\" + L", "al",
        "final int a = 5", "5",
        "int a = 5", "5",
        "String a = L", "l",
        "String a = \"a\" + S", "as",
        "static String a = (S)", "s",
        "static final Object a = new Object()", "-",
        "Runnable a = () -> { }", "-");
    expected.forEach((declaration, value) -> {
      var sources = Map.of("C", "interface C { String S = \"s\"; }", "A", "import static p.C.S; class A { static final String L = \"l\"; " + declaration + "; }");
      forEachModel(sources, type -> assertEquals(value, constantOf(type, "a"), declaration));
    });
    for (var initializer : List.of("String.valueOf(1)", "new String(\"x\")", "new String(\"x\") { }")) {
      forEachModel(Map.of("A", "class A { static final Object a = " + initializer + "; }"), type -> assertEquals("-", constantOf(type, "a"), initializer));
    }
    forEachModel(Map.of("A", "interface A { String a = \"x\"; }"), type -> assertEquals("x", constantOf(type, "a")));
    forEachModel(Map.of("A", "class A { static final String a = A.b; static final String b = A.a; }"), type -> assertEquals("-", constantOf(type, "b").replace("A.a", "-")));
  }

  @Test
  public void testReferencesToNonConstantFields() {
    var fields = "static final Object LOG = String.valueOf(1); static final Color C = Color.RED; static int[] arr = {1}; final A other = null; int n; ";
    var expected = new LinkedHashMap<String, String>();
    for (var initializer : List.of("Color.values().length", "new int[3].length", "arr.length", "A.arr.length", "this.arr.length", "LOG", "A.LOG", "p.A.LOG", "this.LOG", "C", "other.n", "other.other", "Color.RED.f", "RED.f")) {
      expected.put(initializer, "-");
    }
    for (var initializer : List.of("Color.RED", "p.Color.RED", "RED")) {
      expected.put(initializer, "Color.RED");
    }
    expected.put("other.K", "7");
    for (var accessedFirst : List.of("a", "LOG")) {
      expected.forEach((initializer, value) -> {
        var sources = Map.of(
            "Color", "enum Color { RED; final Object f = null; }",
            "A", "import static p.Color.RED; class A { " + fields + "static final int K = 7; Object a = " + initializer + "; }");
        forEachModel(sources, type -> {
          constantOf(type, accessedFirst);
          assertEquals(value, constantOf(type, "a"), initializer + " after " + accessedFirst);
        });
      });
    }
  }

  @Test
  public void testConstantsInAnnotations() {
    for (var value : List.of("L", "(L)", "A.L", "\"\" + L", "S", "I")) {
      var sources = Map.of(
          "C", "interface C { String S = \"l\"; }",
          "Base", "class Base { static final String I = \"l\"; }",
          "Anno", "@interface Anno { String value(); }",
          "A", "import static p.C.S; class A extends Base { static final String L = \"l\"; @Anno(" + value + ") int f; @Anno(" + value + ") void m(@Anno(" + value + ") int p) { } }");
      List<Function<IType, IAnnotatable>> owners = List.of(
          type -> type.fields().withName("f").first().orElseThrow(),
          type -> type.methods().first().orElseThrow(),
          type -> type.methods().first().orElseThrow().parameters().first().orElseThrow());
      for (var owner : owners) {
        forEachModel(sources, type -> assertEquals("l", owner.apply(type).annotations().first().orElseThrow().element("value").orElseThrow().value().as(String.class), value));
      }
    }
    forEachModel(Map.of("A", "@SuppressWarnings({p.A.L, \"b\" + A.L}) class A { static final String L = \"l\"; }"), type -> assertEquals(List.of("l", "bl"),
        List.of(type.annotations().first().orElseThrow().element("value").orElseThrow().value().as(String[].class))));
  }

  @Test
  public void testParameterWithTypeVariable() {
    forEachModel(Map.of("A", "class A { <T> void m(java.util.List<? super T> x) { } }"), type -> {
      var method = type.methods().first().orElseThrow();
      assertEquals("m(java.util.List)", method.identifier());
      assertEquals("java.util.List<? super T>", method.parameters().first().orElseThrow().dataType().reference());
    });
  }

  @Test
  public void testSourceOfNestedAnnotations() {
    var nested = "@Deprecated(since = \"1\")";
    var sources = Map.of(
        "Anno", "@interface Anno { Deprecated[] value(); }",
        "A", "@Anno(" + nested + ") class A { @Anno({" + nested + "}) int f; @Anno(" + nested + ") void m(@Anno(" + nested + ") int p) { } }");
    List<Function<IType, IAnnotatable>> owners = List.of(
        type -> type,
        type -> type.fields().first().orElseThrow(),
        type -> type.methods().first().orElseThrow(),
        type -> type.methods().first().orElseThrow().parameters().first().orElseThrow());
    for (var owner : owners) {
      forEachModel(sources, type -> {
        var annotation = owner.apply(type).annotations().first().orElseThrow().element("value").orElseThrow().value().as(IAnnotation[].class)[0];
        assertEquals(nested, annotation.source().orElseThrow().asCharSequence().toString());
        assertEquals("\"1\"", annotation.element("since").orElseThrow().sourceOfExpression().orElseThrow().asCharSequence().toString());
      });
    }
  }

  @Test
  public void testDataTypeOfEnumConstants() {
    forEachModel(Map.of("A", "enum A { ONE, TWO { }; int f; static { } }"), type ->
        assertEquals(List.of("p.A", "p.A", "int"), type.fields().stream()
            .filter(f -> !f.elementName().isEmpty())
            .map(f -> f.dataType().name())
            .toList()));
  }

  @Test
  public void testLookupBeforeRegister() {
    new EmptyJavaEnvironmentFactory().accept(env -> {
      var names = List.of("p.A", "p.A$Inner", "p.A$Inner$Nested", "p.A[]", "p.A$Inner[][]");
      names.forEach(name -> assertFalse(env.exists(name), name));
      assertFalse(env.exists("p.AB"));
      assertFalse(env.registerCompilationUnitOverride("package p; class A { class Inner { class Nested { } } }", "p", "A.java"));
      names.forEach(name -> assertTrue(env.exists(name), name));
      assertFalse(env.exists("p.AB"));
    });
  }

  @Test
  public void testReloadAfterReferencedTypeHasBeenRemoved() {
    var using = "@Anno(B.class) class A extends B implements I<B> { B f; B[] g; java.util.List<B> h; <T extends B> B m(B x, B[] y) throws B { return null; } void other() { } B m2() { return null; } }";
    var sources = Map.of("B", "class B extends Exception { int q; B self; void z(B b) { } class Inner { } }", "Anno", "@interface Anno { Class<?> value(); }", "I", "interface I<T> { }", "A", using);
    for (var removed : List.of("B", "Anno", "I")) {
      forEachModel(sources, type -> {
        var env = type.javaEnvironment();
        var all = new ArrayList<IJavaElement>();
        collect(type, all, 0);
        var removedType = env.requireType("p." + removed);
        var other = type.methods().withName("other").first().orElseThrow();
        env.removeCompilationUnitOverride("p", removed + ".java");
        for (var i = 0; i < 2; i++) {
          env.reload();
          assertNull(removedType.unwrap());
          assertEquals("p.A", type.name());
          assertSame(type, other.requireDeclaringType());
          assertFalse(all.isEmpty());
        }
        env.registerCompilationUnitOverride("package p; " + sources.get(removed), "p", removed + ".java");
        env.reload();
        assertEquals("p.B", type.requireSuperClass().name());
        assertSame(type, other.requireDeclaringType());
        assertNotNull(env.requireType("p." + removed).unwrap());
      });
    }
  }

  @Test
  public void testReloadAfterTypeHasBecomeAnotherKind() {
    var b = "class B extends Exception { int q; B self; void z(B b) { } class Inner { } }";
    for (var type : List.of("B", "B[]", "B[][]", "java.util.List<B>", "java.util.List<? extends B[]>")) {
      for (var newType : List.of("int", "String", "String[]", "java.util.List<?>", "java.util.List<String>", "Missing", "Missing[]")) {
        forEachModel(Map.of("B", b, "A", "class A { " + type + " f; }"), owner -> {
          var env = owner.javaEnvironment();
          var field = owner.fields().first().orElseThrow();
          var all = new ArrayList<IJavaElement>();
          collect(field.dataType(), all, 0);
          env.removeCompilationUnitOverride("p", "B.java");
          env.registerCompilationUnitOverride("package p; class A { " + newType + " f; }", "p", "A.java");
          env.reload();
          assertSame(owner, field.requireDeclaringType());
          assertFalse(all.isEmpty());
          if (!newType.startsWith("Missing")) {
            assertEquals(newType.replaceFirst("^String", "java.lang.String").replace("<String", "<java.lang.String"), field.dataType().reference());
          }
        });
      }
    }
  }

  /**
   * Class files on the classpath refer to a type of a library that is not on the classpath.
   */
  @Test
  public void testMissingLibrary(@TempDir Path dir) throws IOException {
    var classes = compileWithoutLibrary(dir);
    var sources = Files.createDirectories(dir.resolve("src/p"));
    for (var i = 0; i < 3; i++) {
      Files.writeString(sources.resolve("A" + i + ".java"), "package p; class A" + i + " extends Base { static final Object LOG = Base.x(); void a() { } }");
      Files.writeString(sources.resolve("B" + i + ".java"), "package p; class B" + i + " { static final String C = \"c\"; int f; void m(String s) { } }");
    }
    for (var lookup : List.<BiFunction<IJavaEnvironment, String, IType>> of(IJavaEnvironment::requireType, EcjModelResolutionTest::declared)) {
      JavaEnvironmentWithEcjBuilder.create()
          .withRunningClasspath(false)
          .withAbsoluteBinaryPath(classes.toString())
          .withAbsoluteSourcePath(sources.getParent().toString())
          .accept(env -> {
            for (var i = 0; i < 3; i++) {
              var a = lookup.apply(env, "p.A" + i);
              assertEquals("-", constantOf(a, "LOG"));
              assertEquals("p.Base", a.requireSuperClass().name());
              assertEquals(List.of("lib", "log", "name"), a.requireSuperClass().fields().stream().map(IField::elementName).sorted().toList());
              assertEquals(4, a.requireSuperClass().methods().stream().count());
              assertEquals("java.lang.String", a.requireSuperClass().fields().withName("name").first().orElseThrow().dataType().name());
              assertThrows(MissingTypeException.class, () -> a.requireSuperClass().fields().withName("lib").first().orElseThrow().dataType());

              var b = lookup.apply(env, "p.B" + i);
              assertEquals("c", constantOf(b, "C"));
              assertEquals(2, b.fields().stream().count());
              assertEquals("m(java.lang.String)", b.methods().first().orElseThrow().identifier());
            }
          });
    }
  }

  @Test
  public void testCompileErrorsWithMissingLibrary(@TempDir Path dir) throws IOException {
    var classes = compileWithoutLibrary(dir);
    var sources = Files.createDirectories(dir.resolve("src"));
    write(Files.createDirectories(sources.resolve("p")).resolve("UsesMissing.java"), "package p; class UsesMissing extends Derived { }");
    write(sources.resolve("p/Valid.java"), "package p; class Valid { String s = Base.x(); }");
    JavaEnvironmentWithEcjBuilder.create()
        .withRunningClasspath(false)
        .withParseMethodBodies(true)
        .withAbsoluteBinaryPath(classes.toString())
        .withAbsoluteSourcePath(sources.toString())
        .accept(env -> {
          assertEquals(List.of(), env.compileErrors("p.Valid"));
          var errors = env.compileErrors("p.UsesMissing");
          assertTrue(errors.stream().anyMatch(e -> e.contains("lib.Lib") && e.contains("indirectly referenced")), errors::toString);
          assertEquals(List.of(), env.compileErrors("p.Valid"));
        });
  }

  /**
   * @return The folder with the class files of {@code p.Base}. The package of the class {@code lib.Lib} used by it does not exist.
   */
  private static Path compileWithoutLibrary(Path dir) throws IOException {
    var lib = dir.resolve("Lib.java");
    var base = dir.resolve("Base.java");
    var classes = dir.resolve("classes");
    Files.writeString(lib, "package lib; public class Lib { }");
    Files.writeString(base, "package p; public class Base { @Deprecated lib.Lib lib; static lib.Lib log; String name; static String x() { return null; } static lib.Lib create(lib.Lib l) { return l; } void ok() { } } class Derived extends lib.Lib { }");
    var log = new StringWriter();
    assertTrue(BatchCompiler.compile(new String[]{"--release", "21", "-d", classes.toString(), lib.toString(), base.toString()}, new PrintWriter(log), new PrintWriter(log), null), log::toString);
    Files.delete(classes.resolve("lib/Lib.class"));
    Files.delete(classes.resolve("lib"));
    return classes;
  }

  @Test
  public void testPackagesInSeveralFolders(@TempDir Path dir) throws IOException {
    var builder = JavaEnvironmentWithEcjBuilder.create().withRunningClasspath(false);
    for (var i = 0; i < 4; i++) {
      builder.withAbsoluteSourcePath(Files.createDirectories(dir.resolve("src" + i)).toString());
    }
    writeType(dir.resolve("src0"), "a", "First", "");
    writeType(dir.resolve("src1"), "a.b", "Second", "extends a.First");
    writeType(dir.resolve("src2"), "a.b", "Third", "extends Second");
    writeType(dir.resolve("src2"), "x.y.z", "Deep", "{ a.b.Third f; } class Secondary");
    writeType(dir.resolve("src3"), "a", "First", "extends Shadowed");
    writeType(dir.resolve("src3"), "", "InDefaultPackage", "");
    builder.accept(env -> {
      for (var missing : List.of("a.Third", "a.b.First", "a.b.c.First", "x.Deep", "x.y.Deep", "A.First", "a.B.Second", "a.b.second")) {
        assertFalse(env.exists(missing), missing);
      }
      assertEquals("a.b.Third", env.requireType("x.y.z.Deep").fields().first().orElseThrow().dataType().name());
      assertEquals(List.of("a.b.Third", "a.b.Second", "a.First", "java.lang.Object"), env.requireType("a.b.Third").superTypes().stream().map(IType::name).toList());
      assertTrue(env.exists("InDefaultPackage"));
      assertTrue(env.exists("java.util.concurrent.atomic.AtomicLong"));

      env.registerCompilationUnitOverride("package only.registered; class New extends a.b.Second { }", "only.registered", "New.java");
      assertEquals("a.b.Second", env.requireType("only.registered.New").requireSuperClass().name());

      writeType(dir.resolve("src3"), "added.later", "Type", "extends a.First");
      env.reload();
      assertEquals("a.First", env.requireType("added.later.Type").requireSuperClass().name());
    });
  }

  private static void writeType(Path sourceFolder, String packageName, String name, String declaration) {
    var folder = sourceFolder.resolve(packageName.replace('.', '/'));
    try {
      Files.createDirectories(folder);
    }
    catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    write(folder.resolve(name + ".java"), (packageName.isEmpty() ? "" : "package " + packageName + "; ") + "public class " + name + ' ' + declaration + " { }");
  }

  @Test
  public void testNameWithInvalidPathCharacters(@TempDir Path dir) {
    writeType(dir, "p", "A", "");
    JavaEnvironmentWithEcjBuilder.create().withRunningClasspath(false).withAbsoluteSourcePath(dir.toString()).accept(env -> {
      for (var name : List.of("p.\0.A", "p\0q.A", "p.A<java.lang.String>", "p.A<p.B>")) {
        assertFalse(env.exists(name));
      }
      assertTrue(env.exists("p.A"));
    });
  }

  @Test
  public void testReloadWithMissingParameterTypes() {
    forEachModel(Map.of("A", "class A { void m(Missing a) { } void m(Other a) { } void m(java.util.List<Missing> a, Missing[] b) { } void z(String s) { } }"), type -> {
      var methods = type.methods().stream().toList();
      var parameters = methods.stream().map(m -> m.parameters().first().orElseThrow()).toList();
      var sources = methods.stream().map(EcjModelResolutionTest::sourceOf).toList();
      for (var i = 0; i < 2; i++) {
        type.javaEnvironment().reload();
        assertEquals(sources, methods.stream().map(EcjModelResolutionTest::sourceOf).toList());
        assertEquals(methods, type.methods().stream().toList());
        assertEquals(methods, parameters.stream().map(IMethodParameter::declaringMethod).toList());
      }
      assertEquals("z(java.lang.String)", methods.getLast().identifier());
    });
  }

  @Test
  public void testSourceAfterFileHasBeenChanged(@TempDir Path dir) throws IOException {
    var file = Files.createDirectories(dir.resolve("p")).resolve("A.java");
    var original = "class A { /* comment */ int f = 100; void m() { int i; } }";
    for (var changed : List.of("package p; class A { }", "package p; /* longer comment */ class A { int g; void n() { } String s; Object o; }")) {
      Files.writeString(file, "package p; " + original);
      JavaEnvironmentWithEcjBuilder.create().withRunningClasspath(false).withAbsoluteSourcePath(dir.toString()).accept(env -> {
        var type = env.requireType("p.A");
        write(file, changed);
        assertEquals(original, type.source().orElseThrow().asCharSequence().toString());
        assertEquals("void m() { int i; }", type.methods().first().orElseThrow().source().orElseThrow().asCharSequence().toString());
        assertEquals("100", type.fields().first().orElseThrow().sourceOfInitializer().orElseThrow().asCharSequence().toString());
        env.reload();
        assertEquals(changed.substring(changed.indexOf("class")), type.source().orElseThrow().asCharSequence().toString());
      });
    }
  }

  @Test
  public void testDeletedSourceFile(@TempDir Path dir) throws IOException {
    write(Files.createDirectories(dir.resolve("p")).resolve("A.java"), "package p; class A { }");
    write(dir.resolve("p/B.java"), "package p; class B { }");
    JavaEnvironmentWithEcjBuilder.create().withRunningClasspath(false).withAbsoluteSourcePath(dir.toString()).accept(env -> {
      env.requireType("p.A");
      try {
        Files.delete(dir.resolve("p/B.java"));
      }
      catch (IOException e) {
        throw new UncheckedIOException(e);
      }
      assertFalse(env.exists("p.B"));
      assertTrue(env.exists("p.A"));
    });
  }

  private static void write(Path file, String content) {
    try {
      Files.writeString(file, content);
    }
    catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Test
  public void testOverridesSurviveClose() {
    var holder = new AtomicReference<IJavaEnvironment>();
    new EmptyJavaEnvironmentFactory().accept(env -> {
      env.registerCompilationUnitOverride("package p; class A { }", "p", "A.java");
      env.registerCompilationUnitOverride("package p; class B { }", "p", "B.java");
      env.requireType("p.A");
      holder.set(env);
    });
    var env = holder.get();
    env.registerCompilationUnitOverride("package p; class C { }", "p", "C.java");
    assertTrue(env.removeCompilationUnitOverride("p", "B.java"));
    env.reload();
    assertTrue(env.exists("p.A"));
    assertFalse(env.exists("p.B"));
    assertTrue(env.exists("p.C"));
    ((JavaEnvironmentWithEcj) env.unwrap()).close();
  }

  /**
   * Holds elements that have been obtained between the reloads.
   */
  @Test
  public void testReloadReleasesPreviousElements() {
    var numReloads = 4;
    var fields = new StringBuilder();
    var types = new StringBuilder();
    for (var i = 0; i < numReloads; i++) {
      fields.append("@Anno(X").append(i).append(".class) java.util.List<X").append(i).append("> f").append(i).append("; X").append(i).append("[] m").append(i).append("(java.util.Map<? extends X").append(i)
          .append(", ? super X").append(i).append("> p) throws E").append(i).append(" { return null; } ");
      types.append("class X").append(i).append(" { } class E").append(i).append(" extends Exception { } ");
    }
    var sources = Map.of("A", "class A { " + fields + "} " + types, "Anno", "@interface Anno { Class<?>[] value(); }");
    List<BiFunction<IField, IMethod, IType>> lookups = List.of(
        (f, m) -> f.dataType(),
        (f, m) -> f.dataType().typeArguments().findFirst().orElseThrow(),
        (f, m) -> f.annotations().first().orElseThrow().element("value").orElseThrow().value().as(IType[].class)[0],
        (f, m) -> m.requireReturnType(),
        (f, m) -> m.requireReturnType().leafComponentType().orElseThrow(),
        (f, m) -> m.exceptionTypes().findFirst().orElseThrow(),
        (f, m) -> m.parameters().first().orElseThrow().dataType().typeArguments().skip(1).findFirst().orElseThrow());
    for (var lookup : lookups) {
      forEachModel(sources, type -> {
        var held = new LinkedHashMap<IType, String>();
        var previous = new ArrayList<WeakReference<?>>();
        for (var i = 0; i < numReloads; i++) {
          var element = lookup.apply(type.fields().withName("f" + i).first().orElseThrow(), type.methods().withName("m" + i).first().orElseThrow());
          held.put(element, element.reference());
          previous.add(new WeakReference<>(type.unwrap()));
          type.javaEnvironment().reload();
          held.forEach((t, reference) -> assertEquals(reference, t.reference()));
        }
        assertReleased(previous);
        assertEquals(numReloads, held.size());
      });
    }
  }

  /**
   * The most recent reference may still be in use by the running thread.
   */
  @SuppressWarnings({"CallToSystemGC", "java:S2925", "BusyWait"})
  private static void assertReleased(Collection<WeakReference<?>> references) {
    for (var i = 0; i < 50 && references.stream().filter(ref -> ref.get() != null).count() > 1; i++) {
      System.gc();
      try {
        Thread.sleep(10);
      }
      catch (InterruptedException _) {
        Thread.currentThread().interrupt();
      }
    }
    assertTrue(references.stream().filter(ref -> ref.get() != null).count() <= 1);
  }

  /**
   * Compares all fixture types of a compilation unit with the corresponding compiled types.
   */
  @Test
  public void testFixturesAreIndependentOfAccessOrder() throws IOException {
    var fixtures = Path.of(FixtureHelper.FIXTURE_PATH);
    List<String> names;
    try (var files = Files.walk(fixtures)) {
      names = files
          .filter(Files::isRegularFile)
          .map(file -> fixtures.relativize(file).toString().replaceAll("[/\\\\]", "."))
          .filter(name -> name.endsWith(".java") && !name.contains("-info"))
          .map(name -> name.substring(0, name.length() - ".java".length()))
          .toList();
    }
    var compiled = describe(names, IJavaEnvironment::requireType);
    var declared = describe(names, EcjModelResolutionTest::declared);
    assertTrue(names.size() > 30);
    assertAll(declared.entrySet().stream().map(e -> () -> assertEquals(compiled.get(e.getKey()), e.getValue(), e.getKey())));
  }

  private static Map<String, String> describe(List<String> names, BiFunction<IJavaEnvironment, String, IType> lookup) {
    var result = new TreeMap<String, String>();
    JavaEnvironmentWithEcjBuilder.create().withSourceFolder(FixtureHelper.FIXTURE_PATH).accept(env -> names.forEach(name -> describe(lookup.apply(env, name), result)));
    return result;
  }

  private static void describe(IType type, Map<String, String> collector) {
    var name = type.name();
    collector.put(name, describeAnnotations(type) + sourceOf(type));
    type.fields().stream()
        .filter(field -> !field.elementName().isEmpty())
        .forEach(field -> collector.put(name + '#' + field.elementName(),
            field.dataType().reference() + ' ' + describe(field.constantValue().orElse(null)) + describeAnnotations(field) + sourceOf(field)));
    type.methods().stream()
        .filter(method -> method.source().isPresent())
        .forEach(method -> collector.put(name + '#' + method.identifier(), describe(method)));
    type.innerTypes().stream().forEach(inner -> describe(inner, collector));
  }

  private static String describe(IMethod method) {
    var parameters = method.parameters().stream()
        .map(p -> p.elementName() + ' ' + p.dataType().reference() + describeAnnotations(p) + sourceOf(p))
        .toList();
    return method.returnType().map(IType::reference) + " " + parameters + method.exceptionTypes().map(IType::reference).toList()
        + describe(method.defaultValue().orElse(null)) + describeAnnotations(method) + sourceOf(method);
  }

  private static String describeAnnotations(IAnnotatable owner) {
    return owner.annotations().stream()
        .map(EcjModelResolutionTest::describe)
        .toList()
        .toString();
  }

  private static String describe(IAnnotation annotation) {
    var elements = new LinkedHashMap<String, String>();
    annotation.elements().forEach((name, element) -> elements.put(name, describe(element.value()) + element.isDefault() + element.sourceOfExpression().map(s -> s.asCharSequence().toString())));
    return annotation.type().name() + elements + sourceOf(annotation);
  }

  private static String describe(IMetaValue value) {
    if (value == null) {
      return "-";
    }
    return value.type() + ":" + switch (value.type()) {
      case Array -> List.of(value.as(Object[].class)).size() + value.toString().replaceAll("\\s", "");
      case Annotation -> describe(value.as(IAnnotation.class));
      case Type -> value.as(IType.class).reference();
      default -> value.toString();
    };
  }

  private static String sourceOf(IJavaElement element) {
    return element.source().map(s -> s.start() + ":" + s.length()).orElse("-");
  }

  /**
   * Collects all elements that can be reached from the given type.
   */
  private static void collect(IType type, Collection<IJavaElement> collector, int depth) {
    if (depth > 3 || !collector.add(type)) {
      return;
    }
    Consumer<IType> next = t -> collect(t, collector, depth + 1);
    type.superClass().ifPresent(next);
    type.superInterfaces().forEach(next);
    type.typeArguments().forEach(next);
    type.leafComponentType().ifPresent(next);
    type.declaringType().ifPresent(next);
    if (type.name() == null || !type.name().startsWith("p.")) {
      return;
    }
    type.innerTypes().stream().forEach(next);
    type.typeParameters().flatMap(ITypeParameter::bounds).forEach(next);
    collectAnnotations(type, collector, next);
    for (var field : type.fields().stream().toList()) {
      collector.add(field);
      next.accept(field.dataType());
      collectAnnotations(field, collector, next);
    }
    for (var method : type.methods().stream().toList()) {
      collector.add(method);
      method.identifier();
      method.returnType().ifPresent(next);
      method.exceptionTypes().forEach(next);
      method.typeParameters().flatMap(ITypeParameter::bounds).forEach(next);
      method.parameters().stream().forEach(p -> {
        collector.add(p);
        next.accept(p.dataType());
      });
    }
  }

  private static void collectAnnotations(IAnnotatable owner, Collection<IJavaElement> collector, Consumer<IType> next) {
    for (var annotation : owner.annotations().stream().toList()) {
      collector.add(annotation);
      next.accept(annotation.type());
      annotation.elements().values().forEach(element -> {
        collector.add(element);
        element.value().as(Object.class);
      });
    }
  }

  private static String constantOf(IType type, String fieldName) {
    return type.fields().withName(fieldName).first().flatMap(IField::constantValue).map(IMetaValue::toString).orElse("-");
  }

  /**
   * Calls the consumer with the compiled type {@code p.A} and with the type declared in its compilation unit. Each call
   * uses its own environment.
   */
  private static void forEachModel(Map<String, String> sources, Consumer<IType> consumer) {
    for (var lookup : List.<BiFunction<IJavaEnvironment, String, IType>> of(IJavaEnvironment::requireType, EcjModelResolutionTest::declared)) {
      new EmptyJavaEnvironmentFactory().accept(env -> {
        sources.forEach((name, source) -> env.registerCompilationUnitOverride("package p; " + source, "p", name + ".java"));
        consumer.accept(lookup.apply(env, "p.A"));
      });
    }
  }

  private static IType declared(IJavaEnvironment env, String name) {
    return env.requireType(name).requireCompilationUnit().types().stream()
        .filter(type -> name.equals(type.name()))
        .findFirst()
        .orElseThrow();
  }
}
