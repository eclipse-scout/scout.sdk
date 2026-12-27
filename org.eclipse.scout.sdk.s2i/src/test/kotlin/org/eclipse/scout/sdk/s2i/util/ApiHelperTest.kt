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

import com.intellij.openapi.roots.ModuleRootModificationUtil
import org.eclipse.scout.sdk.s2i.AbstractTestCaseWithRunningClasspathModule

class ApiHelperTest : AbstractTestCaseWithRunningClasspathModule() {

    fun testModuleWithoutJavaSdk() {
        assertNotNull(ApiHelper.scoutApiFor(module))
        ModuleRootModificationUtil.setModuleSdk(module, null)
        assertNull(ApiHelper.scoutApiFor(module))

        myFixture.configureByText("Sample.java", "class Sample { <caret> }")
        myFixture.completeBasic()
        assertContainsElements(myFixture.lookupElementStrings!!, "private")
    }
}
