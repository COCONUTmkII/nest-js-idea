package com.coconutmkii.nestjsidea.services

import com.coconutmkii.nestjsidea.framework.model.BeanRef
import com.coconutmkii.nestjsidea.framework.model.DYNAMIC_MODULE_DISCRIMINATOR
import com.coconutmkii.nestjsidea.framework.model.NestJSBeanType
import com.coconutmkii.nestjsidea.framework.model.NestJSModuleProperty
import com.coconutmkii.nestjsidea.framework.model.NestJsModuleMetadata
import com.coconutmkii.nestjsidea.framework.model.containsBean
import com.coconutmkii.nestjsidea.index.NestJSDecoratorIndex
import com.coconutmkii.nestjsidea.index.NestJSRootModuleIndex
import com.coconutmkii.nestjsidea.util.resolveLocalInitializer
import com.coconutmkii.nestjsidea.util.resolveToClass
import com.intellij.lang.javascript.psi.JSObjectLiteralExpression
import com.intellij.lang.javascript.psi.JSReferenceExpression
import com.intellij.lang.javascript.psi.JSReturnStatement
import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass
import com.intellij.lang.javascript.psi.ecma6.TypeScriptFunction
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Key
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.psi.impl.source.PsiFileWithStubSupport
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.util.CachedValue
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.intellij.psi.util.PsiModificationTracker
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.indexing.FileBasedIndex

@Service(Service.Level.PROJECT)
class NestJSModuleService {

    private val rootModuleKey = Key.create<CachedValue<Boolean>>("nestjs.root.module")

    private val dynamicLiteralsKey =
        Key.create<CachedValue<List<JSObjectLiteralExpression>>>("nestjs.dynamic.module.literals")

    private val modulesCacheKey =
        Key.create<CachedValue<List<TypeScriptClass>>>(
            "nestjs.modules.cache"
        )

    /** Whether [module] is passed to a bootstrap call (`NestFactory.create(AppModule)`, see [NestJSRootModuleIndex]). */
    fun isRootModule(module: TypeScriptClass): Boolean =
        CachedValuesManager.getManager(module.project).getCachedValue(
            module,
            rootModuleKey,
            { CachedValueProvider.Result.create(computeIsRootModule(module), PsiModificationTracker.MODIFICATION_COUNT) },
            false,
        )

    private fun computeIsRootModule(module: TypeScriptClass): Boolean {
        val name = module.name ?: return false
        val psiManager = PsiManager.getInstance(module.project)
        val files = FileBasedIndex.getInstance()
            .getContainingFiles(NestJSRootModuleIndex.KEY, name, GlobalSearchScope.projectScope(module.project))

        return files.any { file ->
            val psiFile = psiManager.findFile(file) ?: return@any false
            NestJSRootModuleIndex.rootModuleReferences(psiFile).any { reference ->
                val resolved = reference.resolveToClass()
                if (resolved != null) module.manager.areElementsEquivalent(resolved, module) else reference.referenceName == name
            }
        }
    }

    fun findAllNestModules(
        project: Project
    ): List<TypeScriptClass> = CachedValuesManager
        .getManager(project)
        .getCachedValue(
            project,
            modulesCacheKey,
            {
                CachedValueProvider.Result.create(
                    findClassesWithDecorator(project, NestJSBeanType.MODULE.normalizedName),
                    PsiModificationTracker.MODIFICATION_COUNT
                )
            },
            false
        )

    fun findClassesWithDecorator(project: Project, decoratorName: String): List<TypeScriptClass> {
        val scope = GlobalSearchScope.projectScope(project)
        val psiManager = PsiManager.getInstance(project)
        val files = FileBasedIndex.getInstance()
            .getContainingFiles(NestJSDecoratorIndex.KEY, decoratorName, scope)

        return files.flatMap { vf ->
            val psiFile = psiManager.findFile(vf) ?: return@flatMap emptyList()
            classesWithDecorator(psiFile, decoratorName)
        }
    }

    fun isModuleImported(
        module: TypeScriptClass,
        target: TypeScriptClass
    ): Boolean = buildModuleMetadata(module).imports.containsBean(target)

    fun buildModuleMetadata(module: TypeScriptClass): NestJsModuleMetadata =
        CachedValuesManager.getCachedValue(module) {
            val literals = listOfNotNull(decoratorMetadataLiteral(module)) + dynamicMetadataLiterals(module)
            CachedValueProvider.Result.create(
                literals.fold(NestJsModuleMetadata.EMPTY) { metadata, literal -> metadata.merge(metadataOf(literal)) },
                PsiModificationTracker.MODIFICATION_COUNT
            )
        }

