package com.coconutmkii.nestjsidea.services

import com.coconutmkii.nestjsidea.framework.model.NestJSEnhancerType
import com.coconutmkii.nestjsidea.framework.model.NestJSModuleProperty
import com.coconutmkii.nestjsidea.framework.model.NestJSRegistrationChoice
import com.coconutmkii.nestjsidea.util.NESTJS_COMMON_PACKAGE
import com.coconutmkii.nestjsidea.util.NESTJS_CORE_PACKAGE
import com.coconutmkii.nestjsidea.util.nestCoreMajorVersion
import com.coconutmkii.nestjsidea.util.projectRelativePath
import com.intellij.lang.javascript.psi.JSCallExpression
import com.intellij.lang.javascript.psi.JSExpression
import com.intellij.lang.javascript.psi.JSFunction
import com.intellij.lang.javascript.psi.JSObjectLiteralExpression
import com.intellij.lang.javascript.psi.JSReferenceExpression
import com.intellij.lang.javascript.psi.JSStatement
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

private const val WILDCARD_SPLAT_SINCE_MAJOR = 11

@Service(Service.Level.PROJECT)
class NestJSEnhancerBindingService(private val project: Project) {

    fun resolveControllers(bean: TypeScriptClass): NestJSRegistrationChoice {
        val importService = project.service<NestJSImportService>()
        val registrationService = project.service<NestJSModuleRegistrationService>()
        val candidates = project.service<NestJSControllerService>().findAllNestControllers()
            .asSequence()
            .filter { it.name != null && !it.manager.areElementsEquivalent(it, bean) }
            .filter { importService.canReference(it.containingFile, bean) }
            .sortedWith(compareBy({ it.name }, { it.containingFile.virtualFile?.path ?: "" }))
            .toList()
        return NestJSRegistrationChoice(
            candidates,
            registrationService.preferred(bean, NestJSModuleProperty.CONTROLLERS, candidates),
        )
    }

    fun resolveMiddlewareModules(bean: TypeScriptClass): NestJSRegistrationChoice {
        val importService = project.service<NestJSImportService>()
        val registrationService = project.service<NestJSModuleRegistrationService>()
        val candidates = project.service<NestJSModuleService>().findAllNestModules(project)
            .asSequence()
            .filter { it.name != null && !it.manager.areElementsEquivalent(it, bean) }
            .filter { importService.canReference(it.containingFile, bean) }
            .sortedWith(compareBy({ it.name }, { it.containingFile.virtualFile?.path ?: "" }))
            .toList()
        return NestJSRegistrationChoice(
            candidates,
            registrationService.preferred(bean, NestJSModuleProperty.IMPORTS, candidates),
        )
    }

    fun displayLabel(clazz: TypeScriptClass): String {
        val name = clazz.name ?: return clazz.containingFile.name
        val file = clazz.containingFile.virtualFile ?: return name
        return "$name — ${projectRelativePath(project, file)}"
    }

    fun registerGlobally(bean: TypeScriptClass, module: TypeScriptClass, type: NestJSEnhancerType) {
        val token = type.appToken ?: return
        val beanName = bean.name ?: return
        val registrationService = project.service<NestJSModuleRegistrationService>()
        // Nothing may be written to the module (not even the import) when the provider cannot be added afterwards.
        if (!registrationService.canRegister(module, NestJSModuleProperty.PROVIDERS)) return
        val modulePointer = SmartPointerManager.getInstance(project).createSmartPsiElementPointer(module)
        project.service<NestJSImportService>().ensureNamedImport(module.containingFile, token, NESTJS_CORE_PACKAGE)
        val freshModule = modulePointer.element ?: return
        registrationService.registerProviderObject(
            bean,
            freshModule,
            $$"{ provide: $$token, useClass: ${bean} }",
        ) { expression ->
            val literal = JSUtils.unparenthesize(expression) as? JSObjectLiteralExpression ?: return@registerProviderObject false
            val provide = (literal.findProperty("provide")?.value as? JSReferenceExpression)?.referenceName
            val useClass = (literal.findProperty("useClass")?.value as? JSReferenceExpression)?.referenceName
            provide == token && useClass == beanName
        }
    }

