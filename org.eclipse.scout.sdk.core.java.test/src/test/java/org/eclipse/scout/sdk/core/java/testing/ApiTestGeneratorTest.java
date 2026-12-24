/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.java.testing;

import static org.eclipse.scout.sdk.core.java.testing.SdkJavaAssertions.assertNoCompileErrors;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.eclipse.scout.sdk.core.java.apidef.Api;
import org.eclipse.scout.sdk.core.java.apidef.ApiVersion;
import org.eclipse.scout.sdk.core.java.apidef.IApiProvider;
import org.eclipse.scout.sdk.core.java.apidef.IApiSpecification;
import org.eclipse.scout.sdk.core.java.apidef.ITypeNameSupplier;
import org.eclipse.scout.sdk.core.java.apidef.MaxApiLevel;
import org.eclipse.scout.sdk.core.java.ecj.JavaEnvironmentFactories.IJavaEnvironmentFactory;
import org.eclipse.scout.sdk.core.java.ecj.JavaEnvironmentWithEcjBuilder;
import org.eclipse.scout.sdk.core.java.fixture.BaseClass;
import org.eclipse.scout.sdk.core.java.fixture.ChildClass;
import org.eclipse.scout.sdk.core.java.fixture.InterfaceWithDefaultMethods;
import org.eclipse.scout.sdk.core.java.fixture.Long;
import org.eclipse.scout.sdk.core.java.model.api.IJavaEnvironment;
import org.eclipse.scout.sdk.core.java.testing.context.ExtendWithJavaEnvironmentFactory;
import org.junit.jupiter.api.Test;

/**
 * <h3>{@link ApiTestGeneratorTest}</h3>
 *
 * @since 6.1.0
 */
@ExtendWithJavaEnvironmentFactory(ApiTestGeneratorTest.JavaEnvironmentWithSdkFactory.class)
public class ApiTestGeneratorTest {

  @Test
  public void testGeneratedSourceCompiles(IJavaEnvironment env) {
    Stream.of(BaseClass.class, ChildClass.class, InterfaceWithDefaultMethods.class)
        .forEach(c -> assertGeneratedSourceCompiles(env, c.getName(), List.of()));
  }

  @Test
  public void testReservedKeywordsAsNames(IJavaEnvironment env) {
    register(env, "public class T { int a; public void Assert() {} public static class Default {} public static class Switch {} }");
    var src = assertGeneratedSourceCompiles(env, "p.T", List.of());
    assertTrue(src.contains("var default_ = assertTypeExists(t, \"Default\");"), src);
    assertTrue(src.contains("var assert_ = assertMethodExist(t, \"Assert\");"), src);
    assertGeneratedSourceCompiles(env, Long.class.getName(), List.of());
  }

  @Test
  public void testFlagsWithSharedBits(IJavaEnvironment env) {
    register(env, "public class T { protected transient volatile int a; int b; }");
    var src = assertGeneratedSourceCompiles(env, "p.T", List.of());
    assertTrue(src.contains("assertHasFlags(t, Flags.AccPublic);"), src);
    assertTrue(src.contains("assertHasFlags(a, Flags.AccProtected | Flags.AccVolatile | Flags.AccTransient);"), src);
    assertTrue(src.contains("assertHasFlags(b, Flags.AccDefault);"), src);
  }

  @Test
  public void testNestedApiClass(IJavaEnvironment env) {
    register(env, "public class T { }");
    Api.registerProvider(INestedApi.class, new NestedApiProvider());
    try {
      var src = assertGeneratedSourceCompiles(env, "p.T", List.of(INestedApi.class));
      assertTrue(src.contains("assertHasSuperClass(t, nestedApi.ObjectType());"), src);
    }
    finally {
      Api.unregisterProvider(INestedApi.class);
    }
  }

  private static void register(IJavaEnvironment env, String source) {
    env.registerCompilationUnitOverride("package p; " + source, "p", "T.java");
    env.reload();
  }

  private static String assertGeneratedSourceCompiles(IJavaEnvironment env, String typeName, List<Class<? extends IApiSpecification>> apis) {
    var src = new ApiTestGenerator(env.requireType(typeName), apis).buildSource();
    var endOfImports = src.indexOf("/**");
    assertNoCompileErrors(env, "package gen;\n" + src.substring(0, endOfImports) + "public class Generated {\n" + src.substring(endOfImports) + "\n}", "gen", "Generated");
    return src;
  }

  public static final class JavaEnvironmentWithSdkFactory implements IJavaEnvironmentFactory {
    @Override
    public JavaEnvironmentWithEcjBuilder<?> get() {
      return new JavaEnvironmentWithEcjBuilder<>();
    }
  }

  @MaxApiLevel(1)
  public interface INestedApi extends IApiSpecification {
    default ObjectType ObjectType() {
      return Object.class::getName;
    }

    @FunctionalInterface
    interface ObjectType extends ITypeNameSupplier {
    }
  }

  private static final class NestedApiProvider implements IApiProvider {
    @Override
    public Collection<Class<? extends IApiSpecification>> knownApis() {
      return List.of(INestedApi.class);
    }

    @Override
    public Optional<ApiVersion> version(IJavaEnvironment context) {
      return Optional.of(new ApiVersion(1));
    }
  }
}
