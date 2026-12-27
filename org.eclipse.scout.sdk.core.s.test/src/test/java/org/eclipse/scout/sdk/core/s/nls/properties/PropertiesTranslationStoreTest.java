/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.s.nls.properties;

import static org.eclipse.scout.sdk.core.s.nls.TranslationStoreSupplierExtension.createEmptyStore;
import static org.eclipse.scout.sdk.core.s.nls.TranslationStoreSupplierExtension.createReadOnlyStore;
import static org.eclipse.scout.sdk.core.s.nls.TranslationStoreSupplierExtension.testingStore;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import org.eclipse.scout.rt.security.ScoutSecurityTextProviderService;
import org.eclipse.scout.sdk.core.generator.properties.PropertiesGenerator;
import org.eclipse.scout.sdk.core.java.testing.context.ExtendWithJavaEnvironmentFactory;
import org.eclipse.scout.sdk.core.s.environment.NullProgress;
import org.eclipse.scout.sdk.core.s.nls.ITranslation;
import org.eclipse.scout.sdk.core.s.nls.Language;
import org.eclipse.scout.sdk.core.s.nls.Translation;
import org.eclipse.scout.sdk.core.s.nls.TranslationStoreSupplierExtension;
import org.eclipse.scout.sdk.core.s.testing.ScoutFixtureHelper.ScoutJavaEnvironmentFactory;
import org.eclipse.scout.sdk.core.s.testing.ScoutFixtureHelper.ScoutSharedJavaEnvironmentFactory;
import org.eclipse.scout.sdk.core.s.testing.context.ExtendWithTestingEnvironment;
import org.eclipse.scout.sdk.core.s.testing.context.TestingEnvironment;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * <h3>{@link PropertiesTranslationStoreTest}</h3>
 *
 * @since 7.0.0
 */
@ExtendWith(TranslationStoreSupplierExtension.class)
@ExtendWithTestingEnvironment(primary = @ExtendWithJavaEnvironmentFactory(ScoutSharedJavaEnvironmentFactory.class), flushToDisk = true)
public class PropertiesTranslationStoreTest {

  @Test
  public void testStore(TestingEnvironment env) {
    var en = TranslationStoreSupplierExtension.EN;
    var de = Language.parseThrowingOnError("de");
    var store = testingStore(env);

    assertFalse(store.isDirty());
    assertTrue(store.isEditable());
    assertTrue(store.containsKey("key2"));
    assertFalse(store.containsKey("key__4"));
    assertEquals(3, store.keys().count());
    assertTrue(store.get("key1").isPresent());
    assertFalse(store.get("key__4").isPresent());
    assertTrue(store.get("key2", Language.LANGUAGE_DEFAULT).isPresent());
    assertFalse(store.get("key2", en).isPresent());
    assertEquals(3, store.get(Language.LANGUAGE_DEFAULT).orElseThrow().size());
    assertFalse(store.get(de).isPresent());
    assertEquals(2, store.get(en).orElseThrow().size());
    assertEquals(3, store.entries().count());
    assertEquals(3, store.languages().count());
    assertNotNull(store.service());

    // add language
    store.addNewLanguage(de);
    assertTrue(store.isDirty());
    store.reload(new NullProgress()); // revert
    assertFalse(store.isDirty());
    store.reload(new NullProgress()); // revert (should have no effect)
    assertEquals(3, store.languages().count());

    // modify and flush
    store.addNewLanguage(de); // add new language
    var toAdd = new Translation("added");
    toAdd.putText(Language.LANGUAGE_DEFAULT, "new def");
    toAdd.putText(de, "new de");
    toAdd.putText(Language.parseThrowingOnError("notexisting"), "new not existing");
    store.setTranslation(toAdd); // add new translation using the new language
    ITranslation addAndRemove = new Translation("addedAndRemoved");
    store.setTranslation(addAndRemove); // add another
    assertEquals(5, store.entries().count());
    store.removeTranslation(addAndRemove.key()); // remove the one just inserted
    assertEquals(4, store.entries().count());
    store.removeTranslation("key2"); // remove an existing one
    assertEquals(3, store.entries().count());
    assertEquals(5, store.languages().count());

    store.flush(env, new NullProgress());

    store.reload(new NullProgress()); // check if it is written
    assertEquals("new de", store.get("added", de).orElseThrow());
    assertEquals(5, store.languages().count());
    assertEquals(3, store.entries().count());
  }