    fun applyToController(bean: TypeScriptClass, controller: TypeScriptClass, type: NestJSEnhancerType) {
        val decoratorName = type.bindingDecorator ?: return
        val controllerPointer = SmartPointerManager.getInstance(project).createSmartPsiElementPointer(controller)
        val host = controller.containingFile
        val importService = project.service<NestJSImportService>()
        // The import of the bean can fail, so it goes first: no stray `UseGuards` import is left behind.
        val localName = importService.ensureImport(host, bean) ?: return
        importService.ensureNamedImport(host, decoratorName, NESTJS_COMMON_PACKAGE)
        val freshController = controllerPointer.element ?: return
        val existing = findDecoratorByName(freshController, decoratorName)
        if (existing != null) {
            appendToDecoratorCall(existing, localName)
        } else {
            addClassDecorator(freshController, "@$decoratorName($localName)")
        }
    }

    fun applyMiddleware(bean: TypeScriptClass, module: TypeScriptClass) {
        val modulePointer = SmartPointerManager.getInstance(project).createSmartPsiElementPointer(module)
        val host = module.containingFile
        val importService = project.service<NestJSImportService>()
        val localName = importService.ensureImport(host, bean) ?: return
        importService.ensureNamedImport(host, "NestModule", NESTJS_COMMON_PACKAGE)
        importService.ensureNamedImport(host, "MiddlewareConsumer", NESTJS_COMMON_PACKAGE)
        var freshModule = modulePointer.element ?: return
        freshModule = ensureImplementsNestModule(freshModule)
        val routes = routesPath(host)
        val configure = findConfigureMethod(freshModule)
        if (configure != null) {
            appendApplyStatement(configure, localName, routes)
        } else {
            addConfigureMethod(freshModule, localName, routes)
        }
    }

    /** `'{*splat}'` is the wildcard of path-to-regexp v8 (Nest 11+), older versions only know `'*'`. */
    private fun routesPath(file: PsiFile): String {
        val source = file.originalFile.virtualFile ?: file.virtualFile
        val major = nestCoreMajorVersion(source)
        return if (major != null && major >= WILDCARD_SPLAT_SINCE_MAJOR) "'{*splat}'" else "'*'"
    }

    fun addInjectableDecorator(clazz: TypeScriptClass) {
        val classPointer = SmartPointerManager.getInstance(project).createSmartPsiElementPointer(clazz)
        project.service<NestJSImportService>()
            .ensureNamedImport(clazz.containingFile, "Injectable", NESTJS_COMMON_PACKAGE)
        val fresh = classPointer.element ?: return
        addClassDecorator(fresh, "@Injectable()")
    }

    private fun findDecoratorByName(clazz: TypeScriptClass, name: String): ES6Decorator? {
        val list = clazz.attributeList ?: return null
        return getStubChildrenOfTypeAsList(list, ES6Decorator::class.java)
            .firstOrNull { it.decoratorName == name }
    }

    private fun appendToDecoratorCall(decorator: ES6Decorator, localName: String) {
        val call = getStubChildrenOfTypeAsList(decorator, PsiElement::class.java)
            .filterIsInstance<JSCallExpression>()
            .firstOrNull()
        if (call == null) {
            val replacement = JSChangeUtil.createJSTreeFromTextWithContext(
                "@${decorator.decoratorName}($localName)",
                decorator,
            )?.psi as? ES6Decorator ?: return
            decorator.replace(replacement)
            return
        }
        val arguments = call.argumentList ?: return
        if (arguments.arguments.any { referenceName(it) == localName }) return
        val argument = JSChangeUtil.createExpressionPsiWithContext(
            localName,
            arguments,
            JSReferenceExpression::class.java,
        ) ?: return
        if (arguments.arguments.isEmpty()) {
            arguments.addBefore(argument, arguments.lastChild)
        } else {
            val last = arguments.arguments.last()
            val comma = trailingComma(last) ?: arguments.addAfter(JSChangeUtil.createCommaPsiElement(arguments), last)
            arguments.addAfter(argument, comma)
        }
        reformat(call)
    }

    private fun addClassDecorator(clazz: TypeScriptClass, decoratorText: String) {
        val decorator = createDecorator(decoratorText, clazz) ?: return
        val attributeList = clazz.attributeList
        if (attributeList == null) {
            clazz.addBefore(decorator, clazz.firstChild)
            clazz.addAfter(PsiParserFacade.getInstance(project).createWhiteSpaceFromText("\n"), decorator)
        } else {
            val firstDecorator = getStubChildrenOfTypeAsList(attributeList, ES6Decorator::class.java).firstOrNull()
            if (firstDecorator != null) {
                attributeList.addBefore(decorator, firstDecorator)
                attributeList.addBefore(
                    PsiParserFacade.getInstance(project).createWhiteSpaceFromText("\n"),
                    firstDecorator,
                )
            } else {
                attributeList.addBefore(decorator, attributeList.firstChild)
            }
        }
        reformat(clazz)
    }

