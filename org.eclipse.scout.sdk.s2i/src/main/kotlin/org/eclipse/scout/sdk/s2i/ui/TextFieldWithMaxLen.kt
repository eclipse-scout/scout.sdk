/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.ui

import com.intellij.ui.components.JBTextField
import javax.swing.text.AbstractDocument
import javax.swing.text.AttributeSet
import javax.swing.text.DocumentFilter

/**
 * A [JBTextField] that allows to specify a max length
 */
class TextFieldWithMaxLen(text: String = "", columns: Int = 0, maxLength: Int = UNLIMITED) : JBTextField(text, columns) {

    companion object {
        const val UNLIMITED = Int.MAX_VALUE
    }

    init {
        setMaxLength(maxLength)
        putClientProperty("html.disable", true)
    }

    fun setMaxLength(maxLength: Int) = withDocument {
        if (maxLength > 0) {
            it.documentFilter = MaxLengthDocumentFilter(maxLength)
        } else {
            it.documentFilter = null
        }
    }

    private fun withDocument(runnable: (AbstractDocument) -> Unit) {
        val myDocument = document
        if (myDocument is AbstractDocument) {
            return runnable(myDocument)
        }
    }

    class MaxLengthDocumentFilter(val maxLength: Int) : DocumentFilter() {
        override fun insertString(fb: FilterBypass, offset: Int, textToInsert: String?, attr: AttributeSet?) {
            replace(fb, offset, 0, textToInsert, attr)
        }

        override fun replace(fb: FilterBypass, offset: Int, lengthOfTextToDelete: Int, textToInsert: String?, attrs: AttributeSet?) {
            val text = textToInsert.orEmpty()
            val currentLength = fb.document.length
            val overLimit = currentLength - lengthOfTextToDelete + text.length - maxLength
            super.replace(fb, offset, lengthOfTextToDelete, text.dropLast(overLimit.coerceAtLeast(0)), attrs)
        }
    }
}