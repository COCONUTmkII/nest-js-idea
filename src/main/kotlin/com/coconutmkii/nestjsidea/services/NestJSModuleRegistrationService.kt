package com.coconutmkii.nestjsidea.services

import com.coconutmkii.nestjsidea.framework.model.NestJSBeanType
import com.coconutmkii.nestjsidea.framework.model.NestJSModuleProperty
import com.coconutmkii.nestjsidea.framework.model.NestJSRegistrationChoice
import com.coconutmkii.nestjsidea.util.resolveLocalInitializer
import com.intellij.lang.ecmascript6.psi.ES6ImportSpecifier
import com.intellij.lang.javascript.psi.JSArrayLiteralExpression
import com.intellij.lang.javascript.psi.JSCallExpression
import com.intellij.lang.javascript.psi.JSExpression
import com.intellij.lang.javascript.psi.JSObjectLiteralExpression
import com.intellij.lang.javascript.psi.JSReferenceExpression
import com.intellij.lang.javascript.psi.ecma6.ES6Decorator
import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass
import com.intellij.lang.javascript.psi.ecmal4.JSAttributeList
import com.intellij.lang.javascript.psi.impl.JSChangeUtil
import com.intellij.lang.javascript.psi.util.JSUtils
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.psi.PsiDocumentManager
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
        val candidates = writableModules(bean, property)
        return NestJSRegistrationChoice(candidates, preferred(bean, property, candidates))
    }

    fun displayLabel(module: TypeScriptClass): String {
        val name = module.name ?: return relativePath(module).orEmpty()
        val path = relativePath(module) ?: return name
        return "$name — $path"
    }

    fun register(bean: TypeScriptClass, module: TypeScriptClass, property: NestJSModuleProperty) {
        // Import insertion rewrites the module file and drops the element passed in.
        val modulePointer = SmartPointerManager.getInstance(project).createSmartPsiElementPointer(module)
        val host = targetFile(module, property) ?: return
        val localName = ensureImport(host, bean) ?: return
        val freshModule = modulePointer.element ?: return
        insertReference(freshModule, property, localName)
    }

    private fun writableModules(bean: TypeScriptClass, property: NestJSModuleProperty): List<TypeScriptClass> {
        val modules = project.service<NestJSModuleService>().findAllNestModules(project)
        return modules
            .asSequence()
            .filter { it.name != null && !isSelf(it, bean) }
            .filter { canReference(it, bean) }
            .filter { canWrite(it, property) }
            .sortedWith(compareBy({ it.name }, { it.containingFile.virtualFile?.path ?: "" }))
            .toList()
    }

    private fun preferred(
        bean: TypeScriptClass,
        property: NestJSModuleProperty,
        candidates: List<TypeScriptClass>,
    ): TypeScriptClass? {
        if (candidates.isEmpty()) return null
        if (candidates.size == 1) return candidates.single()

        val sameFile = candidates.filter { sameFile(it.containingFile, bean.containingFile) }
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

    private fun canReference(module: TypeScriptClass, bean: TypeScriptClass): Boolean {
        return sameFile(module.containingFile, bean.containingFile) || isNamedExport(bean)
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

    private fun insertReference(module: TypeScriptClass, property: NestJSModuleProperty, localName: String) {
        val pointers = SmartPointerManager.getInstance(project).let { manager ->
            dynamicWritableArrays(module, property).map { manager.createSmartPsiElementPointer(it) }
        }
        if (pointers.isNotEmpty()) {
            // reformat after the first array drops the other elements, so each one is restored from its pointer.
            pointers.forEach { pointer ->
                val array = pointer.element ?: return@forEach
                appendToArray(array, localName)
            }
            return
        }
        val literal = project.service<NestJSModuleService>().decoratorMetadataLiteral(module)
        if (literal == null) {
            val call = moduleDecorator(module)?.let(::decoratorCall) ?: return
            addModuleObject(call, property.key, localName)
            return
        }
        val existing = literal.findProperty(property.key)
        if (existing == null) {
            addProperty(literal, property.key, localName)
            return
        }
        val array = writableArray(existing.value) ?: return
        appendToArray(array, localName)
    }

    private fun dynamicWritableArrays(
        module: TypeScriptClass,
        property: NestJSModuleProperty,
    ): List<JSArrayLiteralExpression> =
        project.service<NestJSModuleService>().dynamicMetadataLiterals(module)
            .mapNotNull { literal -> writableArray(literal.findProperty(property.key)?.value) }
            .distinctBy { array -> fileKey(array.containingFile) to array.textRange.startOffset }

    private fun fileKey(file: PsiFile): String = file.virtualFile?.path ?: file.name

    private fun ensureImport(host: PsiFile, bean: TypeScriptClass): String? {
        val exportedName = bean.name ?: return null
        if (sameFile(host, bean.containingFile)) return exportedName
        existingLocalName(host, bean)?.let { return it }
        val specifier = moduleSpecifier(host, bean.containingFile) ?: return null
        insertNamedImport(host, exportedName, specifier)
        return exportedName
    }

    private fun existingLocalName(file: PsiFile, bean: TypeScriptClass): String? =
        PsiTreeUtil.findChildrenOfType(file, ES6ImportSpecifier::class.java).firstNotNullOfOrNull { specifier ->
            if (!resolvesTo(specifier.resolve(), bean)) return@firstNotNullOfOrNull null
            specifier.alias?.name ?: specifier.declaredName ?: specifier.referenceName
        }

    private fun insertNamedImport(host: PsiFile, exportedName: String, specifier: String) {
        // JS PSI add() relocates import declarations, so the text is inserted directly.
        val manager = PsiDocumentManager.getInstance(project)
        val document = manager.getDocument(host)
            ?: host.virtualFile?.let { FileDocumentManager.getInstance().getDocument(it) }
            ?: return
        manager.doPostponedOperationsAndUnblockDocument(document)
        val lastImport = PsiTreeUtil.findChildrenOfType(host, ES6ImportSpecifier::class.java)
            .mapNotNull { it.declaration }
            .maxByOrNull { it.textRange.endOffset }
        val line = "import { $exportedName } from '$specifier';"
        if (lastImport == null) {
            val suffix = if (document.text.startsWith("\n")) "" else "\n"
            document.insertString(0, line + suffix)
        } else {
            document.insertString(lastImport.textRange.endOffset, "\n$line")
        }
        manager.commitDocument(document)
    }

    private fun addModuleObject(call: JSCallExpression, key: String, name: String) {
        val arguments = call.argumentList ?: return
        val literal = JSChangeUtil.createExpressionPsiWithContext(
            "{ $key: [$name] }",
            arguments,
            JSObjectLiteralExpression::class.java,
        ) ?: return
        arguments.addBefore(literal, arguments.lastChild)
        reformat(call)
    }

    private fun addProperty(literal: JSObjectLiteralExpression, key: String, name: String) {
        val property = JSChangeUtil.createObjectLiteralPropertyFromText("$key: [$name]", literal) ?: return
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

    private fun appendToArray(array: JSArrayLiteralExpression, name: String) {
        if (array.expressions.any { referenceName(it) == name }) return
        val element = JSChangeUtil.createExpressionPsiWithContext(
            name,
            array,
            JSReferenceExpression::class.java,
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

    private fun moduleSpecifier(from: PsiFile, to: PsiFile): String? {
        val fromDir = from.virtualFile?.parent ?: return null
        val toFile = to.virtualFile ?: return null
        val relative = VfsUtilCore.findRelativePath(fromDir, toFile, '/') ?: return null
        val withoutExtension = relative.removeSuffix(".ts").removeSuffix(".tsx").removeSuffix(".js")
        return if (withoutExtension.startsWith(".")) withoutExtension else "./$withoutExtension"
    }

    private fun isSiblingModuleFile(module: TypeScriptClass, bean: TypeScriptClass): Boolean {
        val moduleFile = module.containingFile.virtualFile ?: return false
        val beanDir = bean.containingFile.virtualFile?.parent ?: return false
        return moduleFile.parent == beanDir && moduleFile.name.endsWith(".module.ts")
    }

    private fun isNamedExport(clazz: TypeScriptClass): Boolean {
        val list = clazz.attributeList ?: return false
        if (!list.hasModifier(JSAttributeList.ModifierType.EXPORT)) return false
        val exportKeyword = list.findModifierElement(JSAttributeList.ModifierType.EXPORT) ?: return false
        return PsiTreeUtil.skipWhitespacesAndCommentsForward(exportKeyword)?.text != "default"
    }

    private fun isSelf(module: TypeScriptClass, bean: TypeScriptClass): Boolean =
        module.manager.areElementsEquivalent(module, bean)

    private fun sameFile(left: PsiFile, right: PsiFile): Boolean {
        val leftFile = left.virtualFile
        val rightFile = right.virtualFile
        return leftFile != null && leftFile == rightFile
    }

    private fun resolvesTo(resolved: PsiElement?, bean: TypeScriptClass): Boolean {
        val clazz = when (resolved) {
            is TypeScriptClass -> resolved
            else -> resolved?.let { PsiTreeUtil.getParentOfType(it, TypeScriptClass::class.java) }
        } ?: return false
        return bean.manager.areElementsEquivalent(clazz, bean)
    }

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
}
