/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.typescript.model.api;

import static java.util.stream.Collectors.toUnmodifiableSet;

import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.eclipse.scout.sdk.core.typescript.model.spi.NodeModuleSpi;
import org.eclipse.scout.sdk.core.typescript.model.spi.NodeModulesProviderSpi;
import org.eclipse.scout.sdk.core.util.Ensure;

/**
 * Base entry point to retrieve and remove {@link INodeModule} instances.
 */
public final class NodeModulesProvider {

  @SuppressWarnings("StaticCollection")
  private static final Map<Object, NodeModulesProviderSpi> providers = new ConcurrentHashMap<>();

  private NodeModulesProvider() {
  }

  /**
   * Register a new provider for a given context.
   *
   * @param context
   *          The context of the provider. Must not be {@code null}.
   * @param provider
   *          The provider to register or {@code null} to remove the provider of the given context.
   */
  public static void registerProvider(Object context, NodeModulesProviderSpi provider) {
    Ensure.notNull(context);
    if (provider == null) {
      providers.remove(context);
    }
    else {
      providers.put(context, provider);
    }
  }

  /**
   * @return Gets a provider for a given context.
   */
  public static Optional<NodeModulesProviderSpi> getProvider(Object context) {
    return Optional.ofNullable(context).map(providers::get);
  }

  /**
   * Removes a registered provider.
   */
  public static void removeProvider(Object context) {
    registerProvider(context, null);
  }

  /**
   * Creates a new node module.
   * 
   * @param nodeModuleDir
   *          The directory of the node module. Must not be {@code null} and should point to a directory containing a
   *          package.json file.
   * @param context
   *          The context for which the module should be created. For this context a corresponding provider must have
   *          been registered beforehand (see {@link #registerProvider(Object, NodeModulesProviderSpi)}).
   * @return The created module if the provider exists and is capable to create a module for the given path.
   */
  public static Optional<NodeModuleSpi> createNodeModule(Path nodeModuleDir, Object context) {
    return getProvider(context).flatMap(p -> p.create(nodeModuleDir));
  }

  /**
   * Removes a node module and releases all associated resources. All registered providers are asked to remove the
   * modules at the given path.
   * 
   * @param changedPath
   *          The path of the removed node module.
   * @return All modules actually removed.
   */
  public static Set<NodeModuleSpi> removeNodeModule(Path changedPath) {
    return providers.values().stream()
        .flatMap(p -> p.remove(changedPath).stream())
        .collect(toUnmodifiableSet());
  }

  /**
   * Removes all node modules of a single context and releases all associated resources. The modules of all other
   * contexts are not affected.
   *
   * @param context
   *          The context whose modules should be removed (see {@link #registerProvider(Object, NodeModulesProviderSpi)}).
   * @return All modules actually removed.
   */
  public static Set<NodeModuleSpi> clearNodeModules(Object context) {
    return getProvider(context)
        .map(NodeModulesProviderSpi::clear)
        .orElseGet(Set::of);
  }

  /**
   * Removes all node modules of all contexts and releases all associated resources. All registered providers
   * are asked to clear their modules.
   */
  public static void clearNodeModules() {
    providers.values().forEach(NodeModulesProviderSpi::clear);
  }
}
