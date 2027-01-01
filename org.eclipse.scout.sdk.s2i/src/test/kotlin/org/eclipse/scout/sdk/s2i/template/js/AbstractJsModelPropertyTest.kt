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

import com.intellij.psi.PsiFile
import com.intellij.testFramework.fixtures.JavaCodeInsightFixtureTestCase
import org.eclipse.scout.sdk.core.typescript.model.api.NodeModulesProvider

/**
 * Creates a project using a Scout core whose models allow custom properties.
 */
abstract class AbstractJsModelPropertyTest : JavaCodeInsightFixtureTestCase() {

    companion object {
        private const val CORE_DIR = "node_modules/@eclipse-scout/core"
        private const val CORE_CLASSES = "$CORE_DIR/src/classes.ts"
        private const val CORE_SOURCE = """
            export type ObjectType<TObject = object, TModel = ModelOf<TObject>> = string | (new(model?: TModel) => TObject);
            export type ModelOf<T> = T extends { model?: infer TModel } ? TModel : object;
            export type ObjectOrType<T> = T | ObjectType<T>;
            export type ObjectOrModel<T> = T | ModelOf<T>;
            export type ObjectOrChildModel<T> = T | (ModelOf<T> & { objectType: ObjectType<T> });
            export interface WidgetModel {
              id?: string;
              objectType?: ObjectType<Widget>;
              visible?: boolean;
              [property: string]: any;
            }
            export class Widget {
              declare model: WidgetModel;
            }
            export interface GridDataModel {
              weightX?: number;
            }
            export class GridData {
              declare model: GridDataModel;
              weightX: number;
            }
            export interface FormFieldModel extends WidgetModel {
              label?: string;
              gridDataHints?: ObjectOrModel<GridData>;
            }
            export class FormField extends Widget {
              declare model: FormFieldModel;
            }
            export interface StringFieldModel extends FormFieldModel {
              maxLength?: number;
              modelFunction?(): string;
            }
            export class StringField extends FormField {
              declare model: StringFieldModel;
              maxLength: number;
              static StaticProperty = {A: 'a'};
              widgetProperty: string;
              constructor() {
                super();
              }
              get widgetAccessor(): string {
                return '';
              }
              set widgetAccessor(value: string) {
              }
              widgetFunction() {
              }
            }
            export class PasswordField extends StringField {
            }
            export interface SmartFieldModel<TValue> extends FormFieldModel {
              lookupCall?: string;
              defaultValue?: TValue;
            }
            export class SmartField<TValue> extends FormField {
              declare model: SmartFieldModel<TValue>;
            }
            export interface GroupBoxModel extends FormFieldModel {
              fields?: ObjectOrChildModel<FormField>[];
            }
            export class GroupBox extends FormField {
              declare model: GroupBoxModel;
            }
            """
    }

    override fun setUp() {
        super.setUp()
        myFixture.addFileToProject("$CORE_DIR/package.json", """{"name": "@eclipse-scout/core", "version": "1.0.0", "main": "./src/index.ts"}""")
        myFixture.addFileToProject(CORE_CLASSES, CORE_SOURCE.trimIndent())
        myFixture.addFileToProject("$CORE_DIR/src/index.ts", indexSource("./classes", "scout"))
        myFixture.addFileToProject("tsconfig.json", """{"compilerOptions": {"target": "ES2022", "module": "ES2022", "moduleResolution": "bundler", "allowJs": true}, "include": ["./src/**/*"]}""")
        myFixture.addFileToProject("package.json", """{"name": "@eclipse-scout/project", "version": "1.0.0", "main": "./src/index.ts", "dependencies": {"@eclipse-scout/core": "1.0.0"}}""")
        myFixture.addFileToProject("src/index.ts", indexSource("./ProjectField", "project"))
        myFixture.addFileToProject(
            "src/ProjectField.ts", """
            import {StringField, StringFieldModel} from '@eclipse-scout/core';
            export interface ProjectFieldModel extends StringFieldModel {
              projectProperty?: string;
            }
            export class ProjectField extends StringField {
              declare model: ProjectFieldModel;
            }
            """.trimIndent()
        )
        myFixture.addFileToProject("src/JsField.js", "import {StringField} from '@eclipse-scout/core';\nexport class JsField extends StringField {\n  constructor() {\n    super();\n    this.jsProperty = null;\n  }\n}")
        NodeModulesProvider.clearNodeModules(project) // the modules might have been loaded before all files existed
    }

    private fun indexSource(exportedFile: String, namespace: String) =
        "import * as self from './index';\nexport * from '$exportedFile';\nObjectFactory.get().registerNamespace('$namespace', self);\n"

    protected fun addModel(properties: String): PsiFile = myFixture.addFileToProject(
        "src/SomeModel.ts", "import {GroupBox, GroupBoxModel, PasswordField, SmartField, StringField} from '@eclipse-scout/core';\nexport default (): GroupBoxModel => ({objectType: GroupBox, $properties});"
    )
}
