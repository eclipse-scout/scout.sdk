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

import java.util.Collection;
import java.util.Set;

import org.eclipse.scout.sdk.core.typescript.TypeScriptTypes;
import org.eclipse.scout.sdk.core.typescript.model.api.DataTypeNameEvaluator;
import org.eclipse.scout.sdk.core.typescript.model.api.IConstantValue;
import org.eclipse.scout.sdk.core.typescript.model.api.IDataType;
import org.eclipse.scout.sdk.core.typescript.model.api.IES6Class;
import org.eclipse.scout.sdk.core.typescript.model.api.INodeElement;
import org.eclipse.scout.sdk.core.typescript.model.api.ITypeOf;

public class ES6ImportValidator implements IES6ImportValidator {

  private static final Set<String> IGNORE_TYPES = Set.of(
      "any", "unknown", "never", "void", "object", "IArguments", "Date", "RegExp", "Error", "Array",
      "PromiseLike", "Promise", "ArrayLike", "Partial", "Required", "Readonly", "Pick", "Record",
      "Exclude", "Extract", "Omit", "NonNullable", "this", "ThisType");

  private IES6ImportCollector m_collector;

  public ES6ImportValidator() {
    m_collector = new ES6ImportCollector();
  }

  @Override
  public CharSequence use(IDataType dataType) {
    return new UniqueNameEvaluator().eval(dataType);
  }

  private class UniqueNameEvaluator extends DataTypeNameEvaluator {
    @Override
    protected String nameForLeafType(IDataType type) {
      return computeUniqueNameAndRegisterUsage(type);
    }
  }

  public static boolean isBuiltInType(String name) {
    return IGNORE_TYPES.contains(name);
  }

  protected String computeUniqueNameAndRegisterUsage(IDataType type) {
    var name = type.name();
    if (type.isPrimitive()) {
      return type.constantValue()
          .flatMap(IConstantValue::value)
          .filter(CharSequence.class::isInstance)
          .map(value -> TypeScriptTypes.toStringLiteral((CharSequence) value).toString())
          .orElse(name);
    }
    if (type instanceof ITypeOf) {
      return name; // an expression cannot be imported
    }
    if (type instanceof IES6Class es6Class) {
      type = es6Class.withoutTypeArguments();
    }
    if (isBuiltInType(name) && !isDeclaredInFile(type)) {
      return name; // no import required
    }
    var collector = importCollector();
    var existing = collector.descriptorFor(type);
    if (existing != null) {
      return existing.nameForSource();
    }
    var importName = type.importName();
    var usedNames = collector.usedNames();
    var alias = usedNames.contains(importName) ? getUniqueAlias(importName, usedNames) : null;
    return collector.add(type, alias).nameForSource();
  }

  private static boolean isDeclaredInFile(INodeElement type) {
    return type instanceof IES6Class && type.containingFile().isPresent();
  }

  public static String getUniqueAlias(String origName, Collection<String> usedNames) {
    String uniqueName;
    var counter = 0;
    do {
      uniqueName = origName + counter;
      counter++;
    }
    while (usedNames.contains(uniqueName));
    return uniqueName;
  }

  @Override
  public IES6ImportCollector importCollector() {
    return m_collector;
  }

  public void setImportCollector(IES6ImportCollector collector) {
    m_collector = collector;
  }
}
