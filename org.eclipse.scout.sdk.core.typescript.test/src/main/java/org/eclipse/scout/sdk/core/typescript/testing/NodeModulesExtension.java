/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.typescript.testing;

import static org.eclipse.scout.sdk.core.testing.ExtensionContextUtils.findAnnotationContext;
import static org.eclipse.scout.sdk.core.testing.ExtensionContextUtils.registerCloseAction;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map.Entry;
import java.util.Optional;

import org.eclipse.scout.sdk.core.typescript.model.api.INodeModule;
import org.eclipse.scout.sdk.core.typescript.model.api.NodeModulesProvider;
import org.eclipse.scout.sdk.core.typescript.testing.spi.TestingNodeModulesProviderSpi;
import org.eclipse.scout.sdk.core.util.Ensure;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolutionException;
import org.junit.jupiter.api.extension.ParameterResolver;

public class NodeModulesExtension implements BeforeEachCallback, ParameterResolver {

  private static final Path WORKING_DIR = Paths.get("").toAbsolutePath();

  @Override
  public boolean supportsParameter(ParameterContext parameterContext, ExtensionContext extensionContext) throws ParameterResolutionException {
    return INodeModule.class.equals(parameterContext.getParameter().getType())
        && extensionContext.getTestMethod().isPresent() // the provider is registered for test methods only
        && findAnnotation(extensionContext).isPresent();
  }

  @Override
  public Object resolveParameter(ParameterContext parameterContext, ExtensionContext extensionContext) throws ParameterResolutionException {
    return findAnnotation(extensionContext)
        .map(ExtendWithNodeModules::value)
        .map(name -> pathToFixtureConfig(name, extensionContext.getRequiredTestClass()))
        .map(path -> NodeModulesProvider.createNodeModule(path, extensionContext).orElseThrow().api())
        .orElseThrow();
  }

  protected static Path pathToFixtureConfig(String name, Class<?> testClass) {
    var fullName = Ensure.notBlank(name);
    var suffix = ".xml";
    if (!fullName.endsWith(suffix)) {
      fullName += suffix;
    }
    var file = WORKING_DIR
        .resolve("src/test/resources")
        .resolve(testClass.getPackageName().replace('.', '/'))
        .resolve(fullName);
    return Ensure.isFile(file);
  }

  public static Optional<ExtendWithNodeModules> findAnnotation(ExtensionContext extensionContext) {
    return findAnnotationContext(extensionContext, ExtendWithNodeModules.class)
        .map(Entry::getKey);
  }

  @Override
  public void beforeEach(ExtensionContext context) {
    registerCloseAction(context, NodeModulesProvider.class, () -> {
      NodeModulesProvider.clearNodeModules(context);
      NodeModulesProvider.removeProvider(context);
    });
    NodeModulesProvider.registerProvider(context, new TestingNodeModulesProviderSpi());
  }
}