  @Test
  public void testFlushWritesOnlyChangedFiles(TestingEnvironment env) {
    var key = TranslationStoreSupplierExtension.TRANSLATION_KEY_1;
    var store = testingStore(env);
    var defaultFile = (EditableTranslationFile) store.files().get(Language.LANGUAGE_DEFAULT);
    var enFile = (EditableTranslationFile) store.files().get(TranslationStoreSupplierExtension.EN);
    var envSpy = spy(env);

    var changed = new Translation(store.get(key).orElseThrow());
    changed.putText(Language.LANGUAGE_DEFAULT, "changed");
    store.setTranslation(changed);
    store.flush(envSpy, new NullProgress());
    verify(envSpy).writeResource(any(PropertiesGenerator.class), eq(defaultFile.path()), any());
    verify(envSpy, never()).writeResource(any(PropertiesGenerator.class), eq(enFile.path()), any());

    // same texts again
    store.setTranslation(changed);
    store.flush(envSpy, new NullProgress());
    verify(envSpy).writeResource(any(PropertiesGenerator.class), eq(defaultFile.path()), any());

    store.reload(new NullProgress());
    assertEquals(changed.texts(), store.get(key).orElseThrow().texts());

    // remove the last text of a language
    store.removeTranslation(key);
    store.removeTranslation(TranslationStoreSupplierExtension.TRANSLATION_KEY_3);
    store.flush(envSpy, new NullProgress());
    verify(envSpy).deleteIfExists(enFile.path());
  }

  @Test
  public void testFailedFlushIsWrittenAgain(TestingEnvironment env) {
    var key = TranslationStoreSupplierExtension.TRANSLATION_KEY_1;
    var de = Language.parseThrowingOnError("de");
    var store = testingStore(env);
    var defaultFile = (EditableTranslationFile) store.files().get(Language.LANGUAGE_DEFAULT);
    var enFile = (EditableTranslationFile) store.files().get(TranslationStoreSupplierExtension.EN);
    var failingEnv = mock(TestingEnvironment.class); // does not write anything

    store.flushFailed(); // nothing flushed yet
    assertFalse(store.isDirty());

    var changed = new Translation(store.get(key).orElseThrow());
    changed.putText(Language.LANGUAGE_DEFAULT, "changed");
    changed.putText(de, "new");
    store.setTranslation(changed);
    store.flush(failingEnv, new NullProgress());
    assertFalse(store.isDirty());
    store.flushFailed();
    assertTrue(store.isDirty());

    var envSpy = spy(env);
    store.flush(envSpy, new NullProgress());
    verify(envSpy).writeResource(any(PropertiesGenerator.class), eq(defaultFile.path()), any());
    verify(envSpy, never()).writeResource(any(PropertiesGenerator.class), eq(enFile.path()), any());
    store.reload(new NullProgress());
    assertEquals(changed.texts(), store.get(key).orElseThrow().texts());

    // the new language does not exist on disk if the flush failed
    store.addNewLanguage(Language.parseThrowingOnError("fr"));
    store.flush(failingEnv, new NullProgress());
    store.flushFailed();
    store.reload(new NullProgress());
    assertFalse(store.languages().anyMatch(Language.parseThrowingOnError("fr")::equals));
  }

  @Test
  public void testUpdateWritesEachTextOnce(TestingEnvironment env) {
    var store = testingStore(env);
    var defaultFile = spy(store.files().get(Language.LANGUAGE_DEFAULT));
    store.translationFiles().put(Language.LANGUAGE_DEFAULT, defaultFile);
    var changed = new Translation(TranslationStoreSupplierExtension.TRANSLATION_KEY_1);
    changed.putText(Language.LANGUAGE_DEFAULT, "changed");
    store.setTranslation(changed);
    verify(defaultFile, times(1)).setTranslation(changed.key(), "changed");
  }

  @Test
  public void testReadOnlyStore(TestingEnvironment env) {
    var store = createReadOnlyStore(env);
    assertFalse(store.isEditable());
    assertFalse(store.isDirty());
    store.reload(new NullProgress());
    assertFalse(store.isEditable());

    assertThrows(IllegalArgumentException.class, () -> store.addNewLanguage(Language.parseThrowingOnError("de")));

    store.flush(env, new NullProgress());
  }

  @Test
  public void testEmptyStore(TestingEnvironment env) {
    var empty = createEmptyStore(env.primaryEnvironment());

    assertFalse(empty.keys().findAny().isPresent());
    assertFalse(empty.isEditable());
    assertFalse(empty.isDirty());
  }

  @Test
  @SuppressWarnings({"unlikely-arg-type", "ConstantConditions", "EqualsBetweenInconvertibleTypes", "SimplifiableJUnitAssertion", "EqualsWithItself"})
  public void testStoreEqualsHashCode(TestingEnvironment env) {
    var store1 = ScoutJavaEnvironmentFactory.call(TranslationStoreSupplierExtension::createEmptyStore, false, false);
    var store2 = ScoutJavaEnvironmentFactory.call(TranslationStoreSupplierExtension::createEmptyStore, false, false);
    var txtSvc = env.primaryEnvironment().requireType(ScoutSecurityTextProviderService.class.getName());
    var store3 = new PropertiesTranslationStore(PropertiesTextProviderService.create(txtSvc).orElseThrow());

    assertFalse(store1.equals(null));
    assertFalse(store1.equals(store3));
    assertFalse(store1.equals(""));
    assertTrue(store1.equals(store1));

    assertNotNull(store1.toString());
    assertEquals(store1.hashCode(), store2.hashCode());
  }
}
