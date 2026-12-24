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

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

import org.eclipse.scout.sdk.core.typescript.model.api.IDataType.DataTypeFlavor;
import org.eclipse.scout.sdk.core.util.CompositeObject;

/**
 * Evaluator that checks if an {@link IDataType} can be assigned to other {@link IDataType datatypes} (assignment
 * compatible)
 */
public class DataTypeAssignableEvaluator implements Predicate<IDataType> {

  private final IDataType m_childType;
  private final Function<IDataType, Stream<IDataType>> m_childrenSupplier;
  private final boolean m_childIsArray;
  private final boolean m_requiresInstanceOfCheck;
  private final Set<CompositeObject> m_activeChecks; // child and base types currently evaluated

  public DataTypeAssignableEvaluator(IDataType child) {
    this(child, IDataType::childTypes);
  }

  public DataTypeAssignableEvaluator(IDataType child, Function<IDataType, Stream<IDataType>> childrenSupplier) {
    this(child, childrenSupplier, new HashSet<>());
  }

  private DataTypeAssignableEvaluator(IDataType child, Function<IDataType, Stream<IDataType>> childrenSupplier, Set<CompositeObject> activeChecks) {
    m_activeChecks = activeChecks;
    m_childType = child;
    m_childIsArray = child.flavor() == DataTypeFlavor.Array;
    m_childrenSupplier = childrenSupplier;
    m_requiresInstanceOfCheck = isInstanceOfCheckRequired(child);
  }

  private static boolean isInstanceOfCheckRequired(IDataType child) {
    if (!(child instanceof IES6Class clazz)) {
      return false;
    }
    return !clazz.isEnum() && !clazz.isTypeAlias();
  }

  /**
   * Checks if the child {@link IDataType} this evaluator was created with, can be assigned to the {@link IDataType}
   * given.
   * 
   * @param base
   *          The {@link IDataType} to check against.
   * @return {@code true} if the {@link IDataType} of this evaluator can be assigned to the given {@link IDataType}.
   *         Meaning the given {@link IDataType} is more "open" or the same as the {@link IDataType} of this evaluator.
   */
  public boolean fulfills(IDataType base) {
    if (base == null) {
      return false;
    }
    var check = new CompositeObject(m_childType, base);
    if (!m_activeChecks.add(check)) {
      return true; // recursive type: the result depends on the other parts of the type only
    }
    try {
      return new DataTypeFulfillsEvaluator(this, m_childrenSupplier).fulfills(base) || allChildTypesFulfill(base);
    }
    finally {
      m_activeChecks.remove(check);
    }
  }

  /**
   * A union, type alias or typeof type can be assigned if all of its child types can be assigned.
   */
  private boolean allChildTypesFulfill(IDataType base) {
    if (m_childType.flavor() != DataTypeFlavor.Union && !isTypeAlias(m_childType) && !(m_childType instanceof ITypeOf)) {
      return false;
    }
    var childTypes = m_childrenSupplier.apply(m_childType).toList();
    return !childTypes.isEmpty() && childTypes.stream().allMatch(c -> evaluatorFor(c).fulfills(base));
  }

  /**
   * @return The type of the elements after removing the given number of dimensions from the given array. This is still an
   * array if it has more dimensions. {@code null} if the component type of the array is unknown.
   */
  private IDataType arrayElementType(IDataType array, int dimensionsToRemove) {
    var remainingDimension = array.arrayDimension() - dimensionsToRemove;
    return m_childrenSupplier.apply(array)
        .findAny()
        .map(component -> remainingDimension > 0 ? component.createArrayType(remainingDimension) : component)
        .orElse(null);
  }

  private DataTypeAssignableEvaluator evaluatorFor(IDataType child) {
    return new DataTypeAssignableEvaluator(child, m_childrenSupplier, m_activeChecks);
  }

  private static boolean isTypeAlias(IDataType type) {
    return type instanceof IES6Class clazz && clazz.isTypeAlias();
  }

  private static boolean isSamePrimitive(IDataType a, IDataType b) {
    return a.isPrimitive() && b.isPrimitive()
        && a.constantValue().isEmpty() && b.constantValue().isEmpty()
        && Objects.equals(a.name(), b.name());
  }

  @Override
  public boolean test(IDataType dataType) {
    if (m_childType == dataType || isSamePrimitive(m_childType, dataType)) {
      return true;
    }
    if (m_childIsArray) {
      if (dataType.flavor() != DataTypeFlavor.Array) {
        return false;
      }
      var commonDimension = Math.min(m_childType.arrayDimension(), dataType.arrayDimension());
      var childElementType = arrayElementType(m_childType, commonDimension);
      var baseElementType = arrayElementType(dataType, commonDimension);
      return childElementType != null && evaluatorFor(childElementType).fulfills(baseElementType);
    }
    if (m_childType.flavor() == DataTypeFlavor.Intersection) {
      return m_childrenSupplier.apply(m_childType).anyMatch(c -> evaluatorFor(c).fulfills(dataType));
    }
    if (m_requiresInstanceOfCheck && isInstanceOfCheckRequired(dataType)) {
      return ((IES6Class) m_childType).isInstanceOf((IES6Class) dataType);
    }
    return false;
  }
}
