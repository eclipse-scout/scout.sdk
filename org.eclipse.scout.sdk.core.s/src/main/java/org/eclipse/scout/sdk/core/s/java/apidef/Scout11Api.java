/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.s.java.apidef;

import org.eclipse.scout.sdk.core.java.apidef.MaxApiLevel;

@MaxApiLevel(11)
@SuppressWarnings({"squid:S2176", "squid:S00118", "squid:S00100", "findbugs:NM_METHOD_NAMING_CONVENTION", "squid:S2166"}) // naming conventions
public interface Scout11Api extends IScoutApi, IScoutChartApi {

  @Override
  default String ecjVersion() {
    return "3.21.0";
  }

  IScoutChartApi.ChartUiTextContributor CHART_UI_TEXT_CONTRIBUTOR = new ChartUiTextContributor();

  @Override
  default IScoutChartApi.ChartUiTextContributor ChartUiTextContributor() {
    return CHART_UI_TEXT_CONTRIBUTOR;
  }

  class ChartUiTextContributor implements IScoutChartApi.ChartUiTextContributor {
    @Override
    public String fqn() {
      return "org.eclipse.scout.rt.chart.ui.html.ChartUiTextContributor";
    }
  }
}
