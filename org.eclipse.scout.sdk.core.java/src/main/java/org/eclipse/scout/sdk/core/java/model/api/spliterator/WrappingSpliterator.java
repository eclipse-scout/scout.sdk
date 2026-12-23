/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.java.model.api.spliterator;

import java.util.List;
import java.util.RandomAccess;
import java.util.Spliterator;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import org.eclipse.scout.sdk.core.java.model.api.IJavaElement;
import org.eclipse.scout.sdk.core.java.model.spi.JavaElementSpi;
import org.eclipse.scout.sdk.core.util.Ensure;
import org.eclipse.scout.sdk.core.util.SuperHierarchySpliterator;

public class WrappingSpliterator<T extends IJavaElement> implements Spliterator<T> {

  private final List<? extends JavaElementSpi> m_spiList;
  private final int m_end; // exclusive
  private int m_pos;

  public WrappingSpliterator(List<? extends JavaElementSpi> spiList) {
    this(spiList, 0, spiList.size());
  }

  public WrappingSpliterator(List<? extends JavaElementSpi> spiList, int offset, int end) {
    Ensure.instanceOf(spiList, RandomAccess.class);
    m_spiList = spiList;
    m_pos = offset;
    m_end = end;
  }

  public static <X extends IJavaElement> Stream<X> stream(List<? extends JavaElementSpi> spiList) {
    return StreamSupport.stream(new WrappingSpliterator<>(spiList), false);
  }

  @Override
  public boolean tryAdvance(Consumer<? super T> action) {
    if (m_pos >= m_end) {
      return false;
    }
    action.accept(currentElement());
    moveToNext();
    return true;
  }

  protected T currentElement() {
    return element(m_pos);
  }

  @SuppressWarnings("unchecked")
  protected T element(int index) {
    return (T) m_spiList.get(index).wrap();
  }

  protected void moveToNext() {
    m_pos++;
  }

  @Override
  public long getExactSizeIfKnown() {
    return estimateSize();
  }

  @Override
  public void forEachRemaining(Consumer<? super T> action) {
    while (m_pos < m_end) {
      action.accept(currentElement());
      moveToNext();
    }
  }

  @Override
  public Spliterator<T> trySplit() {
    var split = (m_end - m_pos) / 2;
    if (split < 1) {
      return null;
    }
    var prefixEnd = m_pos + split;
    Spliterator<T> prefix = new WrappingSpliterator<>(m_spiList, m_pos, prefixEnd);
    m_pos = prefixEnd;
    return prefix;
  }

  @Override
  public long estimateSize() {
    return m_end - m_pos;
  }

  @Override
  public int characteristics() {
    //noinspection MagicConstant
    return SuperHierarchySpliterator.DEFAULT_CHARACTERISTICS | SIZED | SUBSIZED;
  }
}
