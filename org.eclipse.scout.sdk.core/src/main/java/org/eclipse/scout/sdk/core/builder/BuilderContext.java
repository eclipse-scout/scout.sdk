/*
 * Copyright (c) 2010, 2023 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.builder;

import java.util.Objects;

import org.eclipse.scout.sdk.core.util.PropertySupport;
import org.eclipse.scout.sdk.core.util.Strings;

/**
 * <h3>{@link BuilderContext}</h3>
 *
 * @since 6.1.0
 */
public class BuilderContext implements IBuilderContext {

  private final String m_nl;
  private final PropertySupport m_properties;

  public BuilderContext() {
    this(null);
  }

  public BuilderContext(String nl) {
    this(nl, null);
  }

  public BuilderContext(String nl, PropertySupport properties) {
    //noinspection HardcodedLineSeparator
    m_nl = Strings.notEmpty(nl).orElse("\n"); // do not use System.lineSeparator() here so that the created source is not platform dependent.
    m_properties = Objects.requireNonNullElseGet(properties, PropertySupport::new);
  }

  @Override
  public String lineDelimiter() {
    return m_nl;
  }

  @Override
  public PropertySupport properties() {
    return m_properties;
  }

  @Override
  public int hashCode() {
    var prime = 31;
    var h = prime + m_nl.hashCode();
    return prime * h + m_properties.hashCode();
  }

  @Override
  public boolean equals(Object obj) {
    if (this == obj) {
      return true;
    }
    if (obj == null || getClass() != obj.getClass()) {
      return false;
    }
    var other = (BuilderContext) obj;
    return Objects.equals(m_nl, other.m_nl)
        && Objects.equals(m_properties, other.m_properties);
  }
}
