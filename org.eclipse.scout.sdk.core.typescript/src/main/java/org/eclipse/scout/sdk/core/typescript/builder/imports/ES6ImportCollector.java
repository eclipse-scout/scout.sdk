/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.typescript.builder.imports;

import static java.util.Collections.unmodifiableSet;
import static org.eclipse.scout.sdk.core.util.Ensure.newFail;

import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.eclipse.scout.sdk.core.typescript.IWebConstants;
import org.eclipse.scout.sdk.core.typescript.model.api.IDataType;
import org.eclipse.scout.sdk.core.util.Ensure;
import org.eclipse.scout.sdk.core.util.Strings;

public class ES6ImportCollector implements IES6ImportCollector {
  private final Map<String /* alias or data type name */, ES6ImportDescriptor> m_imports;
  private final Map<IDataType, ES6ImportDescriptor> m_descriptors;

  public ES6ImportCollector() {
    m_imports = new LinkedHashMap<>();
    m_descriptors = new HashMap<>();
  }

  @Override
  public ES6ImportDescriptor add(IDataType element, String alias) {
    var d = new ES6ImportDescriptor(Ensure.notNull(element), alias);
    var name = d.nameForSource();
    Ensure.isTrue(m_imports.get(name) == null, "Name '{}' is already used for an import.", name);
    m_imports.put(name, d);
    m_descriptors.put(element, d);
    return d;
  }

  @Override
  public ES6ImportDescriptor descriptorFor(IDataType element) {
    return m_descriptors.get(element);
  }

  @Override
  public Set<String> usedNames() {
    return unmodifiableSet(m_imports.keySet());
  }

  @Override
  public Collection<ES6ImportDescriptor> imports() {
    return m_imports.values().stream()
        .filter(Objects::nonNull) // remove reserved elements
        .toList();
  }

  @Override
  public void registerReservedName(String name) {
    var previous = m_imports.get(Ensure.notNull(name));
    if (previous != null && previous.element().containingFile().isPresent()) {
      throw newFail("Name '{}' cannot be reserved because it is already used for an import.", name);
    }
    m_imports.put(name, null);
  }

  public static String buildRelativeImportPath(Path importer, Path imported) {
    var from = importer.getParent().relativize(imported).toString().replace('\\', '/');
    if (!from.startsWith("./") && !from.startsWith("../")) {
      from = "./" + from;
    }
    return Strings.removeSuffix(Strings.removeSuffix(from, IWebConstants.TS_FILE_SUFFIX), IWebConstants.JS_FILE_SUFFIX);
  }
}
