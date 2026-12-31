/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.s.dataobject;

import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static org.eclipse.scout.sdk.core.java.testing.SdkJavaAssertions.assertAnnotation;
import static org.eclipse.scout.sdk.core.java.testing.SdkJavaAssertions.assertHasFlags;
import static org.eclipse.scout.sdk.core.java.testing.SdkJavaAssertions.assertHasSuperClass;
import static org.eclipse.scout.sdk.core.java.testing.SdkJavaAssertions.assertHasSuperInterfaces;
import static org.eclipse.scout.sdk.core.java.testing.SdkJavaAssertions.assertMethodExist;
import static org.eclipse.scout.sdk.core.java.testing.SdkJavaAssertions.assertMethodReturnType;
import static org.eclipse.scout.sdk.core.java.testing.SdkJavaAssertions.assertNoCompileErrors;
import static org.eclipse.scout.sdk.core.s.testing.ScoutSdkAssertions.assertEqualsVersionedRefFile;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;

import org.eclipse.scout.sdk.core.java.JavaTypes;
import org.eclipse.scout.sdk.core.java.model.api.Flags;
import org.eclipse.scout.sdk.core.java.model.api.IMethod;
import org.eclipse.scout.sdk.core.java.model.api.IType;
import org.eclipse.scout.sdk.core.java.testing.context.ExtendWithJavaEnvironmentFactory;
import org.eclipse.scout.sdk.core.s.environment.IEnvironment;
import org.eclipse.scout.sdk.core.s.environment.IFuture;
import org.eclipse.scout.sdk.core.s.environment.IProgress;
import org.eclipse.scout.sdk.core.s.environment.NullProgress;
import org.eclipse.scout.sdk.core.s.environment.SdkFuture;
import org.eclipse.scout.sdk.core.s.java.apidef.IScoutApi;
import org.eclipse.scout.sdk.core.s.testing.ScoutFixtureHelper.ScoutSharedJavaEnvironmentFactory;
import org.eclipse.scout.sdk.core.s.testing.context.ClassIdAutoCreationExtension;
import org.eclipse.scout.sdk.core.s.testing.context.ExtendWithTestingEnvironment;
import org.eclipse.scout.sdk.core.s.testing.context.TestingEnvironment;
import org.eclipse.scout.sdk.core.util.Strings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import dataobject.ChildDo;
import dataobject.DoWithTypeParams;

@ExtendWith(ClassIdAutoCreationExtension.class)
@ExtendWithTestingEnvironment(primary = @ExtendWithJavaEnvironmentFactory(ScoutSharedJavaEnvironmentFactory.class))
public class DoConvenienceMethodsUpdateOperationTest {

  private static final String REF_FILE_FOLDER = "org/eclipse/scout/sdk/core/s/dataobject/";

  @Test
  public void testDo(TestingEnvironment env) {
    var javaEnvironment = env.primaryEnvironment();
    var childDo = javaEnvironment.requireType(ChildDo.class.getName());
    var sampleDo = javaEnvironment.requireType("dataobject.SampleDo");

    new DoConvenienceMethodsUpdateOperation()
        .withLineSeparator("\n")
        .withDataObjects(asList(childDo, sampleDo))
        .accept(env, new NullProgress());
    javaEnvironment.reload();

    testApiOfChildDo(assertNoCompileErrors(childDo));

    var generatedSampleDo = assertNoCompileErrors(sampleDo);
    var scoutApi = javaEnvironment.requireApi(IScoutApi.class);

    testApiOfSampleDo(generatedSampleDo);
    // check that the primitive boolean getter uses the nvl method
    var nvlMethodName = scoutApi.DoEntity().nvlMethodName();
    var isEnabledBodySource = generatedSampleDo.methods().withName("isEnabled").first().orElseThrow().sourceOfBody().orElseThrow().asCharSequence().toString();
    assertTrue(isEnabledBodySource.indexOf(nvlMethodName + "(getEnabled())") > 0);

    // validate the Collection<Object> is emitted as Collection<?>
    assertEquals("Collection<?> keys", sampleDo
        .methods()
        .withMethodIdentifier("withKeys(java.util.Collection)").first().orElseThrow()
        .parameters().first().orElseThrow()
        .source().orElseThrow()
        .toString());

    // validate that the "withEnabled" method has a Javadoc pointing to the original Javadoc of the attribute
    assertEquals("/**\n* See {@link #enabled()}.\n*/", childDo.methods().withName("withEnabled").first().orElseThrow()
        .javaDoc().orElseThrow().asCharSequence().toString());
  }

