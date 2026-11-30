package com.coconutmkii.nestjsidea.services

import com.coconutmkii.nestjsidea.framework.model.NestJSBeanType
import com.coconutmkii.nestjsidea.framework.model.NestJSEnhancerType
import com.coconutmkii.nestjsidea.framework.model.NestJSProviderProperty
import com.intellij.lang.javascript.psi.JSCallExpression
import com.intellij.lang.javascript.psi.JSFunction
import com.intellij.lang.javascript.psi.JSObjectLiteralExpression
import com.intellij.lang.javascript.psi.JSParameter
import com.intellij.lang.javascript.psi.JSProperty
import com.intellij.lang.javascript.psi.JSReferenceExpression
import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass
import com.intellij.lang.javascript.psi.ecmal4.JSClass
import com.intellij.lang.javascript.psi.util.JSUtils
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiReference
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.search.searches.ReferencesSearch
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.intellij.psi.util.PsiModificationTracker
import com.intellij.psi.util.PsiTreeUtil

@Service(Service.Level.PROJECT)
class NestJSEnhancerService(private val project: Project) {

    fun kindOf(clazz: TypeScriptClass): NestJSEnhancerType? =
        kindOf(clazz, mutableSetOf())

    private fun kindOf(clazz: TypeScriptClass, visited: MutableSet<TypeScriptClass>): NestJSEnhancerType? {
        if (!visited.add(clazz)) return null

        for (name in heritageTypeNames(clazz, implements = true)) {
            NestJSEnhancerType.byInterfaceName(name)?.let { return it }
        }

        val decoratorService = project.service<NestJSDecoratorService>()
        if (decoratorService.findNestDecorator(clazz, NestJSEnhancerType.CATCH_DECORATOR) != null) {
            return NestJSEnhancerType.FILTER
        }

        val extendsExpression = heritageExpressions(clazz, implements = false).firstOrNull() ?: return null
        val extendsRef = when (val unwrapped = JSUtils.unparenthesize(extendsExpression)) {
            is JSReferenceExpression -> unwrapped
            is JSCallExpression -> unwrapped.methodExpression as? JSReferenceExpression
            else -> null
        } ?: return null

        if (extendsRef.referenceName == NestJSEnhancerType.AUTH_GUARD) {
            return NestJSEnhancerType.GUARD
        }

        val parent = resolveClass(extendsRef) ?: return null
        return kindOf(parent, visited)
    }

    fun isBound(clazz: TypeScriptClass): Boolean =
        CachedValuesManager.getCachedValue(clazz) {
            CachedValueProvider.Result.create(
                findBindingReference(clazz) != null,
                PsiModificationTracker.MODIFICATION_COUNT,
            )
        }

    fun findBindingReference(clazz: TypeScriptClass): PsiReference? {
        val scope = GlobalSearchScope.projectScope(project)
        val references = ReferencesSearch.search(clazz, scope).findAll().asSequence() +
            clazz.constructors.asSequence().flatMap { ReferencesSearch.search(it, scope).findAll().asSequence() }
        return references.firstOrNull { reference -> isBindingUsage(reference.element, clazz) }
    }

    private fun isBindingUsage(element: PsiElement, clazz: TypeScriptClass): Boolean {
        if (clazz.nameIdentifier != null && clazz.manager.areElementsEquivalent(element, clazz.nameIdentifier)) {
            return false
        }

        // @UseGuards(X), @Param('id', X), app.useGlobalFilters(new X()), consumer.apply(X)
        val call = PsiTreeUtil.getParentOfType(element, JSCallExpression::class.java)
        if (call != null && isInCallArguments(element, call) && isBindingCall(call)) {
            return true
        }

        if (isAppProviderBinding(element)) return true
        if (isExtendsUsage(element, clazz)) return true
        return false
    }

    private fun isBindingCall(call: JSCallExpression): Boolean {
        val decorator = PsiTreeUtil.getParentOfType(call, com.intellij.lang.javascript.psi.ecma6.ES6Decorator::class.java)
        val decoratorName = decorator?.decoratorName
        if (decoratorName != null &&
            (decoratorName in NestJSEnhancerType.BINDING_CALLS || decoratorName in PARAMETER_BINDING_DECORATORS)
        ) {
            return true
        }
        val method = call.methodExpression as? JSReferenceExpression ?: return false
        val name = method.referenceName ?: return false
        if (name == NestJSEnhancerType.APPLY_METHOD) return isMiddlewareConsumer(method.qualifier)
        return name in NestJSEnhancerType.BINDING_CALLS
    }

