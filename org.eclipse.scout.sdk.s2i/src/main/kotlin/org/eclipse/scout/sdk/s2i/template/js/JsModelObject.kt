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

import com.intellij.lang.javascript.DialectDetector
import com.intellij.lang.javascript.psi.JSElement
import com.intellij.lang.javascript.psi.JSExpression
import com.intellij.lang.javascript.psi.JSFunction
import com.intellij.lang.javascript.psi.JSLiteralExpression
import com.intellij.lang.javascript.psi.JSObjectLiteralExpression
import com.intellij.lang.javascript.psi.JSReferenceExpression
import com.intellij.lang.javascript.psi.JSThisExpression
import com.intellij.lang.javascript.psi.TypeScriptExpressionWithTypeArguments
import com.intellij.lang.javascript.psi.ecma6.TypeScriptInterface
import com.intellij.lang.javascript.psi.ecma6.TypeScriptSingleType
import com.intellij.lang.javascript.psi.ecma6.TypeScriptTypeAlias
import com.intellij.lang.javascript.psi.ecmal4.JSAttributeList
import com.intellij.lang.javascript.psi.ecmal4.JSAttributeListOwner
import com.intellij.lang.javascript.psi.ecmal4.JSClass
import com.intellij.psi.util.PsiTreeUtil
import org.eclipse.scout.sdk.core.s.model.js.ScoutJsCoreConstants
import org.eclipse.scout.sdk.core.s.model.js.objects.IScoutJsObject
import org.eclipse.scout.sdk.s2i.containingModule
import org.eclipse.scout.sdk.s2i.model.js.JsModelManager
import org.eclipse.scout.sdk.s2i.model.typescript.IdeaJavaScriptClass
import org.eclipse.scout.sdk.s2i.model.typescript.util.FieldSpiUtils

/**
 * The TypeScript class referenced by an objectType and its model declaration.
 *
 * @property widget The class referenced by the objectType, e.g. Table
 * @property model The data type of the 'model' field of the [widget], e.g. TableModel
 */
internal class JsModelObject private constructor(val widget: JSClass, val model: JSClass) {

    /**
     * @return The declaration of the property in the [model]. If there is none, the one in the [widget] is returned.
     */
    fun findProperty(name: String): JSElement? = findMember(model, name) ?: findWidgetProperty(name)

    fun findWidgetProperty(name: String): JSElement? = findMember(widget, name)

    /**
     * @return `false` if a super type of the [widget] or [model] is unknown (e.g. because of a missing dependency). Then [findProperty] might not find all properties.
     */
    fun isComplete() = (withSupers(widget) + withSupers(model)).all { clazz ->
        val superTypes = listOfNotNull(clazz.extendsList, clazz.implementsList).flatMap { it.expressions.asList() }
        superTypes.all { superType -> resolveClass(superType).let { it != null && it !is TypeScriptTypeAlias } }
    }

    companion object {

        /**
         * @return The object described by the literal or `null` if it has no objectType, or if the class is unknown, a JavaScript class or has no simple model type.
         */
        fun of(literal: JSObjectLiteralExpression): JsModelObject? {
            val objectType = literal.findProperty(ScoutJsCoreConstants.PROPERTY_NAME_OBJECT_TYPE)?.value ?: return null
            val widget = resolveClass(objectType)?.takeIf { DialectDetector.isTypeScript(it) } ?: return null
            val modelType = withSupers(widget).firstNotNullOfOrNull { it.findFieldByName(ScoutJsCoreConstants.PROPERTY_NAME_MODEL)?.typeElement } as? TypeScriptSingleType
            val model = PsiTreeUtil.findChildOfType(modelType, JSReferenceExpression::class.java)?.resolve() as? TypeScriptInterface ?: return null
            return JsModelObject(widget, model)
        }

        private fun resolveClass(reference: JSExpression): JSClass? = when (reference) {
            is JSReferenceExpression -> reference.resolve() as? JSClass
            is TypeScriptExpressionWithTypeArguments -> reference.expression?.let { resolveClass(it) } // e.g. SmartField<string>
            is JSLiteralExpression -> reference.takeIf { it.isStringLiteral }?.stringValue?.let { findClassByName(it, reference) }
            else -> null
        }

        /**
         * @param objectType The name of the class including its namespace, e.g. 'StringField' or 'project.MyField'.
         */
        private fun findClassByName(objectType: String, context: JSExpression): JSClass? {
            val scoutObject = context.containingModule()
                ?.let { JsModelManager.getOrCreateScoutJsModel(it) }
                ?.findScoutObjects()
                ?.withObjectType(objectType)
                ?.withIncludeDependencies(true)
                ?.first()?.orElse(null)
            return scoutObject?.let { classOf(it) }
        }

        fun classOf(scoutObject: IScoutJsObject): JSClass? = (scoutObject.declaringClass().spi() as? IdeaJavaScriptClass)?.javaScriptClass?.takeIf { it.isValid }

        /**
         * @return The property with the given name declared in the class or one of its super types: a non-static field, an accessor or a function of an interface.
         * In JavaScript classes the fields are defined by assignments in the constructor.
         */
        fun findMember(clazz: JSClass, name: String): JSElement? = withSupers(clazz).firstNotNullOfOrNull { current ->
            val member = current.findFieldByName(name) ?: current.findFunctionByName(name)?.takeIf { current.isInterface || isAccessor(it) }
            member?.takeUnless { isStatic(it) } ?: findConstructorField(current, name)
        }

        private fun findConstructorField(clazz: JSClass, name: String): JSElement? {
            if (DialectDetector.isTypeScript(clazz)) return null
            return FieldSpiUtils.constructorAssignments(clazz)
                .mapNotNull { it.definitionExpression }
                .firstOrNull { definition -> (definition.expression as? JSReferenceExpression)?.let { it.qualifier is JSThisExpression && it.referenceName == name } == true }
        }

        private fun isAccessor(function: JSFunction) = function.isGetProperty || function.isSetProperty

        private fun isStatic(member: JSAttributeListOwner) = member.attributeList?.hasModifier(JSAttributeList.ModifierType.STATIC) == true

        private fun withSupers(clazz: JSClass): Sequence<JSClass> {
            val visited = HashSet<JSClass>()
            fun visit(current: JSClass): Sequence<JSClass> = if (visited.add(current)) sequenceOf(current) + current.supers.asSequence().flatMap { visit(it) } else emptySequence()
            return visit(clazz)
        }
    }
}
