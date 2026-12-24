/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.typescript.generator.type;

import static org.eclipse.scout.sdk.core.util.Ensure.newFail;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.stream.Stream;

import org.eclipse.scout.sdk.core.generator.ISourceGenerator;
import org.eclipse.scout.sdk.core.typescript.TypeScriptTypes;
import org.eclipse.scout.sdk.core.typescript.builder.ITypeScriptSourceBuilder;
import org.eclipse.scout.sdk.core.typescript.generator.nodeelement.AbstractNodeElementGenerator;
import org.eclipse.scout.sdk.core.typescript.model.api.IDataType.DataTypeFlavor;
import org.eclipse.scout.sdk.core.util.Ensure;

/**
 * <h3>{@link CompositeTypeGenerator}</h3>
 *
 * @since 13.0
 */
public class CompositeTypeGenerator<TYPE extends ICompositeTypeGenerator<TYPE>> extends AbstractNodeElementGenerator<TYPE> implements ICompositeTypeGenerator<TYPE> {

  private DataTypeFlavor m_flavor = DataTypeFlavor.Single;
  private int m_arrayDimension = 1;
  private final Collection<ISourceGenerator<? super ITypeScriptSourceBuilder<?>>> m_types;

  protected CompositeTypeGenerator() {
    m_types = new LinkedHashSet<>();
  }

  /**
   * @return A new empty {@link ITypeGenerator}.
   */
  public static ICompositeTypeGenerator<?> create() {
    return new CompositeTypeGenerator<>();
  }

  @Override
  protected void build(ITypeScriptSourceBuilder<?> builder) {
    super.build(builder);

    var flavor = flavor().orElseThrow(() -> newFail("Composite must have a flavor."));
    var delimiter = switch (flavor) {
      case Union -> " | ";
      case Intersection -> " & ";
      default -> null;
    };
    var suffix = flavor == DataTypeFlavor.Array ? "[]".repeat(arrayDimension()) : null;
    var types = types()
        .map(t -> withParenthesesIfRequired(flavor, t))
        .map(t -> t.generalize(builder))
        .toList();
    Ensure.isFalse(types.isEmpty(), "Composite must have at least one type.");
    Ensure.isTrue(delimiter != null || types.size() == 1, "Composite with flavor '{}' must have exactly one type.", flavor);
    builder.append(types.stream(), null, delimiter, suffix);
  }

  private static ISourceGenerator<? super ITypeScriptSourceBuilder<?>> withParenthesesIfRequired(DataTypeFlavor flavor, ISourceGenerator<? super ITypeScriptSourceBuilder<?>> type) {
    var requiresParentheses = effectiveFlavor(type)
        .filter(f -> TypeScriptTypes.requiresParentheses(flavor, f))
        .isPresent();
    if (!requiresParentheses) {
      return type;
    }
    return b -> b.append('(').append(type.generalize(b)).append(')');
  }

  /**
   * @return The flavor of the source created by the given type. A union or intersection with one element only has the
   *         flavor of this element.
   */
  private static Optional<DataTypeFlavor> effectiveFlavor(ISourceGenerator<? super ITypeScriptSourceBuilder<?>> type) {
    if (!(type instanceof ICompositeTypeGenerator<?> composite)) {
      return Optional.empty();
    }
    var flavor = composite.flavor();
    if (flavor.filter(f -> f == DataTypeFlavor.Array).isPresent() || composite.types().count() != 1) {
      return flavor;
    }
    return composite.types().findFirst().flatMap(CompositeTypeGenerator::effectiveFlavor);
  }

  @Override
  public Optional<DataTypeFlavor> flavor() {
    return Optional.ofNullable(m_flavor);
  }

  @Override
  public TYPE withFlavor(DataTypeFlavor flavor) {
    m_flavor = flavor;
    return thisInstance();
  }

  @Override
  public int arrayDimension() {
    return m_arrayDimension;
  }

  @Override
  public TYPE withArrayDimension(int dimension) {
    m_arrayDimension = dimension;
    return thisInstance();
  }

  @Override
  public Stream<ISourceGenerator<? super ITypeScriptSourceBuilder<?>>> types() {
    return m_types.stream();
  }

  @Override
  public TYPE withType(ISourceGenerator<? super ITypeScriptSourceBuilder<?>> type) {
    m_types.add(Ensure.notNull(type));
    return thisInstance();
  }
}