  @Test
  public void testWithTypeParametersAndOverride(TestingEnvironment env) {
    var javaEnvironment = env.primaryEnvironment();
    var childDoWithTypeArg = javaEnvironment.requireType("dataobject.ChildDoWithTypeArg");

    new DoConvenienceMethodsUpdateOperation()
        .withLineSeparator("\n")
        .withDataObjects(singletonList(childDoWithTypeArg))
        .accept(env, new NullProgress());
    javaEnvironment.reload();

    // checks the following:
    // 1. The method 'public Integer getTestAttribute()' is moved down into the generated section and gets the Generated annotation
    // 2. The single-line comment before the convenience method generated marker comment is preserved
    // 3. The method 'public ChildDoWithTypeArg withId(Long id)' gets an override annotation
    // 4. The oldAnnotatedMethodThatShouldBeRemoved is removed
    assertEqualsVersionedRefFile(javaEnvironment, REF_FILE_FOLDER, "WithTypeParametersAndOverride.txt", childDoWithTypeArg.requireCompilationUnit().source().orElseThrow().asCharSequence());
  }

  @Test
  public void testDoWithTypeParameters(TestingEnvironment env) {
    var javaEnvironment = env.primaryEnvironment();
    var doWithTypeParams = javaEnvironment.requireType(DoWithTypeParams.class.getName());

    new DoConvenienceMethodsUpdateOperation()
        .withLineSeparator("\n")
        .withDataObjects(singletonList(doWithTypeParams))
        .accept(env, new NullProgress());
    javaEnvironment.reload();

    testApiOfDoWithTypeParams(assertNoCompileErrors(doWithTypeParams));
  }

  @Test
  public void testMultipleDataObjectsInSameCompilationUnit(TestingEnvironment env) {
    var source = """
        package dataobject;

        import org.eclipse.scout.rt.dataobject.DoEntity;
        import org.eclipse.scout.rt.dataobject.DoValue;

        public class Outer {
          public static class FirstDo extends DoEntity {
            public DoValue<String> first() {
              return doValue("first");
            }

            public static class NestedDo extends DoEntity {
              public DoValue<java.math.BigDecimal> nested() {
                return doValue("nested");
              }
            }
          }

          public static class SecondDo extends DoEntity {
            public DoValue<Long> second() {
              return doValue("second");
            }

            public SecondDo withSecond(Long l) {
              second().set(l);
              return this;
            }
          }
        }
        """;
    var outer = registerSource(env, source, "dataobject", "Outer");
    var first = outer.innerTypes().withSimpleName("FirstDo").first().orElseThrow();
    var nested = first.innerTypes().withSimpleName("NestedDo").first().orElseThrow();
    var second = outer.innerTypes().withSimpleName("SecondDo").first().orElseThrow();
    updateConvenienceMethods(env, first, second, nested, first);

    assertNoCompileErrors(outer);
    assertGeneratedMethods(first, "withFirst", "getFirst");
    assertGeneratedMethods(nested, "withNested", "getNested");
    assertGeneratedMethods(second, "withSecond", "getSecond");
    var newSource = outer.source().orElseThrow().asCharSequence().toString();
    assertEquals(3, Strings.countMatches(newSource, "GENERATED CONVENIENCE METHODS"));

    updateConvenienceMethods(env, first, nested, second);
    assertEquals(newSource, outer.source().orElseThrow().asCharSequence().toString());
  }

