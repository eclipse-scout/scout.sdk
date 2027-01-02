/*
 * Copyright (c) 2010, 2027 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.template.js

class LayerJsModelCompletionContributorTest : AbstractJsModelCompletionContributorWithLayerTest() {

    override fun getDirectory(): String = LAYER_NAMESPACE

    override fun getDependencies(): List<Pair<String, String>> = listOf(SCOUT_NAMESPACE to SCOUT_MODULE_NAME)

    override fun getNameCompletionAdditionalWidgetInExistingArrayExpectedFileContents_StringFieldEx() =
        getNameCompletionAdditionalWidgetInExistingArrayExpectedFileContents(STRING_FIELD_EX_NAME, STRING_FIELD_EX_NAME, "../index")

    override fun getValueCompletionObjectTypeExpectedFileContents_StringFieldEx() =
        getValueCompletionObjectTypeExpectedFileContents(STRING_FIELD_EX_NAME, STRING_FIELD_EX_NAME, "../index")
}
