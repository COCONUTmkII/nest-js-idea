package com.coconutmkii.nestjsidea.services

import com.coconutmkii.nestjsidea.framework.model.BeanRef
import com.coconutmkii.nestjsidea.framework.model.FORWARD_REF_FUNCTION
import com.coconutmkii.nestjsidea.framework.model.NestJSBeanType
import com.coconutmkii.nestjsidea.framework.model.NestJSProviderProperty
import com.coconutmkii.nestjsidea.framework.model.NestJsModuleMetadata
import com.coconutmkii.nestjsidea.framework.model.containsBean
import com.coconutmkii.nestjsidea.util.resolveLocalInitializer
import com.coconutmkii.nestjsidea.util.toBeanRef
import com.intellij.lang.javascript.psi.JSArrayLiteralExpression
import com.intellij.lang.javascript.psi.JSCallExpression
import com.intellij.lang.javascript.psi.JSConditionalExpression
import com.intellij.lang.javascript.psi.JSExpression
import com.intellij.lang.javascript.psi.JSObjectLiteralExpression
import com.intellij.lang.javascript.psi.JSReferenceExpression
import com.intellij.lang.javascript.psi.JSSpreadExpression
import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass
import com.intellij.lang.javascript.psi.util.JSUtils
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil

@Service(Service.Level.PROJECT)
class NestJSBeanService {

    fun isNestJsBeanReferenced(
        clazz: TypeScriptClass,
        beanType: NestJSBeanType
    ): Boolean {
        if (clazz.name == null) return false

        val project = clazz.project
        val moduleService = project.service<NestJSModuleService>()
        val allModules = moduleService.findAllNestModules(project)

        return when (beanType) {
            NestJSBeanType.MODULE -> moduleService.isModuleUsedAnywhere(clazz, allModules)
            NestJSBeanType.CONTROLLER -> isRegistered(clazz, allModules) { it.controllers }
            NestJSBeanType.INJECTABLE -> {
                // The cheap metadata check goes first: the reference search behind isBound runs only for unregistered classes.
                if (isRegistered(clazz, allModules) { it.providers }) return true
                val enhancerService = project.service<NestJSEnhancerService>()
                enhancerService.kindOf(clazz) != null || enhancerService.isBound(clazz)
            }
            NestJSBeanType.RESOLVER -> true
        }
    }

    /** Whether [clazz] is listed in the metadata section chosen by [selector] of any of [modules]. */
    fun isRegistered(
        clazz: TypeScriptClass,
        modules: List<TypeScriptClass>,
        selector: (NestJsModuleMetadata) -> Set<BeanRef>,
    ): Boolean {
        val moduleService = clazz.project.service<NestJSModuleService>()
        return modules.any { module -> selector(moduleService.buildModuleMetadata(module)).containsBean(clazz) }
    }

    fun resolveArrayElements(expression: JSExpression): Set<BeanRef> =
        resolveArrayElements(expression, mutableSetOf(), mutableSetOf())

    private fun resolveArrayElements(
        expression: JSExpression,
        visited: MutableSet<PsiElement>,
        result: MutableSet<BeanRef>,
    ): Set<BeanRef> {
        if (!visited.add(expression)) return result

        when (val unwrapped = JSUtils.unparenthesize(expression)) {
            is JSArrayLiteralExpression ->
                unwrapped.expressions.forEach { collectElement(it, visited, result) }

            is JSReferenceExpression ->
                unwrapped.resolveLocalInitializer()?.let { resolveArrayElements(it, visited, result) }

            // [...(isProd ? [ProdModule] : [])]
            is JSConditionalExpression -> {
                unwrapped.thenBranch?.let { resolveArrayElements(it, visited, result) }
                unwrapped.elseBranch?.let { resolveArrayElements(it, visited, result) }
            }
        }
        return result
    }

    private fun collectElement(
        element: JSExpression?,
        visited: MutableSet<PsiElement>,
        result: MutableSet<BeanRef>,
    ) {
        when (val e = JSUtils.unparenthesize(element ?: return)) {
            is JSReferenceExpression -> {
                val variableInitializer = e.resolveLocalInitializer()
                if (variableInitializer != null) {
                    resolveArrayElements(variableInitializer, visited, result)
                } else {
                    e.toBeanRef()?.let(result::add)
                }
            }
            is JSSpreadExpression ->
                resolveArrayElements(e.expression ?: return, visited, result)
            is JSCallExpression -> {
                val method = e.methodExpression as? JSReferenceExpression
                when {
                    // [ConfigModule.forRoot()], [TypeOrmModule.forFeature([...])]
                    method?.qualifier != null ->
                        (method.qualifier as? JSReferenceExpression)?.toBeanRef()?.let(result::add)

                    // [forwardRef(() => UserModule)]
                    method?.referenceName == FORWARD_REF_FUNCTION ->
                        e.arguments.firstOrNull()
                            ?.let { PsiTreeUtil.findChildrenOfType(it, JSReferenceExpression::class.java) }
                            ?.forEach { ref -> ref.toBeanRef()?.let(result::add) }
                }
            }

            // [{ provide: TOKEN, useClass: MyService }]
            is JSObjectLiteralExpression -> {
                NestJSProviderProperty.entries.forEach { provider ->
                    (e.findProperty(provider.key)?.initializer as? JSReferenceExpression)
                        ?.toBeanRef()?.let(result::add)
                }
            }

            // [isProd ? ProdModule : DevModule]
            is JSConditionalExpression -> {
                collectElement(e.thenBranch, visited, result)
                collectElement(e.elseBranch, visited, result)
            }
        }
    }

    fun findModulesUsingBean(element: TypeScriptClass, beanType: NestJSBeanType): List<TypeScriptClass> {
        val moduleService = element.project.service<NestJSModuleService>()
        val allModules = moduleService.findAllNestModules(element.project)
        val selector: (NestJsModuleMetadata) -> Set<BeanRef> = when (beanType) {
            NestJSBeanType.CONTROLLER -> { metadata -> metadata.controllers }
            NestJSBeanType.INJECTABLE -> { metadata -> metadata.providers }
            NestJSBeanType.MODULE -> { metadata -> metadata.imports }
            NestJSBeanType.RESOLVER -> return emptyList()
        }
        return allModules.filter { module -> selector(moduleService.buildModuleMetadata(module)).containsBean(element) }
    }
}