  @Test
  public void testExistingMethodsWithSameSignature(TestingEnvironment env) {
    var source = """
        package dataobject;

        import java.util.Collection;
        import org.eclipse.scout.rt.dataobject.DoEntity;
        import org.eclipse.scout.rt.dataobject.DoList;
        import org.eclipse.scout.rt.dataobject.DoValue;

        public class ManualDo extends DoEntity {
          public enum State {A, B}

          public DoValue<State> state() {
            return doValue("state");
          }

          public DoValue<String> name() {
            return doValue("name");
          }

          public DoList<Long> values() {
            return doList("values");
          }

          public ManualDo withState(ManualDo.State s) {
            state().set(s);
            return this;
          }

          public ManualDo withName(@Deprecated final java.lang.String n) {
            name().set(n);
            return this;
          }

          public ManualDo withValues(Collection<Long> c) {
            values().updateAll(c);
            return this;
          }

          public ManualDo withValues(Long[] l) {
            values().updateAll(l);
            return this;
          }

          public ManualDo withValues(String s) {
            return withValues(new Long[] {Long.valueOf(s)});
          }
        }
        """;
    var manualDo = registerSource(env, source, "dataobject", "ManualDo");
    updateConvenienceMethods(env, manualDo);

    assertNoCompileErrors(manualDo);
    assertGeneratedMethods(manualDo, "withState", "getState", "withName", "getName", "withValues", "withValues", "getValues");
    assertEquals(3, manualDo.methods().withName("withValues").stream().count());
    assertTrue(manualDo.methods().withMethodIdentifier("withValues(java.lang.String)").existsAny());
  }

  @Test
  public void testExistingMethodsWithMissingParameterType(TestingEnvironment env) {
    var source = """
        package dataobject;

        import jakarta.annotation.Generated;
        import org.eclipse.scout.rt.dataobject.DoEntity;
        import org.eclipse.scout.rt.dataobject.DoValue;

        public class MissingTypeDo extends DoEntity {
          public DoValue<String> name() {
            return doValue("name");
          }

          public MissingTypeDo withName(MissingManual name) {
            return this;
          }

          @Generated("DoConvenienceMethodsGenerator")
          public MissingTypeDo withName(MissingGenerated name) {
            name().set(name);
            return this;
          }
        }
        """;
    var missingTypeDo = registerSource(env, source, "dataobject", "MissingTypeDo");
    updateConvenienceMethods(env, missingTypeDo);

    assertGeneratedMethods(missingTypeDo, "withName", "getName");
    var newSource = missingTypeDo.source().orElseThrow().asCharSequence().toString();
    assertTrue(newSource.contains("withName(MissingManual name)"));
    assertTrue(newSource.contains("withName(String name)"));
    assertFalse(newSource.contains("MissingGenerated"));
  }

  @Test
  public void testClosingBraceDirectlyAfterLastMember(TestingEnvironment env) {
    var source = "package dataobject; import org.eclipse.scout.rt.dataobject.*; public class CompactDo extends DoEntity { public DoValue<String> name() {return doValue(\"name\");}}";
    var compactDo = registerSource(env, source, "dataobject", "CompactDo");
    updateConvenienceMethods(env, compactDo);

    assertNoCompileErrors(compactDo);
    assertGeneratedMethods(compactDo, "withName", "getName");
  }

