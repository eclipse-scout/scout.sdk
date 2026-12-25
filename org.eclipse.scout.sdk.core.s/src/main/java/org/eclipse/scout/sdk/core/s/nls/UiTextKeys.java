/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.s.nls;

import static java.util.stream.Collectors.toUnmodifiableSet;

import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Stream;

import org.eclipse.scout.sdk.core.s.environment.IEnvironment;
import org.eclipse.scout.sdk.core.s.environment.IProgress;

/**
 * Computes the translation keys available to the JavaScript or TypeScript code of a Node module at runtime.
 * <p>
 * The {@link ITranslationStore stores} of a Node module may contain more keys than the ones available in the browser.
 */
public final class UiTextKeys {

  private UiTextKeys() {
  }

  /**
   * Gets all keys which are part of a UiTextContributor or of a {@link ITranslationStore} of the corresponding Scout JS
   * backend module. There may be keys for which no translation exists.
   *
   * @param modulePath
   *          The path to the root folder of the Node module (the folder containing the package.json file). Must not be
   *          {@code null}.
   * @param env
   *          The {@link IEnvironment} of the request. Must not be {@code null}.
   * @param progress
   *          The {@link IProgress} monitor. Must not be {@code null}.
   * @return An unmodifiable {@link Set} with all keys available in the browser.
   */
  public static Set<String> forNodeModule(Path modulePath, IEnvironment env, IProgress progress) {
    progress.init(20, "Resolve text keys available in the browser for module '{}'.", modulePath);
    var contributedKeys = WebModuleTranslationStores.resolveTextContributors(modulePath, env, progress.newChild(10))
        .flatMap(UiTextContributor::keys);
    var backendKeys = WebModuleTranslationStores.resolveStoresFromScoutJsBackend(modulePath, env, progress.newChild(10))
        .flatMap(ITranslationStore::keys);
    return Stream.concat(contributedKeys, backendKeys).collect(toUnmodifiableSet());
  }
}
