package com.coconutmkii.nestjsidea.services

import com.coconutmkii.nestjsidea.framework.model.NestJSBeanType
import com.coconutmkii.nestjsidea.framework.model.NestJSModuleProperty
import com.coconutmkii.nestjsidea.framework.model.NestJSRegistrationChoice
import com.coconutmkii.nestjsidea.util.resolveLocalInitializer
import com.intellij.lang.javascript.psi.JSArrayLiteralExpression
import com.intellij.lang.javascript.psi.JSCallExpression
import com.intellij.lang.javascript.psi.JSExpression
import com.intellij.lang.javascript.psi.JSObjectLiteralExpression
import com.intellij.lang.javascript.psi.JSReferenceExpression
import com.intellij.lang.javascript.psi.ecma6.ES6Decorator
import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass
import com.intellij.lang.javascript.psi.impl.JSChangeUtil
import com.intellij.lang.javascript.psi.util.JSUtils
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiParserFacade
import com.intellij.psi.SmartPointerManager
import com.intellij.psi.codeStyle.CodeStyleManager
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.psi.util.PsiTreeUtil.getStubChildrenOfTypeAsList

@Service(Service.Level.PROJECT)
class NestJSModuleRegistrationService(private val project: Project) {

    fun resolve(bean: TypeScriptClass, property: NestJSModuleProperty): NestJSRegistrationChoice {
        val candidates = writableModules(bean, property) { true }
        return NestJSRegistrationChoice(candidates, preferred(bean, property, candidates))
    }

    fun resolveRootProviders(bean: TypeScriptClass): NestJSRegistrationChoice {
        val moduleService = project.service<NestJSModuleService>()
        val candidates = writableModules(bean, NestJSModuleProperty.PROVIDERS) { moduleService.isRootModule(it) }
        return NestJSRegistrationChoice(candidates, preferred(bean, NestJSModuleProperty.PROVIDERS, candidates))
    }

    fun displayLabel(module: TypeScriptClass): String {
        val name = module.name ?: return relativePath(module).orEmpty()
        val path = relativePath(module) ?: return name
        return "$name — $path"
    }

    fun register(bean: TypeScriptClass, module: TypeScriptClass, property: NestJSModuleProperty) {
        registerElement(bean, module, property, null)
    }

    fun registerProviderObject(
        bean: TypeScriptClass,
        module: TypeScriptClass,
        elementText: String,
        alreadyPresent: (JSExpression) -> Boolean,
    ) {
        registerElement(bean, module, NestJSModuleProperty.PROVIDERS, elementText to alreadyPresent)
    }

    private fun registerElement(
        bean: TypeScriptClass,
        module: TypeScriptClass,
        property: NestJSModuleProperty,
        custom: Pair<String, (JSExpression) -> Boolean>?,
    ) {
        val modulePointer = SmartPointerManager.getInstance(project).createSmartPsiElementPointer(module)
        val host = targetFile(module, property) ?: return
        val localName = project.service<NestJSImportService>().ensureImport(host, bean) ?: return
        val freshModule = modulePointer.element ?: return
        val text = custom?.first?.replace(BEAN_PLACEHOLDER, localName) ?: localName
        val duplicate = custom?.second ?: { expression -> referenceName(expression) == localName }
        insertReference(freshModule, property, text, duplicate)
    }

    private fun writableModules(
        bean: TypeScriptClass,
        property: NestJSModuleProperty,
        extraFilter: (TypeScriptClass) -> Boolean,
    ): List<TypeScriptClass> {
        val importService = project.service<NestJSImportService>()
        val modules = project.service<NestJSModuleService>().findAllNestModules(project)
        return modules
            .asSequence()
            .filter { it.name != null && !isSelf(it, bean) }
            .filter { importService.canReference(it.containingFile, bean) }
            .filter { canWrite(it, property) }
            .filter(extraFilter)
            .sortedWith(compareBy({ it.name }, { it.containingFile.virtualFile?.path ?: "" }))
            .toList()
    }

    fun preferred(
        bean: TypeScriptClass,
        property: NestJSModuleProperty,
        candidates: List<TypeScriptClass>,
    ): TypeScriptClass? {
        if (candidates.isEmpty()) return null
        if (candidates.size == 1) return candidates.single()

        val importService = project.service<NestJSImportService>()
        val sameFile = candidates.filter { importService.sameFile(it.containingFile, bean.containingFile) }
        if (sameFile.size == 1) return sameFile.single()
        if (sameFile.size > 1) return null

        val sameDirectory = candidates.filter { isSiblingModuleFile(it, bean) }
        if (sameDirectory.size == 1) return sameDirectory.single()
        if (sameDirectory.size > 1) return null

        if (property == NestJSModuleProperty.IMPORTS) {
            val moduleService = project.service<NestJSModuleService>()
            val roots = candidates.filter { moduleService.isRootModule(it) }
            if (roots.size == 1) return roots.single()
        }
        return null
    }

    private fun canWrite(module: TypeScriptClass, property: NestJSModuleProperty): Boolean {
        if (dynamicWritableArrays(module, property).isNotEmpty()) return true
        val literal = project.service<NestJSModuleService>().decoratorMetadataLiteral(module)
            ?: return moduleDecorator(module)?.let(::decoratorCall) != null
        val value = literal.findProperty(property.key)?.value ?: return true
        return writableArray(value) != null
    }

    private fun targetFile(module: TypeScriptClass, property: NestJSModuleProperty): PsiFile? {
        val dynamicArrays = dynamicWritableArrays(module, property)
        if (dynamicArrays.isNotEmpty()) {
            return dynamicArrays.map { it.containingFile }.distinctBy { fileKey(it) }.singleOrNull()
                ?: module.containingFile
        }
        val literal = project.service<NestJSModuleService>().decoratorMetadataLiteral(module)
            ?: return moduleDecorator(module)?.let(::decoratorCall)?.containingFile
        val propertyValue = literal.findProperty(property.key)?.value ?: return literal.containingFile
        return writableArray(propertyValue)?.containingFile
    }