  @Test
  public void testClosingBraceDirectlyAfterInnerClass(TestingEnvironment env) {
    var outerStart = "package dataobject; import org.eclipse.scout.rt.dataobject.*; public class OuterDo extends DoEntity { public DoValue<String> name() {return doValue(\"name\");} ";
    var innerDo = "public static class InnerDo extends DoEntity { public DoValue<Long> id() {return doValue(\"id\");}}";
    for (var end : List.of("}", ";}", "/* } */}", " // }\n}", "\r\n\r\n}", "} // }", "} /* } */ // }\n")) {
      var outer = registerSource(env, outerStart + innerDo + end, "dataobject", "OuterDo");
      var inner = outer.innerTypes().first().orElseThrow();

      updateConvenienceMethods(env, outer);
      assertNoCompileErrors(outer);
      assertGeneratedMethods(outer, "withName", "getName");
      assertGeneratedMethods(inner);

      updateConvenienceMethods(env, outer, inner);
      assertNoCompileErrors(outer);
      assertGeneratedMethods(outer, "withName", "getName");
      assertGeneratedMethods(inner, "withId", "getId");
    }
  }

  @Test
  public void testCompilationUnitWithoutImports(TestingEnvironment env) {
    var body = """
        public class NoImportDo extends org.eclipse.scout.rt.dataobject.DoEntity {
          public org.eclipse.scout.rt.dataobject.DoList<java.math.BigDecimal> values() {
            return doList("values");
          }
        }
        """;

    var withPackage = registerSource(env, "/* package comment; */\npackage dataobject;\n\n" + body, "dataobject", "NoImportDo");
    updateConvenienceMethods(env, withPackage);
    assertNoCompileErrors(withPackage);
    assertGeneratedMethods(withPackage, "withValues", "withValues", "getValues");
    assertTrue(withPackage.requireCompilationUnit().source().orElseThrow().asCharSequence().toString().startsWith("/* package comment; */\npackage dataobject;\n\nimport "));

    var defaultPackage = registerSource(env, "/* comment */\n" + body, null, "NoImportDo");
    updateConvenienceMethods(env, defaultPackage);
    assertNoCompileErrors(defaultPackage);
    assertGeneratedMethods(defaultPackage, "withValues", "withValues", "getValues");
  }

  @Test
  public void testTypesOfSamePackageAreNotImported(TestingEnvironment env) {
    var type = registerSource(env, """
        package dataobject;
        
        import org.eclipse.scout.rt.dataobject.DoEntity;
        import org.eclipse.scout.rt.dataobject.DoList;
        import org.eclipse.scout.rt.dataobject.DoValue;
        
        public class SamePackageDo extends DoEntity {
          public DoValue<BaseDo> base() {
            return doValue("base");
          }
        
          public DoList<BaseDo> bases() {
            return doList("bases");
          }
        
          public DoValue<java.math.BigDecimal> number() {
            return doValue("number");
          }
        }
        """, "dataobject", "SamePackageDo");
    updateConvenienceMethods(env, type);
    assertNoCompileErrors(type);
    var source = type.requireCompilationUnit().source().orElseThrow().asCharSequence().toString();
    assertFalse(source.contains("import dataobject."), source);
    assertTrue(source.contains("import java.math.BigDecimal;"), source);
  }

  @Test
  public void testTypeWithSameNameAsInOwnPackageIsNotImported(TestingEnvironment env) {
    registerSource(env, """
        package other;
        
        public class BaseDo {
        }
        """, "other", "BaseDo");
    var type = registerSource(env, """
        package dataobject;
        
        import org.eclipse.scout.rt.dataobject.DoEntity;
        import org.eclipse.scout.rt.dataobject.DoValue;
        
        public class NameClashDo extends DoEntity {
          public DoValue<BaseDo> own() {
            return doValue("own");
          }
        
          public DoValue<other.BaseDo> foreign() {
            return doValue("foreign");
          }
        }
        """, "dataobject", "NameClashDo");
    updateConvenienceMethods(env, type);
    assertNoCompileErrors(type);
    var source = type.requireCompilationUnit().source().orElseThrow().asCharSequence().toString();
    assertFalse(source.contains("import other.BaseDo;"), source);
    assertTrue(source.contains("withOwn(BaseDo own)"), source);
    assertTrue(source.contains("withForeign(other.BaseDo foreign)"), source);
  }

