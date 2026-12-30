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
package org.eclipse.scout.sdk.s2i.util

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import org.eclipse.scout.sdk.core.testing.CoreTestingUtils.normalizeWhitespace

class ES6ImportUtilsTest : BasePlatformTestCase() {

    fun testKeepsPathOfExistingImport() {
        assertImport("import {A, B} from './index';", "import {A} from './index';", "B", "./index")
        assertImport("import {A, B} from './index.js';", "import {A} from './index.js';", "B", "./index")
        assertImport("import {A, B} from '../index';", "import {A} from '../index';", "B", "../index")
    }

    fun testExistingNamespaceImport() = assertImport(
        "import * as scout from '@eclipse-scout/core'; import {B} from '@eclipse-scout/core';",
        "import * as scout from '@eclipse-scout/core';", "B", "@eclipse-scout/core"
    )

    fun testExistingTypeImport() = assertImport(
        "import type {A} from '@eclipse-scout/core'; import {B} from '@eclipse-scout/core';",
        "import type {A} from '@eclipse-scout/core';", "B", "@eclipse-scout/core"
    )

    fun testExistingDefaultImport() {
        assertImport("import A, {B} from './A';", "import A from './A';", "B", "./A")
        assertImport("import A from './A'; import B from './A';", "import A from './A';", "B", "./A", true)
        assertImport("import B, {A} from './A';", "import {A} from './A';", "B", "./A", true)
    }

    fun testAlreadyImported() = assertImport("import {A} from './index';", "import {A} from './index';", "A", "./index")

    fun testDifferentNotationOfSamePath() {
        assertImport("import {A, B} from './x/../a.js';", "import {A} from './x/../a.js';", "B", "./a")
        assertImport("import {A, B} from '../a';", "import {A} from '../a';", "B", "./../a")
        assertImport("import {A, B} from 'node:path';", "import {A} from 'node:path';", "B", "node:path")
        assertImport("import {A} from '../a'; import {B} from './a';", "import {A} from '../a';", "B", "./a")
    }

    fun testExistingImportWithOtherLocalName() {
        assertImport("import {A as B, B} from './index';", "import {A as B} from './index';", "B", "./index")
        assertImport("import {A, A as B} from './index';", "import {A} from './index';", "A", "./index", alias = "B")
        assertImport("import {A as B} from './index';", "import {A as B} from './index';", "A", "./index", alias = "B")
        assertImport("import {A as B} from './other'; import {A} from './index';", "import {A as B} from './other';", "A", "./index")
    }

    fun testSameNameInOtherModule() {
        val a = myFixture.addFileToProject("a.ts", "export class A {}").virtualFile
        val b = myFixture.addFileToProject("b.ts", "export class A {}").virtualFile
        myFixture.addFileToProject("main.ts", "export * from './a';")
        assertImport("import {A} from './main';", "import {A} from './main';", "A", "./a", importedFile = a) // same class
        assertImport("import {A} from './main'; import {A} from './b';", "import {A} from './main';", "A", "./b", importedFile = b)
        assertImport("import {A} from './main';", "import {A} from './main';", "A", "./b") // declaration not known
    }

    fun testRemoveUnusedImports() {
        assertUnusedRemoved("import {A} from './index'; let a: A;", "import {A, B} from './index';\nlet a: A;")
        assertUnusedRemoved("import A from './index'; let a: A;", "import A, {B} from './index';\nlet a: A;")
        assertUnusedRemoved("import {B} from './index'; let b: B;", "import A, {B} from './index';\nlet b: B;")
        assertUnusedRemoved("import type {B as C} from './index'; let c: C;", "import type {A, B as C} from './index';\nlet c: C;")
        assertUnusedRemoved("let c: C;", "import {A} from './a';\nimport * as b from './b';\nlet c: C;")
        assertUnusedRemoved("import './a'; let c: C;", "import './a';\nlet c: C;")
        assertUnusedRemoved("import {A} from './a'; /** @type {A} */ let c;", "import {A} from './a';\n/** @type {A} */\nlet c;") // used in a comment
    }

    private fun assertUnusedRemoved(expected: String, source: String) {
        val file = myFixture.configureByText("test.ts", "$source\n")
        WriteCommandAction.runWriteCommandAction(project) { ES6ImportUtils.removeUnusedImports(file) }
        assertEquals(expected, normalizeWhitespace(file.text))
    }

    private fun assertImport(
        expected: String, existing: String, importName: String, importFrom: String, isDefaultImport: Boolean = false, alias: String? = null, importedFile: VirtualFile? = null
    ) {
        val file = myFixture.configureByText("test.ts", "$existing\n")
        WriteCommandAction.runWriteCommandAction(project) {
            ES6ImportUtils.createOrUpdateImport(importName, alias, isDefaultImport, importFrom, file, importedFile)
        }
        assertEquals(expected, normalizeWhitespace(file.text))
    }
}
