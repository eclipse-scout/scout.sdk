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

class NlsFoldingBuilderForJavaTest : AbstractTranslationFileTest() {

    fun testPlaceholders() {
        createTranslations("noArgs=text\nargs=x{0}y{1}z{10}\n")
        assertFolding("\"text\"", "TEXTS.get(\"noArgs\")")
        assertFolding("\"x{a}y{\"$1\"}z{10}\"", "TEXTS.get(\"args\", a, \"$1\")")
        assertFolding("\"x{null}y{a}z{10}\"", "TEXTS.get(\"args\", null, a)")
        assertFolding("\"x{a}y{1}z{10}\"", "TEXTS.get(java.util.Locale.GERMAN, \"args\", a)")
        assertFolding("\"x{a}y{1}z{10}\"", "TEXTS.getWithFallback(\"args\", \"fallback\", a)")
        assertFolding("\"x{a}y{1}z{10}\"", "TEXTS.getWithFallback(java.util.Locale.GERMAN, \"args\", \"fallback\", a)")
        assertFolding("\"x{0}y{1}z{10}\"", "TEXTS.get(\"args\", array)")
        val manyArguments = (0..10).joinToString { "\"v$it\"" }
        assertFolding("\"x{\"v0\"}y{\"v1\"}z{\"v10\"}\"", "TEXTS.get(\"args\", $manyArguments)")
    }

    fun testOtherParameters() {
        createTranslations("args=x{0}y{1}\n")
        myFixture.addClass(
            """
            package pck;
            import org.eclipse.scout.rt.platform.text.NlsKey;
            public class Texts {
              public static String withRevision(@NlsKey String key, long revision, String... arguments) { return null; }
              public static String withFallback(java.util.Locale locale, @NlsKey String key, String fallback, String... arguments) { return null; }
              public static String withIdentifier(String identifier, @NlsKey String key) { return null; }
            }
            """.trimIndent()
        )
        assertFolding("\"x{a}y{1}\"", "Texts.withRevision(\"args\", 5L, a)")
        assertFolding("\"x{a}y{1}\"", "Texts.withFallback(null, \"args\", \"fallback\", a)")
        assertFolding("\"x{0}y{1}\"", "Texts.withIdentifier(a, \"args\")")
    }

    fun testConstructor() {
        createTranslations("key=text\n")
        myFixture.addClass(
            """
            package pck;
            import org.eclipse.scout.rt.platform.text.NlsKey;
            public class TT {
              public TT(@NlsKey String key) { }
              public String get() { return null; }
              public static String of(TT text) { return null; }
            }
            """.trimIndent()
        )
        assertFolding("\"text\"", "TT.of(new TT(\"key\"))", "\"key\"")
        assertFolding("\"text\"", "new TT(\"key\").get()", "\"key\"")
        assertFolding("\"text\"", "TT.of(new TT(TEXTS.get(\"key\")))", "TEXTS.get(\"key\")")
    }

    private fun assertFolding(expected: String, call: String, foldedCode: String = call) {
        val type = myFixture.addClass("package pck; import org.eclipse.scout.rt.platform.text.TEXTS; class C${m_counter++} { String s(String a, String[] array) { return $call; } }")
        val manager = createManager()
        val file = type.containingFile
        val folds = NlsFoldingBuilderForJava().buildFoldRegions(file, manager).map { it.range.substring(file.text) to it.placeholderText }
        assertEquals(listOf(foldedCode to expected), folds.distinct())
    }

    private var m_counter = 0
}