  @Test
  public void testExistingImportOfTypeWithSameNameAsInOwnPackage(TestingEnvironment env) {
    registerSource(env, """
        package other;
        
        public class BaseDo {
        }
        """, "other", "BaseDo");
    var type = registerSource(env, """
        package dataobject;
        
        import other.BaseDo;
        
        import org.eclipse.scout.rt.dataobject.DoEntity;
        import org.eclipse.scout.rt.dataobject.DoValue;
        
        public class NameClashDo extends DoEntity {
          public DoValue<dataobject.BaseDo> own() {
            return doValue("own");
          }
        
          public DoValue<BaseDo> foreign() {
            return doValue("foreign");
          }
        }
        """, "dataobject", "NameClashDo");
    updateConvenienceMethods(env, type);
    assertNoCompileErrors(type);
    var source = type.requireCompilationUnit().source().orElseThrow().asCharSequence().toString();
    assertTrue(source.contains("withOwn(dataobject.BaseDo own)"), source);
    assertTrue(source.contains("withForeign(BaseDo foreign)"), source);
  }

  @Test
  public void testCanceledWriteIsReported(TestingEnvironment env) {
    var canceled = new SdkFuture<IType>();
    canceled.cancel(false);
    var operation = new DoConvenienceMethodsUpdateOperation() {
      @Override
      protected IFuture<IType> write(CharSequence newSource, IType dataObjectType, IEnvironment environment, IProgress progress) {
        return canceled;
      }
    }
        .withLineSeparator("\n")
        .withDataObjects(singletonList(env.primaryEnvironment().requireType(ChildDo.class.getName())));
    assertThrows(CancellationException.class, () -> operation.accept(env, new NullProgress()));
  }

  private static IType registerSource(TestingEnvironment env, CharSequence source, String packageName, String simpleName) {
    var javaEnvironment = env.primaryEnvironment();
    javaEnvironment.registerCompilationUnitOverride(source, packageName, simpleName + JavaTypes.JAVA_FILE_SUFFIX);
    javaEnvironment.reload();
    return javaEnvironment.requireType(Strings.isEmpty(packageName) ? simpleName : packageName + '.' + simpleName);
  }

  /**
   * Updates the given data objects which must all be in the same compilation unit.
   */
  private static void updateConvenienceMethods(TestingEnvironment env, IType... dataObjects) {
    var writtenSources = new ArrayList<CharSequence>();
    var operation = new DoConvenienceMethodsUpdateOperation() {
      @Override
      protected IFuture<IType> write(CharSequence newSource, IType dataObjectType, IEnvironment environment, IProgress progress) {
        writtenSources.add(newSource);
        return SdkFuture.completed(dataObjectType);
      }
    };
    operation
        .withLineSeparator("\n")
        .withDataObjects(asList(dataObjects))
        .accept(env, new NullProgress());

    assertEquals(1, writtenSources.size());
    var compilationUnit = dataObjects[0].requireCompilationUnit();
    registerSource(env, writtenSources.getFirst(), compilationUnit.containingPackage().elementName(), compilationUnit.requireMainType().elementName());
  }

  private static void assertGeneratedMethods(IType dataObject, String... expectedMethodNames) {
    assertEquals(asList(expectedMethodNames), dataObject.methods()
        .withAnnotationFrom(IScoutApi.class, IScoutApi::Generated).stream()
        .map(IMethod::elementName)
        .toList());
  }