    private fun createDecorator(decoratorText: String, context: PsiElement): ES6Decorator? {
        val tree = JSChangeUtil.createJSTreeFromTextWithContext("$decoratorText\nclass __NestTmp {}", context)
            ?: return null
        return PsiTreeUtil.findChildOfType(tree.psi, ES6Decorator::class.java)
    }

    private fun ensureImplementsNestModule(module: TypeScriptClass): TypeScriptClass {
        if (heritageNames(module).any { it == "NestModule" }) return module
        val implementsList = module.implementsList
        if (implementsList != null) {
            val expression = JSChangeUtil.createExpressionPsiWithContext(
                "NestModule",
                implementsList,
                JSReferenceExpression::class.java,
            ) ?: return module
            val expressions = implementsList.expressions
            if (expressions.isEmpty()) {
                implementsList.add(expression)
            } else {
                val last = expressions.last()
                val comma = trailingComma(last)
                    ?: implementsList.addAfter(JSChangeUtil.createCommaPsiElement(implementsList), last)
                implementsList.addAfter(expression, comma)
            }
            reformat(implementsList)
            return module
        }

        val pointer = SmartPointerManager.getInstance(project).createSmartPsiElementPointer(module)
        val document = com.intellij.psi.PsiDocumentManager.getInstance(project).getDocument(module.containingFile)
            ?: return module
        val absolute = classBodyBraceOffset(module) ?: return module
        val manager = com.intellij.psi.PsiDocumentManager.getInstance(project)
        manager.doPostponedOperationsAndUnblockDocument(document)
        document.insertString(absolute, " implements NestModule ")
        manager.commitDocument(document)
        return pointer.element ?: module
    }

    /** Offset of the `{` that opens the class body (after the name / heritage clause, not inside decorators). */
    private fun classBodyBraceOffset(module: TypeScriptClass): Int? {
        val name = module.nameIdentifier ?: return null
        val text = module.containingFile.text
        var i = name.textRange.endOffset
        // `{` inside `<...>` belongs to a type argument (`class A<T extends { x: number }>`, `extends Base<{ a: 1 }>`).
        var angleDepth = 0
        while (i < module.textRange.endOffset && i < text.length) {
            when {
                text[i] == '<' -> angleDepth++
                text[i] == '>' && angleDepth > 0 && text.getOrNull(i - 1) != '=' -> angleDepth--
                text[i] == '{' && angleDepth == 0 -> return i
            }
            i++
        }
        return null
    }

    private fun findConfigureMethod(module: TypeScriptClass): JSFunction? =
        module.functions.firstOrNull { it.name == "configure" }

    private fun appendApplyStatement(configure: JSFunction, localName: String, routes: String) {
        val body = configure.block ?: return
        val consumerName = configure.parameterList?.parameters?.firstOrNull()?.name ?: "consumer"
        val statementText = "$consumerName.apply($localName).forRoutes($routes);"
        val statement = JSChangeUtil.createStatementPsiFromTextWithContext(
            statementText,
            body,
            JSStatement::class.java,
        ) ?: return
        body.addBefore(statement, body.lastChild)
        reformat(body)
    }

    private fun addConfigureMethod(module: TypeScriptClass, localName: String, routes: String) {
        val methodText = """
    configure(consumer: MiddlewareConsumer) {
        consumer.apply($localName).forRoutes($routes);
    }
""".trimEnd()
        val document = com.intellij.psi.PsiDocumentManager.getInstance(project).getDocument(module.containingFile)
            ?: return
        val closingBrace = module.textRange.endOffset - 1
        if (closingBrace < 0 || document.charsSequence.getOrNull(closingBrace) != '}') return
        val manager = com.intellij.psi.PsiDocumentManager.getInstance(project)
        manager.doPostponedOperationsAndUnblockDocument(document)
        val prefix = if (document.charsSequence.getOrNull(closingBrace - 1) == '\n') "" else "\n"
        document.insertString(closingBrace, "$prefix$methodText\n")
        manager.commitDocument(document)
    }

    private fun heritageNames(clazz: TypeScriptClass): List<String> {
        val list = clazz.implementsList ?: return emptyList()
        return list.expressions.map { it.text.substringBefore('<').trim() }
    }

    private fun referenceName(expression: JSExpression): String? =
        (JSUtils.unparenthesize(expression) as? JSReferenceExpression)?.referenceName

    private fun trailingComma(element: PsiElement): PsiElement? =
        PsiTreeUtil.skipWhitespacesAndCommentsForward(element)?.takeIf { it.text == "," }

    private fun reformat(element: PsiElement) {
        CodeStyleManager.getInstance(project).reformat(element)
    }
}
