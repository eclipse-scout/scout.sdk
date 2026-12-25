/*
 * Copyright (c) 2010, 2023 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.s.nls;

import static java.util.Arrays.asList;
import static java.util.stream.Collectors.toSet;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;

import org.eclipse.scout.sdk.core.java.testing.context.ExtendWithJavaEnvironmentFactory;
import org.eclipse.scout.sdk.core.s.environment.NullProgress;
import org.eclipse.scout.sdk.core.s.testing.ScoutFixtureHelper;
import org.eclipse.scout.sdk.core.s.testing.ScoutFixtureHelper.ScoutSharedJavaEnvironmentFactory;
import org.eclipse.scout.sdk.core.s.testing.context.ExtendWithTestingEnvironment;
import org.eclipse.scout.sdk.core.s.testing.context.TestingEnvironment;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

@ExtendWith(TranslationStoreSupplierExtension.class)
@ExtendWithTestingEnvironment(primary = @ExtendWithJavaEnvironmentFactory(ScoutSharedJavaEnvironmentFactory.class))
public class WebModuleTranslationStoresTest {

  @Test
  public void testLoadKeysForJsModule(TestingEnvironment env) {
    var keysVisibleForJs = WebModuleTranslationStores
        .allForNodeModule(ScoutFixtureHelper.NLS_TEST_DIR, env, new NullProgress())
        .flatMap(ITranslationStore::keys)
        .collect(toSet());
    assertEquals(new HashSet<>(asList(
        TranslationStoreSupplierExtension.TRANSLATION_KEY_1,
        TranslationStoreSupplierExtension.TRANSLATION_KEY_2,
        TranslationStoreSupplierExtension.TRANSLATION_KEY_3)), keysVisibleForJs);
  }

  @Test
  public void testFindIncludedModuleWithUpperCaseName(@TempDir Path root) throws IOException {
    var source = Files.createDirectory(root.resolve("MyApp.Ui"));
    var target = Files.createDirectory(root.resolve("MyApp.app"));
    assertEquals(target, WebModuleTranslationStores.findIncludedModuleByNamingConvention(source, ".ui", ".app"));
    assertNull(WebModuleTranslationStores.findIncludedModuleByNamingConvention(source, ".ui.html", ".app"));
  }

  @Test
  public void testVisibleUiTextContributorNamesReturnsEmptyIfNothingFound() {
    assertEquals(0, WebModuleTranslationStores.getTextContributorsReferencedInPackageJson("").count());
  }
}
