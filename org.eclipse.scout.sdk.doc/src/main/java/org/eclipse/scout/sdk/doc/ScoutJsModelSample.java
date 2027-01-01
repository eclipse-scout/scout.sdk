/*
 * Copyright (c) 2010, 2027 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * AI Disclosure: This file was partially AI-generated.
 * The AI-generated portions are made available under CC0-1.0
 * and not subject to the project's licence.
 *
 * SPDX-License-Identifier: EPL-2.0 and CC0-1.0
 */
package org.eclipse.scout.sdk.doc;

import java.nio.file.Path;
import java.util.List;

import org.eclipse.scout.sdk.core.s.model.js.ScoutJsModels;
import org.eclipse.scout.sdk.core.s.model.js.prop.IScoutJsPropertyValue;

public final class ScoutJsModelSample {

  private ScoutJsModelSample() {
  }

  public static List<String> possibleValuesOfLabelPosition(Path moduleDir, Object context) {
    // tag::scoutJsModelSample[]
    var model = ScoutJsModels.create(moduleDir, context).orElseThrow(); // <1>
    var stringField = model.findScoutObjects()
        .withObjectType("StringField") // <2>
        .withIncludeDependencies(true) // <3>
        .first().orElseThrow();
    var labelPosition = stringField.findProperties()
        .withSupers(true) // <4>
        .withName("labelPosition")
        .first().orElseThrow();
    return labelPosition.computePossibleValues(model) // <5>
        .map(IScoutJsPropertyValue::name)
        .toList();
    // end::scoutJsModelSample[]
  }
}
