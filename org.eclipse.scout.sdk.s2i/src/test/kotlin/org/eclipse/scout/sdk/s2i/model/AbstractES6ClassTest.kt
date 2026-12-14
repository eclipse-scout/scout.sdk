/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.s2i.model

import org.eclipse.scout.sdk.core.typescript.TypeScriptTypes
import org.eclipse.scout.sdk.core.typescript.model.api.IDataType
import org.eclipse.scout.sdk.core.typescript.model.api.IDataType.DataTypeFlavor
import org.eclipse.scout.sdk.core.typescript.model.api.IES6Class
import org.eclipse.scout.sdk.core.typescript.model.api.Modifier

abstract class AbstractES6ClassTest(val es6ClassName: String, fixturePath: String = "typescript/moduleWithExternalImports") : AbstractModelTest(fixturePath) {

    fun testES6Class() {
        val es6Class = myIdeaNodeModule.export(es6ClassName).orElseThrow() as IES6Class
        assertES6Class(es6Class)
    }

    protected fun assertES6Class(es6Class: IES6Class) {
        val expectedFieldCount: Long = if (isAssignmentPossible()) {
            if (isGenericsPossible()) 36 else 30
        } else {
            if (isGenericsPossible()) 19 else 16
        }
        assertEquals(expectedFieldCount, es6Class.fields().withoutModifier(Modifier.STATIC).stream().count())

        assertFieldDefAndInfer(myString(), es6Class)
        assertFieldDefAndInfer(myNumber(), es6Class)
        assertFieldDefAndInfer(myBoolean(), es6Class)
        assertFieldDefAndInfer(myUndefined(), es6Class)
        assertFieldDefAndInfer(myNull(), es6Class)
        assertFieldDefAndInfer(myObject(), es6Class)
        assertFieldDefAndInfer(myAny(), es6Class)
        assertFieldDefAndInfer(myRef(), es6Class)
        if (isGenericsPossible()) {
            assertFieldDefAndInfer(myRefGenericsNumber(), es6Class)
            assertFieldDefAndInfer(myRefGenericsBoolean(), es6Class)
            assertFieldDefAndInfer(myRefGenericsString(), es6Class)
        }
        assertFieldDefAndInfer(myStringArray(), es6Class)
        assertFieldDefAndInfer(myNumberArray(), es6Class)
        assertFieldDef(myStringNumberUnion(), es6Class)
        assertFieldDefAndInfer(myStringNumberUnionArray(), es6Class)
        assertFieldDef(myStringArrayNumberUnion(), es6Class)
        assertFieldDef(myAbBcIntersection(), es6Class)
        assertFieldDef(myAbBcIntersectionArray(), es6Class)
        assertFieldDef(myAbBcArrayIntersection(), es6Class)

        if (!isAssignmentPossible()) return

        assertFieldInfer(myArray(), es6Class)
        assertFieldInfer(myStaticStringRef(), es6Class)
        assertFieldInfer(myEnumRef(), es6Class)

        assertEquals(3, es6Class.fields().withModifier(Modifier.STATIC).stream().count())

        assertFieldDefAndInfer(myStaticString(), es6Class)
        assertFieldInfer(myEnum(), es6Class)
    }

    protected fun assertFieldDefAndInfer(expectedField: ExpectedField, es6Class: IES6Class) {
        assertFieldDef(expectedField, es6Class)
        if (isAssignmentPossible()) {
            assertFieldInfer(expectedField, es6Class)
        }
    }

    protected fun assertFieldDef(expectedField: ExpectedField, es6Class: IES6Class) = assertField(expectedField, false, es6Class)

    protected fun assertFieldInfer(expectedField: ExpectedField, es6Class: IES6Class) = assertField(expectedField, true, es6Class)

    protected fun assertField(expectedField: ExpectedField, infer: Boolean, es6Class: IES6Class) {
        val field = es6Class.field(expectedField.name(infer)).orElseThrow()
        assertEquals(expectedField.optional(), field.isOptional)
        if (!infer || isInferPossible(expectedField)) {
            assertDataType(expectedField.dataType, field.dataType().orElseThrow())
        }
    }

