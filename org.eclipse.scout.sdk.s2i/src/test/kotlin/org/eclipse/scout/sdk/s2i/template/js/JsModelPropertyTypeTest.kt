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
package org.eclipse.scout.sdk.s2i.template.js

import org.eclipse.scout.sdk.core.s.model.js.prop.ScoutJsProperty
import org.eclipse.scout.sdk.core.s.model.js.prop.ScoutJsPropertySubType
import org.eclipse.scout.sdk.s2i.model.js.JsModelManager

class JsModelPropertyTypeTest : AbstractJsModelPropertyTest() {

    override fun setUp() {
        super.setUp()
        myFixture.addFileToProject(
            "src/Node.ts", """
            import {FormField, GridData, ObjectOrChildModel, ObjectOrModel, ObjectOrType, Widget} from '@eclipse-scout/core';
            export interface NodeModel<TBody extends FormField = FormField, TValue = string, TRecursive extends ObjectOrModel<TRecursive> = any> {
              active?: boolean | Record<string, boolean>;
              mode?: boolean | 'auto' | 'manual';
              state?: boolean | NodeState;
              fixed?: true | 'auto';
              callback?: boolean | NodeCallback;
              info?: boolean | ObjectOrChildModel<FormField>;
              checks?: boolean[];
              text?: string;
              tooltip?: string;
              field?: ObjectOrType<FormField>;
              gridData?: ObjectOrType<GridData>;
              body?: ObjectOrChildModel<TBody>;
              bodies?: TBody[];
              value?: TValue;
              recursive?: TRecursive;
              children?: ObjectOrModel<Node>[];
            }
            export type NodeState = 'open' | 'closed';
            export type NodeCallback = (node: Node) => boolean;
            export class Node {
              declare model: NodeModel;
              protected _init(model: any) {
                this._resolveTextKeys(['text']);
              }
            }
            export interface SpecialNodeModel extends NodeModel {
              children?: ObjectOrModel<SpecialNode>[];
            }
            export class SpecialNode extends Node {
              declare model: SpecialNodeModel;
            }
            export class VerySpecialNode extends SpecialNode {
            }
            """.trimIndent()
        )
    }

    fun testUnionWithBoolean() {
        assertTrue(property("active").type().isBoolean)
        assertEquals(listOf("true", "false"), values("active"))
        assertFalse(property("checks").type().isBoolean)
        assertFalse(property("text").type().isBoolean)
    }

    fun testUnionWithBooleanAndOtherValues() {
        assertEquals(listOf("true", "false", "auto", "manual"), values("mode"))
        assertEquals(listOf("true", "false", "open", "closed"), values("state"))
        assertEquals(listOf("true", "auto"), values("fixed"))
        assertEquals(listOf("true", "false"), values("callback"))
        assertSameElements(values("info"), FIELD_NAMES + "true" + "false")
    }

    fun testTextKeys() {
        assertEquals(ScoutJsPropertySubType.TEXT_KEY, property("text").type().subType())
        assertEquals(ScoutJsPropertySubType.NOTHING, property("tooltip").type().subType())
    }

    fun testObjectOrType() {
        assertSameElements(values("field"), FIELD_NAMES)
        assertFalse(property("field").type().isChildModelSupported)
        assertFalse(property("gridData").type().isChildModelSupported)
    }

    fun testTypeParameterWithConstraint() {
        assertSameElements(values("body"), FIELD_NAMES)
        assertTrue(property("body").type().isChildModelSupported)
        assertSameElements(values("bodies"), FIELD_NAMES)
        assertTrue(property("bodies").type().isArray)
    }

    fun testTypeParameterWithoutUsableConstraint() {
        assertEmpty(values("value"))
        assertEmpty(values("recursive"))
    }

    fun testClosestSuperClassWins() {
        assertEquals("Node", property("children").scoutJsObject().name())
        assertEquals("SpecialNode", property("children", "SpecialNode").scoutJsObject().name())
        assertEquals("SpecialNode", property("children", "VerySpecialNode").scoutJsObject().name())
        assertEquals("Node", property("text", "VerySpecialNode").scoutJsObject().name())
    }

    private fun values(name: String): List<String> = property(name).computePossibleValues(scoutJsModel()).map { it.name() }.toList()

    private fun property(name: String, objectName: String = "Node"): ScoutJsProperty =
        scoutJsModel().findScoutObjects().withName(objectName).first().orElseThrow().findProperties().withSupers(true).withName(name).first().orElseThrow()

    private fun scoutJsModel() = JsModelManager.getOrCreateScoutJsModel(myFixture.module)!!

    private companion object {
        val FIELD_NAMES = listOf("FormField", "StringField", "PasswordField", "SmartField", "GroupBox", "project.ProjectField", "project.JsField")
    }
}