    private fun insertReference(
        module: TypeScriptClass,
        property: NestJSModuleProperty,
        elementText: String,
        alreadyPresent: (JSExpression) -> Boolean,
    ) {
        val pointers = SmartPointerManager.getInstance(project).let { manager ->
            dynamicWritableArrays(module, property).map { manager.createSmartPsiElementPointer(it) }
        }
        if (pointers.isNotEmpty()) {
            pointers.forEach { pointer ->
                val array = pointer.element ?: return@forEach
                appendToArray(array, elementText, alreadyPresent)
            }
            return
        }
        val literal = project.service<NestJSModuleService>().decoratorMetadataLiteral(module)
        if (literal == null) {
            val call = moduleDecorator(module)?.let(::decoratorCall) ?: return
            addModuleObject(call, property.key, elementText)
            return
        }
        val existing = literal.findProperty(property.key)
        if (existing == null) {
            addProperty(literal, property.key, elementText)
            return
        }
        val array = writableArray(existing.value) ?: return
        appendToArray(array, elementText, alreadyPresent)
    }

    private fun dynamicWritableArrays(
        module: TypeScriptClass,
        property: NestJSModuleProperty,
    ): List<JSArrayLiteralExpression> =
        project.service<NestJSModuleService>().dynamicMetadataLiterals(module)
            .mapNotNull { literal -> writableArray(literal.findProperty(property.key)?.value) }
            .distinctBy { array -> fileKey(array.containingFile) to array.textRange.startOffset }

    private fun fileKey(file: PsiFile): String = file.virtualFile?.path ?: file.name

    private fun addModuleObject(call: JSCallExpression, key: String, elementText: String) {
        val arguments = call.argumentList ?: return
        val literal = JSChangeUtil.createExpressionPsiWithContext(
            "{ $key: [$elementText] }",
            arguments,
            JSObjectLiteralExpression::class.java,
        ) ?: return
        arguments.addBefore(literal, arguments.lastChild)
        reformat(call)
    }

    private fun addProperty(literal: JSObjectLiteralExpression, key: String, elementText: String) {
        val property = JSChangeUtil.createObjectLiteralPropertyFromText("$key: [$elementText]", literal) ?: return
        val properties = literal.properties
        if (properties.isEmpty()) {
            literal.addBefore(property, literal.lastChild)
        } else {
            val last = properties.last()
            val comma = trailingComma(last) ?: literal.addAfter(JSChangeUtil.createCommaPsiElement(literal), last)
            val added = literal.addAfter(property, comma)
            if (literal.text.contains("\n")) {
                val newline = PsiParserFacade.getInstance(project).createWhiteSpaceFromText("\n")
                literal.addBefore(newline, added)
            }
        }
        reformat(literal)
    }

    private fun appendToArray(
        array: JSArrayLiteralExpression,
        elementText: String,
        alreadyPresent: (JSExpression) -> Boolean,
    ) {
        if (array.expressions.any(alreadyPresent)) return
        val element = JSChangeUtil.createExpressionPsiWithContext(
            elementText,
            array,
            JSExpression::class.java,
        ) ?: return
        val expressions = array.expressions
        if (expressions.isEmpty()) {
            array.addBefore(element, array.lastChild)
        } else {
            val last = expressions.last()
            val comma = trailingComma(last) ?: array.addAfter(JSChangeUtil.createCommaPsiElement(array), last)
            array.addAfter(element, comma)
        }
        reformat(array)
    }

    private fun writableArray(expression: JSExpression?): JSArrayLiteralExpression? =
        expression?.resolveLocalInitializer() as? JSArrayLiteralExpression

    private fun moduleDecorator(module: TypeScriptClass): ES6Decorator? =
        project.service<NestJSDecoratorService>()
            .findNestDecorator(module, NestJSBeanType.MODULE.normalizedName)

    private fun decoratorCall(decorator: ES6Decorator): JSCallExpression? =
        getStubChildrenOfTypeAsList(decorator, PsiElement::class.java)
            .filterIsInstance<JSCallExpression>()
            .firstOrNull()

    private fun isSiblingModuleFile(module: TypeScriptClass, bean: TypeScriptClass): Boolean {
        val moduleFile = module.containingFile.virtualFile ?: return false
        val beanDir = bean.containingFile.virtualFile?.parent ?: return false
        return moduleFile.parent == beanDir && moduleFile.name.endsWith(".module.ts")
    }

    private fun isSelf(module: TypeScriptClass, bean: TypeScriptClass): Boolean =
        module.manager.areElementsEquivalent(module, bean)

    private fun referenceName(expression: JSExpression): String? =
        (JSUtils.unparenthesize(expression) as? JSReferenceExpression)?.referenceName

    private fun trailingComma(element: PsiElement): PsiElement? =
        PsiTreeUtil.skipWhitespacesAndCommentsForward(element)?.takeIf { it.text == "," }

    private fun relativePath(module: TypeScriptClass): String? {
        val file = module.containingFile.virtualFile ?: return module.containingFile.name
        val base = project.basePath ?: return file.name
        val path = file.path
        return if (path.startsWith(base)) path.removePrefix(base).trimStart('/') else file.name
    }

    private fun reformat(element: PsiElement) {
        CodeStyleManager.getInstance(project).reformat(element)
    }

    companion object {
        const val BEAN_PLACEHOLDER = "\${bean}"
    }
}