  /**
   * @Generated with org.eclipse.scout.sdk.core.java.testing.ApiTestGenerator
   */
  private static void testApiOfChildDo(IType childDo) {
    var scoutApi = childDo.javaEnvironment().requireApi(IScoutApi.class);

    assertHasFlags(childDo, Flags.AccPublic);
    assertHasSuperClass(childDo, "dataobject.BaseDo");
    assertEquals(0, childDo.annotations().stream().count(), "annotation count");

    // fields of ChildDo
    assertEquals(0, childDo.fields().stream().count(), "field count of 'dataobject.ChildDo'");

    assertEquals(6, childDo.methods().stream().count(), "method count of 'dataobject.ChildDo'");
    var abstractNodeTestingInherit = assertMethodExist(childDo, "abstractNodeTestingInherit");
    assertMethodReturnType(abstractNodeTestingInherit, "org.eclipse.scout.rt.dataobject.DoValue<java.lang.String>");
    assertEquals(1, abstractNodeTestingInherit.annotations().stream().count(), "annotation count");
    assertAnnotation(abstractNodeTestingInherit, "java.lang.Override");
    var withAbstractNodeTestingInherit = assertMethodExist(childDo, "withAbstractNodeTestingInherit", new String[]{"java.lang.String"});
    assertMethodReturnType(withAbstractNodeTestingInherit, "dataobject.ChildDo");
    assertEquals(1, withAbstractNodeTestingInherit.annotations().stream().count(), "annotation count");
    assertAnnotation(withAbstractNodeTestingInherit, scoutApi.Generated());
    var withId = assertMethodExist(childDo, "withId", new String[]{"java.lang.CharSequence"});
    assertMethodReturnType(withId, "dataobject.ChildDo");
    assertEquals(1, withId.annotations().stream().count(), "annotation count");
    assertAnnotation(withId, scoutApi.Generated());
    var withVersions = assertMethodExist(childDo, "withVersions", new String[]{"java.util.Collection<? extends java.lang.Long>"});
    assertMethodReturnType(withVersions, "dataobject.ChildDo");
    assertEquals(1, withVersions.annotations().stream().count(), "annotation count");
    assertAnnotation(withVersions, scoutApi.Generated());
    var withVersions1 = assertMethodExist(childDo, "withVersions", new String[]{"java.lang.Long[]"});
    assertMethodReturnType(withVersions1, "dataobject.ChildDo");
    assertEquals(1, withVersions1.annotations().stream().count(), "annotation count");
    assertAnnotation(withVersions1, scoutApi.Generated());
    var withEnabled = assertMethodExist(childDo, "withEnabled", new String[]{"java.lang.Boolean"});
    assertMethodReturnType(withEnabled, "dataobject.ChildDo");
    assertEquals(1, withEnabled.annotations().stream().count(), "annotation count");
    assertAnnotation(withEnabled, scoutApi.Generated());

    assertEquals(0, childDo.innerTypes().stream().count(), "inner types count of 'ChildDo'");
  }