    /** The `{...}` passed to `@Module(...)`, or `null` for `@Module()` / a non-literal argument. */
    fun decoratorMetadataLiteral(module: TypeScriptClass): JSObjectLiteralExpression? {
        val decoratorService = module.project.service<NestJSDecoratorService>()
        val decorator = decoratorService.findNestDecorator(module, NestJSBeanType.MODULE.normalizedName) ?: return null
        return decoratorService.getObjectLiteralInitializer(decorator)
    }

    /**
     * `DynamicModule` objects returned from the module's own methods, e.g. `forRoot()`, either inline or through a
     * local variable (`return result`). Only literals in the module's file are returned, since they are edited in place.
     */
    fun dynamicMetadataLiterals(module: TypeScriptClass): List<JSObjectLiteralExpression> =
        CachedValuesManager.getManager(module.project).getCachedValue(
            module,
            dynamicLiteralsKey,
            {
                CachedValueProvider.Result.create(
                    computeDynamicMetadataLiterals(module),
                    PsiModificationTracker.MODIFICATION_COUNT,
                )
            },
            false,
        )

    private fun computeDynamicMetadataLiterals(module: TypeScriptClass): List<JSObjectLiteralExpression> {
        val moduleFile = module.containingFile.virtualFile
        return PsiTreeUtil.findChildrenOfType(module, TypeScriptFunction::class.java)
            .asSequence()
            .filter { function ->
                val owner = PsiTreeUtil.getParentOfType(function, TypeScriptClass::class.java)
                owner != null && module.manager.areElementsEquivalent(owner, module)
            }
            .flatMap { function -> PsiTreeUtil.findChildrenOfType(function, JSReturnStatement::class.java).asSequence() }
            .mapNotNull { statement -> statement.expression?.resolveLocalInitializer() as? JSObjectLiteralExpression }
            .filter { it.findProperty(DYNAMIC_MODULE_DISCRIMINATOR) != null }
            .filter { moduleFile != null && it.containingFile.virtualFile == moduleFile }
            .filter { pointsToModule(it, module) }
            .distinct()
            .toList()
    }

    /** `module: X` of a `DynamicModule` literal must be this class, otherwise it belongs to some other module. */
    private fun pointsToModule(literal: JSObjectLiteralExpression, module: TypeScriptClass): Boolean {
        val reference = literal.findProperty(DYNAMIC_MODULE_DISCRIMINATOR)?.value as? JSReferenceExpression ?: return true
        val resolved = reference.resolveToClass() ?: return true
        return module.manager.areElementsEquivalent(resolved, module)
    }

    fun isModuleUsedAnywhere(
        targetModule: TypeScriptClass,
        allModules: List<TypeScriptClass>
    ): Boolean {
        return targetModule.name != null && (isRootModule(targetModule) || allModules.any { module ->
            if (module.manager.areElementsEquivalent(module, targetModule)) {
                return@any false
            }
            isModuleImported(module, targetModule)
        })
    }

    private fun classesWithDecorator(psiFile: PsiFile, decoratorName: String): List<TypeScriptClass> {
        val decoratorService = psiFile.project.service<NestJSDecoratorService>()
        return classesIn(psiFile).filter { decoratorService.findNestDecorator(it, decoratorName) != null }
    }

    /**
     * Classes of [psiFile] read from its stub tree, so the AST is not loaded just to look for decorated classes.
     * The AST is walked when the file has no stub tree (it is already loaded). Element type constants such as
     * `JSStubElementTypes.TYPESCRIPT_CLASS` are not used on purpose: they are not static fields in 2025.3+
     * (Plugin Verifier: NoSuchFieldError).
     */
    private fun classesIn(psiFile: PsiFile): List<TypeScriptClass> {
        val stubTree = (psiFile as? PsiFileWithStubSupport)?.stubTree
        val elements: Collection<PsiElement> = stubTree?.plainList?.map { it.psi }
            ?: PsiTreeUtil.findChildrenOfType(psiFile, TypeScriptClass::class.java)
        return elements.filterIsInstance<TypeScriptClass>()
    }

    private fun metadataOf(literal: JSObjectLiteralExpression): NestJsModuleMetadata = NestJsModuleMetadata(
        controllers = resolve(literal, NestJSModuleProperty.CONTROLLERS),
        providers = resolve(literal, NestJSModuleProperty.PROVIDERS),
        imports = resolve(literal, NestJSModuleProperty.IMPORTS),
        exports = resolve(literal, NestJSModuleProperty.EXPORTS),
    )

    private fun resolve(literal: JSObjectLiteralExpression, property: NestJSModuleProperty): Set<BeanRef> {
        val value = literal.findProperty(property.key)?.value ?: return emptySet()
        return literal.project.service<NestJSBeanService>().resolveArrayElements(value)
    }
}
