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
package org.eclipse.scout.sdk.core.s.nls;

import static org.eclipse.scout.sdk.core.s.nls.TranslationTestsHelper.createStore;
import static org.eclipse.scout.sdk.core.s.testing.ScoutFixtureHelper.NLS_TEST_DIR;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.eclipse.scout.sdk.core.java.model.api.IType;
import org.eclipse.scout.sdk.core.java.testing.context.ExtendWithJavaEnvironmentFactory;
import org.eclipse.scout.sdk.core.s.environment.IEnvironment;
import org.eclipse.scout.sdk.core.s.environment.IProgress;
import org.eclipse.scout.sdk.core.s.environment.NullProgress;
import org.eclipse.scout.sdk.core.s.nls.Translations.DependencyScope;
import org.eclipse.scout.sdk.core.s.testing.ScoutFixtureHelper.ScoutSharedJavaEnvironmentFactory;
import org.eclipse.scout.sdk.core.s.testing.context.ExtendWithTestingEnvironment;
import org.eclipse.scout.sdk.core.s.testing.context.TestingEnvironment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@ExtendWithTestingEnvironment(primary = @ExtendWithJavaEnvironmentFactory(ScoutSharedJavaEnvironmentFactory.class))
public class UiTextKeysTest {

  private static final Language DE = Language.parseThrowingOnError("de");
  private static final String CONTRIBUTED_KEY = "testKey1FromUiContributor";
  private static final String JAVA_KEY = "javaKey";
  private static final String BACKEND_KEY = "backendKey";
  private static final Map<Language, String> TEXTS = Map.of(Language.LANGUAGE_DEFAULT, "def", DE, "de");

  private ITranslationStore m_contributorStore;
  private ITranslationStoreSupplier m_supplier;

  @BeforeEach
  public void before() {
    m_contributorStore = createStoreWithTexts("test.ContributorTextProviderService", 100.00d, CONTRIBUTED_KEY, JAVA_KEY);
    var otherStoreOfContributorModule = createStoreWithTexts("test.OtherTextProviderService", 200.00d, "otherKey");
    var backendStore = createStoreWithTexts("test.BackendTextProviderService", 300.00d, BACKEND_KEY);
    m_supplier = new ITranslationStoreSupplier() {
      @Override
      public Stream<ITranslationStore> visibleStoresForJavaModule(Path modulePath, IEnvironment env, IProgress progress) {
        return modulePath.equals(NLS_TEST_DIR) ? Stream.of(backendStore) : Stream.of(m_contributorStore, otherStoreOfContributorModule);
      }

      @Override
      public Stream<IType> visibleTextContributorsForJavaModule(Path modulePath, IEnvironment env, IProgress progress) {
        return Stream.empty();
      }

      @Override
      public Optional<ITranslationStore> createStoreForService(IType textService, IProgress progress) {
        return Optional.empty();
      }
    };
    Translations.registerStoreSupplier(m_supplier);
    Translations.registerUiTextContributor(TranslationStoreSupplierExtension.TEST_DEPENDENCY_NAME, TranslationStoreSupplierExtension.TEST_UI_CONTRIBUTOR_FQN);
  }

  @AfterEach
  public void after() {
    Translations.removeUiTextContributor(TranslationStoreSupplierExtension.TEST_DEPENDENCY_NAME);
    Translations.removeStoreSupplier(m_supplier);
  }

  @Test
  public void testForNodeModule(TestingEnvironment env) {
    var keys = UiTextKeys.forNodeModule(NLS_TEST_DIR, env, new NullProgress());
    assertTrue(keys.contains(CONTRIBUTED_KEY));
    assertTrue(keys.contains(BACKEND_KEY));
    assertFalse(keys.contains(JAVA_KEY));
  }

  @Test
  public void testStoresOfNodeModuleAreComplete(TestingEnvironment env) {
    var keys = Translations.storesForModule(NLS_TEST_DIR, env, new NullProgress(), DependencyScope.NODE)
        .flatMap(ITranslationStore::keys)
        .sorted()
        .toList();
    assertEquals(List.of(BACKEND_KEY, JAVA_KEY, CONTRIBUTED_KEY), keys);
  }

  @Test
  public void testKeyNotAvailableInBrowserIsNotOverwritten(TestingEnvironment env) {
    var manager = Translations.createManager(NLS_TEST_DIR, env, new NullProgress(), DependencyScope.NODE).orElseThrow();
    var target = manager.allStores()
        .filter(s -> s.service().equals(m_contributorStore.service()))
        .findAny()
        .orElseThrow();
    assertEquals(TranslationValidator.KEY_ALREADY_EXISTS_ERROR, TranslationValidator.validateKey(manager, target, JAVA_KEY));

    var info = manager.importTranslations(List.of(
        List.of("key", Language.LANGUAGE_DEFAULT.displayName()),
        List.of(JAVA_KEY, "imported")), "key", target);
    assertEquals(1, info.result());
    assertEquals(Map.of(Language.LANGUAGE_DEFAULT, "imported", DE, "de"), m_contributorStore.get(JAVA_KEY).orElseThrow().texts());
  }

  private static ITranslationStore createStoreWithTexts(String fqn, double order, String... keys) {
    var store = (IEditableTranslationStore) createStore(fqn, order, Map.of());
    for (var key : keys) {
      var translation = new Translation(key);
      TEXTS.forEach(translation::putText);
      store.setTranslation(translation);
    }
    return store;
  }
}
