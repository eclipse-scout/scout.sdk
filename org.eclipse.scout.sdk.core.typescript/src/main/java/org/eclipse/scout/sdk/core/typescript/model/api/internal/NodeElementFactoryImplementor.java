/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.typescript.model.api.internal;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

import org.eclipse.scout.sdk.core.typescript.model.api.IConstantValue;
import org.eclipse.scout.sdk.core.typescript.model.api.IDataType;
import org.eclipse.scout.sdk.core.typescript.model.api.IES6Class;
import org.eclipse.scout.sdk.core.typescript.model.api.IField;
import org.eclipse.scout.sdk.core.typescript.model.api.INodeElementFactory;
import org.eclipse.scout.sdk.core.typescript.model.api.IObjectLiteral;
import org.eclipse.scout.sdk.core.typescript.model.spi.DataTypeSpi;
import org.eclipse.scout.sdk.core.typescript.model.spi.NodeElementFactorySpi;
import org.eclipse.scout.sdk.core.util.Ensure;

public class NodeElementFactoryImplementor implements INodeElementFactory {

  private final NodeElementFactorySpi m_spi;

  public NodeElementFactoryImplementor(NodeElementFactorySpi spi) {
    m_spi = Ensure.notNull(spi);
  }

  @Override
  public IField createSyntheticField(String name, IDataType dataType, IES6Class declaringClass) {
    return m_spi.createSyntheticField(name, dataType.spi(), declaringClass.spi()).api();
  }

  @Override
  public IDataType createObjectLiteralDataType(String name, IObjectLiteral objectLiteral) {
    return m_spi.createObjectLiteralDataType(name, objectLiteral.spi()).api();
  }

  @Override
  public IDataType createArrayDataType(IDataType componentDataType, int arrayDimension) {
    var componentSpi = Optional.ofNullable(componentDataType).map(IDataType::spi).orElse(null);
    return Optional.ofNullable(m_spi.createArrayDataType(componentSpi, arrayDimension))
        .map(DataTypeSpi::api)
        .orElse(null);
  }

  @Override
  public IDataType createUnionDataType(Collection<IDataType> componentDataTypes) {
    return createCompositeDataType(componentDataTypes, m_spi::createUnionDataType);
  }

  @Override
  public IDataType createIntersectionDataType(Collection<IDataType> componentDataTypes) {
    return createCompositeDataType(componentDataTypes, m_spi::createIntersectionDataType);
  }

  private static IDataType createCompositeDataType(Collection<IDataType> componentDataTypes, Function<Collection<DataTypeSpi>, DataTypeSpi> factory) {
    return Optional.ofNullable(componentDataTypes)
        .map(types -> types.stream()
            .filter(Objects::nonNull)
            .map(IDataType::spi)
            .toList())
        .map(factory)
        .map(DataTypeSpi::api)
        .orElse(null);
  }

  @Override
  public IDataType createConstantValueDataType(IConstantValue constantValue) {
    return Optional.ofNullable(m_spi.createConstantValueDataType(constantValue))
        .map(DataTypeSpi::api)
        .orElse(null);
  }

  @Override
  public IES6Class createClassWithTypeArguments(IES6Class clazz, List<IDataType> arguments) {
    var args = arguments.stream()
        .filter(Objects::nonNull)
        .map(IDataType::spi)
        .toList();
    return m_spi.createClassWithTypeArgumentsDataType(clazz.spi(), args).api();
  }
}