    /** `consumer` in `configure(consumer: MiddlewareConsumer)`, so `fn.apply(X)` is not mistaken for a binding. */
    private fun isMiddlewareConsumer(qualifier: PsiElement?): Boolean {
        val parameter = (qualifier as? JSReferenceExpression)?.resolve() as? JSParameter ?: return false
        val function = PsiTreeUtil.getParentOfType(parameter, JSFunction::class.java)
        return function?.name == "configure" || parameter.text.contains(MIDDLEWARE_CONSUMER)
    }

    private fun isInCallArguments(element: PsiElement, call: JSCallExpression): Boolean {
        val argumentList = call.argumentList ?: return false
        return PsiTreeUtil.isAncestor(argumentList, element, false)
    }

    private fun isAppProviderBinding(element: PsiElement): Boolean {
        val property = PsiTreeUtil.getParentOfType(element, JSProperty::class.java) ?: return false
        val key = property.name ?: return false
        if (key !in PROVIDER_VALUE_KEYS) return false
        val literal = property.parent as? JSObjectLiteralExpression ?: return false
        val provide = literal.findProperty(NestJSProviderProperty.PROVIDE.key)?.value as? JSReferenceExpression
            ?: return false
        return provide.referenceName in NestJSEnhancerType.APP_TOKENS
    }

    private fun isExtendsUsage(element: PsiElement, clazz: TypeScriptClass): Boolean {
        val owner = PsiTreeUtil.getParentOfType(element, TypeScriptClass::class.java) ?: return false
        return !owner.manager.areElementsEquivalent(owner, clazz) && heritageExpressions(owner, implements = false).any { expression ->
            PsiTreeUtil.isAncestor(expression, element, false) ||
                    resolveClass(
                        when (val unwrapped = JSUtils.unparenthesize(expression)) {
                            is JSReferenceExpression -> unwrapped
                            is JSCallExpression -> unwrapped.methodExpression as? JSReferenceExpression
                            else -> null
                        } ?: return@any false
                    )?.let { owner.manager.areElementsEquivalent(it, clazz) } == true
        }
    }

    private fun heritageTypeNames(clazz: TypeScriptClass, implements: Boolean): List<String> =
        heritageExpressions(clazz, implements).mapNotNull { expression ->
            val text = when (val unwrapped = JSUtils.unparenthesize(expression)) {
                is JSReferenceExpression -> unwrapped.referenceName
                is JSCallExpression -> (unwrapped.methodExpression as? JSReferenceExpression)?.referenceName
                else -> unwrapped?.text?.substringBefore('<')?.trim()
            }
            text?.substringBefore('<')?.trim()?.takeIf { it.isNotEmpty() }
        }

    private fun heritageExpressions(clazz: TypeScriptClass, implements: Boolean): List<com.intellij.lang.javascript.psi.JSExpression> {
        val list = (if (implements) clazz.implementsList else clazz.extendsList) ?: return emptyList()
        return list.expressions.toList()
    }

    private fun resolveClass(reference: JSReferenceExpression): TypeScriptClass? {
        return when (val resolved = reference.resolve()) {
            is TypeScriptClass -> resolved
            is JSClass -> null
            else -> resolved?.let { PsiTreeUtil.getParentOfType(it, TypeScriptClass::class.java) }
        }
    }

    fun hasInjectableDecorator(clazz: TypeScriptClass): Boolean =
        project.service<NestJSDecoratorService>()
            .findNestDecorator(clazz, NestJSBeanType.INJECTABLE.normalizedName) != null

    fun hasCatchDecorator(clazz: TypeScriptClass): Boolean =
        project.service<NestJSDecoratorService>()
            .findNestDecorator(clazz, NestJSEnhancerType.CATCH_DECORATOR) != null

    fun hasConstructorDependencies(clazz: TypeScriptClass): Boolean {
        val constructor = clazz.constructor ?: clazz.functions.firstOrNull { it.isConstructor } ?: return false
        return constructor.parameterList?.parameters?.isNotEmpty() == true
    }

    companion object {
        private const val MIDDLEWARE_CONSUMER = "MiddlewareConsumer"

        /** `{ provide: APP_GUARD, useClass: X }`, `useExisting: X`, `useValue: new X()`, `useFactory: () => new X()` */
        private val PROVIDER_VALUE_KEYS = setOf(
            NestJSProviderProperty.USE_CLASS.key,
            NestJSProviderProperty.USE_EXISTING.key,
            "useValue",
            "useFactory",
        )

        private val PARAMETER_BINDING_DECORATORS = setOf(
            "Param", "Body", "Query", "Headers", "HostParam", "UploadedFile", "UploadedFiles",
        )
    }
}
