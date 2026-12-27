/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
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
package org.eclipse.scout.sdk.s2i.nls.folding

import org.eclipse.scout.sdk.s2i.nls.AbstractTranslationFileTest

class NlsFoldingBuilderForJsTest : AbstractTranslationFileTest() {

    fun testNestedTexts() {
        createTranslations("key=text\nother=second\n")
        assertFolding("let a = this.session.text('key');", "this.session.text('key')" to "'text'")
        assertFolding("let a = '\${textKey:key}';", "'\${textKey:key}'" to "'text'")
        assertFolding("let a = `x \${this.session.text('key')} y`;", "this.session.text('key')" to "'text'")
        assertFolding("foo.create(session.text('key')).withBody(1);", "session.text('key')" to "'text'")
        assertFolding("foo.create(session.text('key')).withBody(session.text('other'));", "session.text('key')" to "'text'", "session.text('other')" to "'second'")
    }

    private fun assertFolding(code: String, vararg expected: Pair<String, String>) {
        val file = myFixture.configureByText("test.js", code)
        val folds = NlsFoldingBuilderForJs().buildFoldRegions(file, createManager()).map { it.range.substring(code) to it.placeholderText }
        assertEquals(expected.toList(), folds)
    }
}