    protected fun assertDataType(expectedDataType: ExpectedDataType, dataType: IDataType) {
        expectedDataType.name?.let {
            assertEquals(it, dataType.name())
        }
        assertEquals(TypeScriptTypes.isPrimitive(expectedDataType.name), dataType.isPrimitive)
        assertEquals(expectedDataType.flavor, dataType.flavor())
        assertDataTypesMatch(expectedDataType.componentDataTypes, dataType.childTypes().toList())
        assertEquals(expectedDataType.arrayDimension, dataType.arrayDimension())
        if (expectedDataType.isES6Class) {
            assertTrue(dataType is IES6Class)
        }
        assertDataTypesMatch(expectedDataType.typeArguments, dataType.typeArguments().toList())
    }

    /**
     * Asserts that each of the [actual] data types matches exactly one of the [expected] data types and vice versa.
     */
    private fun assertDataTypesMatch(expected: Set<ExpectedDataType>, actual: List<IDataType>) {
        val remaining = expected.toMutableList()
        actual.forEach { dataType ->
            val match = remaining.firstOrNull { matches(it, dataType) }
            assertNotNull("Unexpected data type '${dataType.name()}'.", match)
            remaining.remove(match)
        }
        assertTrue("Missing data types: ${remaining.map { it.name }}.", remaining.isEmpty())
    }

    private fun matches(expectedDataType: ExpectedDataType, dataType: IDataType) = try {
        assertDataType(expectedDataType, dataType)
        true
    } catch (_: AssertionError) {
        false
    }

    protected open fun isAssignmentPossible() = true

    protected open fun isOptionalPossible() = true

    protected open fun isGenericsPossible() = true

    protected open fun isInferPossible(field: ExpectedField) =
        when (field.dataType.flavor) {
            DataTypeFlavor.Single -> when (field.dataType.name) {
                TypeScriptTypes._string,
                TypeScriptTypes._number,
                TypeScriptTypes._boolean,
                "WildcardClass" -> true

                else -> false
            }

            DataTypeFlavor.Array,
            DataTypeFlavor.Union,
            DataTypeFlavor.Intersection -> true
        }

    protected open fun myString() = ExpectedField(
        "myString",
        ExpectedDataType(TypeScriptTypes._string),
        optional = true
    )

    protected open fun myNumber() = ExpectedField(
        "myNumber",
        ExpectedDataType(TypeScriptTypes._number)
    )

    protected open fun myBoolean() = ExpectedField(
        "myBoolean",
        ExpectedDataType(TypeScriptTypes._boolean)
    )

    protected open fun myUndefined() = ExpectedField(
        "myUndefined",
        ExpectedDataType(TypeScriptTypes._undefined)
    )

    protected open fun myNull() = ExpectedField(
        "myNull",
        ExpectedDataType(TypeScriptTypes._null)
    )

    protected open fun myObject() = ExpectedField(
        "myObject",
        ExpectedDataType(TypeScriptTypes._object)
    )

    protected open fun myAny() = ExpectedField(
        "myAny",
        ExpectedDataType(TypeScriptTypes._any),
        optional = true
    )

    protected open fun myRef() = ExpectedField(
        "myRef",
        ExpectedDataType(
            "WildcardClass",
            isES6Class = true
        )
    )

    protected open fun myRefGenericsNumber() = ExpectedField(
        "myRefGenericsNumber",
        ExpectedDataType(
            "Generics",
            isES6Class = true,
            typeArguments = setOf(
                ExpectedDataType(TypeScriptTypes._number)
            )
        )
    )

    protected open fun myRefGenericsBoolean() = ExpectedField(
        "myRefGenericsBoolean",
        ExpectedDataType(
            "Generics",
            isES6Class = true,
            typeArguments = setOf(
                ExpectedDataType(TypeScriptTypes._boolean)
            )
        )
    )

    protected open fun myRefGenericsString() = ExpectedField(
        "myRefGenericsString",
        ExpectedDataType(
            "Generics",
            isES6Class = true
        )
    )

    protected open fun myStaticString() = ExpectedField(
        "myStaticString",
        ExpectedDataType(TypeScriptTypes._string)
    )

    protected open fun myEnum() = ExpectedField(
        "myEnum",
        ExpectedDataType(TypeScriptTypes._object)
    )

    protected open fun myStaticStringRef() = ExpectedField(
        "myStaticStringRef",
        ExpectedDataType(TypeScriptTypes._string)
    )

    protected open fun myEnumRef() = ExpectedField(
        "myEnumRef",
        ExpectedDataType("myEnum")
    )

