/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.s.testing;

import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;

import org.eclipse.scout.sdk.core.util.Ensure;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;
import org.junit.jupiter.params.provider.ArgumentsSource;
import org.junit.jupiter.params.support.ParameterDeclaration;
import org.junit.jupiter.params.support.ParameterDeclarations;

/**
 * <h3>{@link BooleanPermutationArgumentsProvider}</h3>
 * <p>
 * An {@link ArgumentsProvider} for parameterized tests whose leading parameters are of type {@code boolean}. Provides
 * all combinations of values for these parameters. Register it using the {@link ArgumentsSource} annotation.
 *
 * @since 7.1.0
 */
public class BooleanPermutationArgumentsProvider implements ArgumentsProvider {

  public static final int MAX_BITS = 20;

  protected static Object[] toBoolArray(int numBits, long mask) {
    return IntStream.range(0, numBits)
        .mapToObj(pos -> (mask & (1L << pos)) != 0)
        .toArray();
  }

  protected static Stream<Object[]> permutations(int numBits) {
    Ensure.isTrue(numBits > 0 && numBits <= MAX_BITS, "The number of boolean parameters must be between 1 and {} but was {}.", MAX_BITS, numBits);
    return LongStream.range(0, 1L << numBits)
        .mapToObj(cur -> toBoolArray(numBits, cur));
  }

  /**
   * @return The number of consecutive {@code boolean} parameters at the beginning of the given
   * {@link ParameterDeclarations}.
   */
  protected static int numLeadingBooleanParameters(ParameterDeclarations parameters) {
    var count = parameters.getAll().stream()
        .map(ParameterDeclaration::getParameterType)
        .takeWhile(type -> type == boolean.class || type == Boolean.class)
        .count();
    return Math.toIntExact(count);
  }

  @Override
  public Stream<? extends Arguments> provideArguments(ParameterDeclarations parameters, ExtensionContext context) {
    return permutations(numLeadingBooleanParameters(parameters)).map(Arguments::of);
  }
}