  /**
   * @Generated with org.eclipse.scout.sdk.core.java.testing.ApiTestGenerator
   */
  private static void testApiOfSampleDo(IType sampleDo) {
    var scoutApi = sampleDo.javaEnvironment().requireApi(IScoutApi.class);

    assertHasFlags(sampleDo, Flags.AccPublic);
    assertHasSuperClass(sampleDo, scoutApi.DoEntity());
    assertHasSuperInterfaces(sampleDo, new String[]{"dataobject.DataObjectTestInterface"});
    assertEquals(0, sampleDo.annotations().stream().count(), "annotation count");

    // fields of SampleDo
    assertEquals(0, sampleDo.fields().stream().count(), "field count of 'dataobject.SampleDo'");

    // --> manual modification
    assertEquals(16, sampleDo.methods().stream().count(), "method count of 'dataobject.SampleDo'");
    // <-- manual modification
    var enabled = assertMethodExist(sampleDo, "enabled");
    assertMethodReturnType(enabled, "org.eclipse.scout.rt.dataobject.DoValue<java.lang.Boolean>");
    assertEquals(4, enabled.annotations().stream().count(), "annotation count");
    assertAnnotation(enabled, "java.lang.Override");
    assertAnnotation(enabled, "java.lang.Deprecated");
    assertAnnotation(enabled, scoutApi.AttributeName());
    assertAnnotation(enabled, scoutApi.ValueFormat());
    var stringAttribute = assertMethodExist(sampleDo, "stringAttribute");
    assertMethodReturnType(stringAttribute, "org.eclipse.scout.rt.dataobject.DoValue<java.lang.String>");
    assertEquals(0, stringAttribute.annotations().stream().count(), "annotation count");
    var versions = assertMethodExist(sampleDo, "versions");
    assertMethodReturnType(versions, "org.eclipse.scout.rt.dataobject.DoList<java.lang.Long>");
    assertEquals(0, versions.annotations().stream().count(), "annotation count");
    var keys = assertMethodExist(sampleDo, "keys");
    assertMethodReturnType(keys, "org.eclipse.scout.rt.dataobject.DoList<java.lang.Object>");
    assertEquals(0, keys.annotations().stream().count(), "annotation count");
    var ignored = assertMethodExist(sampleDo, "ignored");
    assertMethodReturnType(ignored, "org.eclipse.scout.rt.dataobject.DoValue<java.lang.Long>");
    assertEquals(1, ignored.annotations().stream().count(), "annotation count");
    assertAnnotation(ignored, scoutApi.IgnoreConvenienceMethodGeneration());
    var withEnabled = assertMethodExist(sampleDo, "withEnabled", new String[]{"java.lang.Boolean"});
    assertMethodReturnType(withEnabled, "dataobject.SampleDo");
    assertEquals(2, withEnabled.annotations().stream().count(), "annotation count");
    assertAnnotation(withEnabled, "java.lang.Deprecated");
    assertAnnotation(withEnabled, scoutApi.Generated());
    // --> manual modification
    var getEnabled = assertMethodExist(sampleDo, "getEnabled");
    assertMethodReturnType(getEnabled, "java.lang.Boolean");
    assertEquals(2, getEnabled.annotations().stream().count(), "annotation count");
    assertAnnotation(getEnabled, "java.lang.Deprecated");
    assertAnnotation(getEnabled, scoutApi.Generated());
    // <-- manual modification
    var isEnabled = assertMethodExist(sampleDo, "isEnabled");
    // --> manual modification
    assertMethodReturnType(isEnabled, "boolean");
    // <-- manual modification
    assertEquals(2, isEnabled.annotations().stream().count(), "annotation count");
    assertAnnotation(isEnabled, "java.lang.Deprecated");
    assertAnnotation(isEnabled, scoutApi.Generated());
    var withStringAttribute = assertMethodExist(sampleDo, "withStringAttribute", new String[]{"java.lang.String"});
    assertMethodReturnType(withStringAttribute, "dataobject.SampleDo");
    assertEquals(1, withStringAttribute.annotations().stream().count(), "annotation count");
    assertAnnotation(withStringAttribute, scoutApi.Generated());
    var getStringAttribute = assertMethodExist(sampleDo, "getStringAttribute");
    assertMethodReturnType(getStringAttribute, "java.lang.String");
    assertEquals(2, getStringAttribute.annotations().stream().count(), "annotation count");
    assertAnnotation(getStringAttribute, "java.lang.Override");
    assertAnnotation(getStringAttribute, scoutApi.Generated());
    var withVersions = assertMethodExist(sampleDo, "withVersions", new String[]{"java.util.Collection<? extends java.lang.Long>"});
    assertMethodReturnType(withVersions, "dataobject.SampleDo");
    assertEquals(1, withVersions.annotations().stream().count(), "annotation count");
    assertAnnotation(withVersions, scoutApi.Generated());
    var withVersions1 = assertMethodExist(sampleDo, "withVersions", new String[]{"java.lang.Long[]"});
    assertMethodReturnType(withVersions1, "dataobject.SampleDo");
    assertEquals(1, withVersions1.annotations().stream().count(), "annotation count");
    assertAnnotation(withVersions1, scoutApi.Generated());
    var getVersions = assertMethodExist(sampleDo, "getVersions");
    assertMethodReturnType(getVersions, "java.util.List<java.lang.Long>");
    assertEquals(2, getVersions.annotations().stream().count(), "annotation count");
    assertAnnotation(getVersions, "java.lang.Override");
    assertAnnotation(getVersions, scoutApi.Generated());
    var withKeys = assertMethodExist(sampleDo, "withKeys", new String[]{"java.util.Collection<?>"});
    assertMethodReturnType(withKeys, "dataobject.SampleDo");
    assertEquals(1, withKeys.annotations().stream().count(), "annotation count");
    assertAnnotation(withKeys, scoutApi.Generated());
    var withKeys1 = assertMethodExist(sampleDo, "withKeys", new String[]{"java.lang.Object[]"});
    assertMethodReturnType(withKeys1, "dataobject.SampleDo");
    assertEquals(1, withKeys1.annotations().stream().count(), "annotation count");
    assertAnnotation(withKeys1, scoutApi.Generated());
    var getKeys = assertMethodExist(sampleDo, "getKeys");
    assertMethodReturnType(getKeys, "java.util.List<java.lang.Object>");
    assertEquals(1, getKeys.annotations().stream().count(), "annotation count");
    assertAnnotation(getKeys, scoutApi.Generated());

    assertEquals(0, sampleDo.innerTypes().stream().count(), "inner types count of 'SampleDo'");
  }


