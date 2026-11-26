package com.coconutmkii.nestjsidea.services

import com.coconutmkii.nestjsidea.framework.model.DYNAMIC_MODULE_DISCRIMINATOR
import com.coconutmkii.nestjsidea.framework.model.NestJSBeanType
import com.coconutmkii.nestjsidea.framework.model.NestJSModuleProperty
import com.coconutmkii.nestjsidea.framework.model.NestJsModuleMetadata
import com.coconutmkii.nestjsidea.index.NestJSDecoratorIndex
import com.coconutmkii.nestjsidea.index.NestJSRootModuleIndex
import com.coconutmkii.nestjsidea.util.resolveLocalInitializer
import com.intellij.lang.javascript.psi.JSObjectLiteralExpression
import com.intellij.lang.javascript.psi.JSReturnStatement
import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass
import com.intellij.lang.javascript.psi.ecma6.TypeScriptFunction
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Key
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.util.CachedValue
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.intellij.psi.util.PsiModificationTracker
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.indexing.FileBasedIndex

@Service(Service.Level.PROJECT)
class NestJSModuleService {

    private val modulesCacheKey =
        Key.create<CachedValue<List<TypeScriptClass>>>(
            "nestjs.modules.cache"
        )

    fun isRootModule(
        module: TypeScriptClass
    ): Boolean {
        val name = module.name ?: return false

        return FileBasedIndex.getInstance()
            .getContainingFiles(
                NestJSRootModuleIndex.KEY,
                name,
                GlobalSearchScope.projectScope(module.project)
            )
            .isNotEmpty()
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
                    findAllNestModulesInternal(project),
                    PsiModificationTracker.MODIFICATION_COUNT
                )
            },
            false
        )

    fun isModuleImported(
        module: TypeScriptClass,
        targetModuleName: String
    ): Boolean = buildModuleMetadata(module).imports.contains(targetModuleName)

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
    fun dynamicMetadataLiterals(module: TypeScriptClass): List<JSObjectLiteralExpression> {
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
            .distinct()
            .toList()
    }

    fun isModuleUsedAnywhere(
        targetModule: TypeScriptClass,
        allModules: List<TypeScriptClass>
    ): Boolean {
        val targetName = targetModule.name ?: return false

        return isRootModule(targetModule) || allModules.any { module ->

            // don't self-check
            if (module.manager.areElementsEquivalent(module, targetModule)) {
                return@any false
            }

            isModuleImported(
                module,
                targetName
            )
        }
    }


    private fun findAllNestModulesInternal(
        project: Project
    ): List<TypeScriptClass> {
        val scope = GlobalSearchScope.projectScope(project)
        val psiManager = PsiManager.getInstance(project)

        val files = FileBasedIndex.getInstance()
            .getContainingFiles(NestJSDecoratorIndex.KEY, NestJSBeanType.MODULE.normalizedName, scope)

        return files.flatMap { vf ->
            val psiFile = psiManager.findFile(vf) ?: return@flatMap emptyList()
            nestModulesIn(psiFile)
        }
    }

    private fun nestModulesIn(psiFile: PsiFile): List<TypeScriptClass> =
        CachedValuesManager.getCachedValue(psiFile) {
            val decoratorService = psiFile.project.service<NestJSDecoratorService>()
            CachedValueProvider.Result.create(
                PsiTreeUtil.findChildrenOfType(psiFile, TypeScriptClass::class.java)
                    .filter { decoratorService.findNestDecorator(it, NestJSBeanType.MODULE.normalizedName) != null },
                psiFile
            )
        }

    private fun metadataOf(literal: JSObjectLiteralExpression): NestJsModuleMetadata = NestJsModuleMetadata(
        controllers = resolve(literal, NestJSModuleProperty.CONTROLLERS),
        providers = resolve(literal, NestJSModuleProperty.PROVIDERS),
        imports = resolve(literal, NestJSModuleProperty.IMPORTS),
        exports = resolve(literal, NestJSModuleProperty.EXPORTS),
    )

    private fun resolve(literal: JSObjectLiteralExpression, property: NestJSModuleProperty): Set<String> {
        val value = literal.findProperty(property.key)?.value ?: return emptySet()
        return literal.project.service<NestJSBeanService>().resolveArrayElements(value)
    }
}
