package com.coconutmkii.nestjsidea.services

import com.coconutmkii.nestjsidea.framework.model.NestJSBeanType
import com.coconutmkii.nestjsidea.framework.model.NestJSModuleProperty
import com.coconutmkii.nestjsidea.framework.model.NestJSRegistrationChoice
import com.coconutmkii.nestjsidea.util.projectRelativePath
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
        val name = module.name ?: return relativePath(module)
        val path = relativePath(module)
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
        if (writeTarget(module, property) == null) return
        val localName = project.service<NestJSImportService>().ensureImport(module.containingFile, bean) ?: return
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

    /** Whether [property] of [module] can be edited at all, checked before anything (imports included) is changed. */
    fun canRegister(module: TypeScriptClass, property: NestJSModuleProperty): Boolean =
        writeTarget(module, property) != null

    private fun canWrite(module: TypeScriptClass, property: NestJSModuleProperty): Boolean =
        canRegister(module, property)

    /**
     * Where [property] of [module] is edited. The static `@Module({...})` metadata has priority: it is used whenever it can
     * be changed, even if a `forRoot()` / `forFeature()` returns a `DynamicModule` that also lists the property.
     * The first writable array of such a dynamic return is only used when the decorator cannot be edited
     * (its array is a call, a reference to another file, `@Module(CONFIG)`, ...). Arrays declared in other files are never
     * written to because they can be shared with other modules.
     */
    private fun writeTarget(module: TypeScriptClass, property: NestJSModuleProperty): WriteTarget? {
        val file = module.containingFile
        val literal = project.service<NestJSModuleService>().decoratorMetadataLiteral(module)
        if (literal != null) {
            val value = literal.findProperty(property.key)?.value ?: return WriteTarget.NewProperty(literal)
            sameFileArray(value, file)?.let { return WriteTarget.Array(it) }
        } else {
            val call = moduleDecorator(module)?.let(::decoratorCall)
            if (call != null && call.arguments.isEmpty()) return WriteTarget.NewObject(call)
        }
        return dynamicWritableArrays(module, property).firstOrNull()?.let { WriteTarget.Array(it) }
    }

    private sealed interface WriteTarget {
        class Array(val array: JSArrayLiteralExpression) : WriteTarget
        class NewProperty(val literal: JSObjectLiteralExpression) : WriteTarget
        class NewObject(val call: JSCallExpression) : WriteTarget
    }

    private fun insertReference(
        module: TypeScriptClass,
        property: NestJSModuleProperty,
        elementText: String,
        alreadyPresent: (JSExpression) -> Boolean,
    ) {
        when (val target = writeTarget(module, property)) {
            is WriteTarget.Array -> appendToArray(target.array, elementText, alreadyPresent)
            is WriteTarget.NewProperty -> addProperty(target.literal, property.key, elementText)
            is WriteTarget.NewObject -> addModuleObject(target.call, property.key, elementText)
            null -> Unit
        }
    }

    private fun dynamicWritableArrays(
        module: TypeScriptClass,
        property: NestJSModuleProperty,
    ): List<JSArrayLiteralExpression> =
        project.service<NestJSModuleService>().dynamicMetadataLiterals(module)
            .mapNotNull { literal -> sameFileArray(literal.findProperty(property.key)?.value, module.containingFile) }
            .distinct()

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

    private fun sameFileArray(expression: JSExpression?, moduleFile: PsiFile): JSArrayLiteralExpression? {
        val array = expression?.resolveLocalInitializer() as? JSArrayLiteralExpression ?: return null
        val arrayFile = array.containingFile.virtualFile
        return array.takeIf { arrayFile != null && arrayFile == moduleFile.virtualFile }
    }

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

    private fun relativePath(module: TypeScriptClass): String =
        module.containingFile.virtualFile?.let { projectRelativePath(project, it) } ?: module.containingFile.name

    private fun reformat(element: PsiElement) {
        CodeStyleManager.getInstance(project).reformat(element)
    }

    companion object {
        const val BEAN_PLACEHOLDER = $$"${bean}"
    }
}
