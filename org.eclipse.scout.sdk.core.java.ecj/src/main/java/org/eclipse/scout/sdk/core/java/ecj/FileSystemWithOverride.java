/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.java.ecj;

import java.io.File;
import java.io.PrintWriter;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import org.eclipse.jdt.core.compiler.CharOperation;
import org.eclipse.jdt.internal.compiler.batch.ClasspathDirectory;
import org.eclipse.jdt.internal.compiler.batch.FileSystem;
import org.eclipse.jdt.internal.compiler.env.NameEnvironmentAnswer;
import org.eclipse.jdt.internal.compiler.lookup.ModuleBinding;
import org.eclipse.scout.sdk.core.java.ecj.EcjAstCompiler.SdkLogWriter;

/**
 * <h3>{@link FileSystemWithOverride}</h3>
 *
 * @since 7.0.100
 */
public class FileSystemWithOverride extends FileSystem {

  private final JreInfo m_jreInfo;
  private final CompilationUnitOverrideSupport m_overrideSupport;
  private final Set<ClasspathEntry> m_cpEntries;
  private final Classpath[] m_allClasspaths;
  private final Map<String, Classpath[]> m_classpathsByPackage;

  protected FileSystemWithOverride(ClasspathBuilder cp, CompilationUnitOverrideSupport overrideSupport) {
    super(cp.fullClasspath().toArray(new Classpath[0]), null, false, new PrintWriter(new SdkLogWriter()));
    m_jreInfo = cp.jreInfo();
    m_cpEntries = cp.userClasspathEntries();
    m_overrideSupport = overrideSupport;
    m_allClasspaths = classpaths;
    m_classpathsByPackage = new HashMap<>();
  }

  /**
   * Executes a search using only the classpath entries that may contain the given package. This is much faster if there
   * are many folders on the classpath.
   */
  private <T> T searchInPackage(char[][] packageName, Supplier<T> search) {
    classpaths = classpathsOf(packageName);
    try {
      return search.get();
    }
    finally {
      classpaths = m_allClasspaths;
    }
  }

  /**
   * @return All classpath entries except the folders that do not contain the given package.
   */
  private Classpath[] classpathsOf(char[][] packageName) {
    if (packageName == null || packageName.length < 1) {
      return m_allClasspaths;
    }

    var relativePath = CharOperation.toString(packageName).replace('.', '/');
    var existing = m_classpathsByPackage.get(relativePath);
    if (existing != null) {
      return existing;
    }

    // a folder can only contain the package if it contains the parent package
    var result = Arrays.stream(classpathsOf(CharOperation.subarray(packageName, 0, packageName.length - 1)))
        .filter(classpath -> !(classpath instanceof ClasspathDirectory) || new File(classpath.getPath(), relativePath).isDirectory())
        .toArray(Classpath[]::new);
    m_classpathsByPackage.put(relativePath, result);
    return result;
  }

  private NameEnvironmentAnswer searchInOverrideSupport(char[] typeName, char[][] packageName) {
    var fqnWithSlash = CharOperation.concatWith(packageName, typeName, CompilationUnitOverrideSupport.SEPARATOR);
    var overrideCu = overrideSupport().get(fqnWithSlash);
    if (overrideCu != null) {
      return new NameEnvironmentAnswer(overrideCu, null);
    }
    return null;
  }

  private NameEnvironmentAnswer searchInOverrideSupport(char[][] compoundName) {
    var fqnWithSlash = CharOperation.concatWith(compoundName, CompilationUnitOverrideSupport.SEPARATOR);
    var overrideCu = overrideSupport().get(fqnWithSlash);
    if (overrideCu != null) {
      return new NameEnvironmentAnswer(overrideCu, null);
    }
    return null;
  }

  @Override
  public char[][] getModulesDeclaringPackage(char[][] packageName, char[] moduleName) {
    var classpathModules = searchInPackage(packageName, () -> super.getModulesDeclaringPackage(packageName, moduleName));
    if (hasModule(moduleName)) {
      return classpathModules; // no need to check in override as Scout does not support the module system
    }
    if (containsUnnamedModuleName(classpathModules)) {
      return classpathModules; // unnamed module already in the list: cannot add anything more
    }

    var fqnWithSlash = CharOperation.concatWith(packageName, '/');
    if (!overrideSupport().containsPackage(fqnWithSlash)) {
      return classpathModules; // nothing found in overrides
    }

    // An override was found and the unnamed module is not yet in the list: Add to existing modules
    return withUnnamedModule(classpathModules);
  }

  protected static char[][] withUnnamedModule(char[][] existing) {
    if (existing == null) {
      // no other modules: only the unnamed module is the result
      return new char[][]{ModuleBinding.UNNAMED};
    }

    // add unnamed to existing list
    var result = new char[existing.length + 1][];
    System.arraycopy(existing, 0, result, 0, existing.length);
    result[existing.length] = ModuleBinding.UNNAMED;
    return result;
  }

  protected static boolean containsUnnamedModuleName(char[][] moduleNames) {
    if (moduleNames == null || moduleNames.length < 1) {
      return false;
    }
    //noinspection Convert2streamapi
    for (var module : moduleNames) {
      if (CharOperation.equals(module, ModuleBinding.UNNAMED)) {
        return true; // unnamed module already in the list
      }
    }
    return false;
  }

  @Override
  public NameEnvironmentAnswer findType(char[][] compoundName, char[] moduleName) {
    if (!hasModule(moduleName)) {
      var answer = searchInOverrideSupport(compoundName);
      if (answer != null) {
        return answer;
      }
    }
    return searchInPackage(CharOperation.subarray(compoundName, 0, compoundName.length - 1), () -> super.findType(compoundName, moduleName));
  }

  @Override
  public NameEnvironmentAnswer findType(char[] typeName, char[][] packageName, char[] moduleName) {
    if (!hasModule(moduleName)) {
      var answer = searchInOverrideSupport(typeName, packageName);
      if (answer != null) {
        return answer;
      }
    }
    return searchInPackage(packageName, () -> super.findType(typeName, packageName, moduleName));
  }

  @Override
  public boolean isPackage(char[][] compoundName, char[] packageName) {
    var fqnWithSlash = CharOperation.concatWith(compoundName, packageName, '/');
    return overrideSupport().containsPackage(fqnWithSlash)
        || super.isPackage(compoundName, packageName);
  }

  @Override
  public boolean hasCompilationUnit(char[][] qualifiedPackageName, char[] moduleName, boolean checkCUs) {
    if (!hasModule(moduleName)) {
      for (var icu : overrideSupport().getCompilationUnits()) {
        if (CharOperation.equals(icu.getPackageName(), qualifiedPackageName)) {
          return true;
        }
      }
    }
    return super.hasCompilationUnit(qualifiedPackageName, moduleName, checkCUs);
  }

  protected static boolean hasModule(char[] moduleName) {
    return moduleName != null && moduleName.length > 0;
  }

  public CompilationUnitOverrideSupport overrideSupport() {
    return m_overrideSupport;
  }

  public Set<? extends ClasspathEntry> classpath() {
    return m_cpEntries;
  }

  public JreInfo jreInfo() {
    return m_jreInfo;
  }

  @Override
  public void cleanup() {
    m_cpEntries.clear();
    m_classpathsByPackage.clear();
    super.cleanup();
  }
}
