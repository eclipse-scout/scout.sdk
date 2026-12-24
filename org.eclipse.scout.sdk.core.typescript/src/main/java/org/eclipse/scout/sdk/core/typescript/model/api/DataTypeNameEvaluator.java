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

import static java.util.stream.Collectors.joining;

import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;

import org.eclipse.scout.sdk.core.typescript.TypeScriptTypes;
import org.eclipse.scout.sdk.core.typescript.model.api.IDataType.DataTypeFlavor;
import org.eclipse.scout.sdk.core.util.Strings;

/**
 * Computes the name of an {@link IDataType}. It handles array, union and intersection types and includes type arguments
 * where available.
 */
public class DataTypeNameEvaluator {

  private final Function<IDataType, Stream<IDataType>> m_childrenSupplier;

  public DataTypeNameEvaluator() {
    this(IDataType::childTypes);
  }

  public DataTypeNameEvaluator(Function<IDataType, Stream<IDataType>> childrenSupplier) {
    m_childrenSupplier = childrenSupplier;
  }

  /**
   * Computes the name (as used in the source) of the {@link IDataType} given.
   * 
   * @param type
   *          The {@link IDataType} for which the name should be computed or {@code null} (in that case {@code null} is
   *          returned).
   * @return The computed name of the {@link IDataType}.
   */
  public String eval(IDataType type) {
    if (type == null) {
      return null;
    }
    return switch (type.flavor()) {
      case Array -> m_childrenSupplier.apply(type)
          .findFirst()
          .map(c -> boxComponentDataType(DataTypeFlavor.Array, c)).orElse("") + "[]".repeat(type.arrayDimension());
      case Union -> joinComponentDataTypes(type, " | ");
      case Intersection -> joinComponentDataTypes(type, " & ");
      case Single -> nameForSimpleDataType(type);
    };
  }

  private String joinComponentDataTypes(IDataType type, CharSequence delimiter) {
    return m_childrenSupplier.apply(type)
        .map(c -> boxComponentDataType(type.flavor(), c))
        .filter(Objects::nonNull)
        .collect(joining(delimiter));
  }

  protected String nameForSimpleDataType(IDataType type) {
    var args = type.typeArguments()
        .map(this::eval)
        .collect(joining(", "));
    if (!Strings.isEmpty(args)) {
      args = '<' + args + '>';
    }
    return nameForLeafType(type) + args;
  }

  protected String nameForLeafType(IDataType type) {
    return type.name();
  }

  protected String boxComponentDataType(DataTypeFlavor parentFlavor, IDataType componentDataType) {
    if (componentDataType == null) {
      return null;
    }
    var componentDataTypeName = eval(componentDataType);
    if (Strings.isBlank(componentDataTypeName)) {
      return null;
    }
    if (TypeScriptTypes.requiresParentheses(parentFlavor, componentDataType.flavor())) {
      return '(' + componentDataTypeName + ')';
    }
    return componentDataTypeName;
  }
}