  /**
   * @Generated with org.eclipse.scout.sdk.core.java.testing.ApiTestGenerator
   */
  private static void testApiOfDoWithTypeParams(IType doWithTypeParams) {
    var scoutApi = doWithTypeParams.javaEnvironment().requireApi(IScoutApi.class);

    assertHasFlags(doWithTypeParams, Flags.AccPublic);
    assertHasSuperClass(doWithTypeParams, scoutApi.DoEntity());
    assertEquals(0, doWithTypeParams.annotations().stream().count(), "annotation count");

    // fields of DoWithTypeParams
    assertEquals(0, doWithTypeParams.fields().stream().count(), "field count of 'dataobject.DoWithTypeParams'");

    assertEquals(6, doWithTypeParams.methods().stream().count(), "method count of 'dataobject.DoWithTypeParams'");
    var versions = assertMethodExist(doWithTypeParams, "versions");
    assertMethodReturnType(versions, "org.eclipse.scout.rt.dataobject.DoList<java.lang.Long>");
    assertEquals(0, versions.annotations().stream().count(), "annotation count");
    var getT = assertMethodExist(doWithTypeParams, "getT");
    assertMethodReturnType(getT, "T");
    assertEquals(0, getT.annotations().stream().count(), "annotation count");
    var getS = assertMethodExist(doWithTypeParams, "getS");
    assertMethodReturnType(getS, "S");
    assertEquals(0, getS.annotations().stream().count(), "annotation count");
    var withVersions = assertMethodExist(doWithTypeParams, "withVersions", new String[]{"java.util.Collection<? extends java.lang.Long>"});
    assertMethodReturnType(withVersions, "dataobject.DoWithTypeParams<T,S>");
    assertEquals(1, withVersions.annotations().stream().count(), "annotation count");
    assertAnnotation(withVersions, scoutApi.Generated());
    var withVersions1 = assertMethodExist(doWithTypeParams, "withVersions", new String[]{"java.lang.Long[]"});
    assertMethodReturnType(withVersions1, "dataobject.DoWithTypeParams<T,S>");
    assertEquals(1, withVersions1.annotations().stream().count(), "annotation count");
    assertAnnotation(withVersions1, scoutApi.Generated());
    var getVersions = assertMethodExist(doWithTypeParams, "getVersions");
    assertMethodReturnType(getVersions, "java.util.List<java.lang.Long>");
    assertEquals(1, getVersions.annotations().stream().count(), "annotation count");
    assertAnnotation(getVersions, scoutApi.Generated());

    assertEquals(0, doWithTypeParams.innerTypes().stream().count(), "inner types count of 'DoWithTypeParams'");
  }
}