    protected open fun myStringArray() = ExpectedField(
        "myStringArray",
        ExpectedDataType(
            null,
            flavor = DataTypeFlavor.Array,
            componentDataTypes = setOf(
                ExpectedDataType(TypeScriptTypes._string)
            ),
            arrayDimension = 2
        ),
        optional = true
    )

    protected open fun myNumberArray() = ExpectedField(
        "myNumberArray",
        ExpectedDataType(
            null,
            flavor = DataTypeFlavor.Array,
            componentDataTypes = setOf(
                ExpectedDataType(TypeScriptTypes._number)
            ),
            arrayDimension = 1
        )
    )

    protected open fun myArray() = ExpectedField(
        "myArray",
        ExpectedDataType(
            null,
            flavor = DataTypeFlavor.Array,
            componentDataTypes = emptySet(),
            arrayDimension = 1
        )
    )

    protected open fun myStringNumberUnion() = ExpectedField(
        "myStringNumberUnion",
        ExpectedDataType(
            null,
            flavor = DataTypeFlavor.Union,
            componentDataTypes = setOf(
                ExpectedDataType(TypeScriptTypes._string),
                ExpectedDataType(TypeScriptTypes._number)
            )
        )
    )

    protected open fun myStringNumberUnionArray() = ExpectedField(
        "myStringNumberUnionArray",
        ExpectedDataType(
            null,
            flavor = DataTypeFlavor.Array,
            componentDataTypes = setOf(
                ExpectedDataType(
                    null,
                    flavor = DataTypeFlavor.Union,
                    componentDataTypes = setOf(
                        ExpectedDataType(TypeScriptTypes._string),
                        ExpectedDataType(TypeScriptTypes._number)
                    )
                )
            ),
            arrayDimension = 1
        )
    )

    protected open fun myStringArrayNumberUnion() = ExpectedField(
        "myStringArrayNumberUnion",
        ExpectedDataType(
            null,
            flavor = DataTypeFlavor.Union,
            componentDataTypes = setOf(
                ExpectedDataType(
                    null,
                    flavor = DataTypeFlavor.Array,
                    componentDataTypes = setOf(
                        ExpectedDataType(TypeScriptTypes._string)
                    ),
                    arrayDimension = 1
                ),
                ExpectedDataType(TypeScriptTypes._number)
            )
        )
    )

    protected open fun myAbBcIntersection() = ExpectedField(
        "myAbBcIntersection",
        ExpectedDataType(
            null,
            flavor = DataTypeFlavor.Intersection,
            componentDataTypes = setOf(
                ExpectedDataType("AB"),
                ExpectedDataType("BC")
            )
        )
    )

    protected open fun myAbBcIntersectionArray() = ExpectedField(
        "myAbBcIntersectionArray",
        ExpectedDataType(
            null,
            flavor = DataTypeFlavor.Array,
            componentDataTypes = setOf(
                ExpectedDataType(
                    null,
                    flavor = DataTypeFlavor.Intersection,
                    componentDataTypes = setOf(
                        ExpectedDataType("AB"),
                        ExpectedDataType("BC")
                    ),
                ),
            ),
            arrayDimension = 1
        )
    )

    protected open fun myAbBcArrayIntersection() = ExpectedField(
        "myAbBcArrayIntersection",
        ExpectedDataType(
            null,
            flavor = DataTypeFlavor.Intersection,
            componentDataTypes = setOf(
                ExpectedDataType("AB"),
                ExpectedDataType(
                    null,
                    flavor = DataTypeFlavor.Array,
                    componentDataTypes = setOf(
                        ExpectedDataType("BC")
                    ),
                    arrayDimension = 1
                )
            )
        )
    )

    protected inner class ExpectedField(
        val name: String,
        val dataType: ExpectedDataType,
        val optional: Boolean = false
    ) {
        fun name(infer: Boolean) = name + if (infer) "Infer" else "Def"

        fun optional() = optional && isOptionalPossible()
    }

    protected inner class ExpectedDataType(
        val name: String?,
        val isES6Class: Boolean = false,
        val typeArguments: Set<ExpectedDataType> = emptySet(),
        val flavor: DataTypeFlavor = DataTypeFlavor.Single,
        val componentDataTypes: Set<ExpectedDataType> = emptySet(),
        val arrayDimension: Int = 0
    )
}