package com.coconutmkii.nestjsidea.services

import com.coconutmkii.nestjsidea.framework.model.NestJSBeanType
import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Key
import com.intellij.psi.util.CachedValue
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.intellij.psi.util.PsiModificationTracker

@Service(Service.Level.PROJECT)
class NestJSControllerService(private val project: Project) {

    private val controllersCacheKey =
        Key.create<CachedValue<List<TypeScriptClass>>>("nestjs.controllers.cache")

    fun isControllerUsedAnywhere(
        controller: TypeScriptClass,
        allModules: List<TypeScriptClass>
    ): Boolean {
        val targetName = controller.name ?: return false
        val moduleService = project.service<NestJSModuleService>()

        return allModules.any { module ->
            targetName in moduleService.buildModuleMetadata(module).controllers
        }
    }

    fun findAllNestControllers(): List<TypeScriptClass> = CachedValuesManager
        .getManager(project)
        .getCachedValue(
            project,
            controllersCacheKey,
            {
                CachedValueProvider.Result.create(
                    project.service<NestJSModuleService>()
                        .findClassesWithDecorator(project, NestJSBeanType.CONTROLLER.normalizedName),
                    PsiModificationTracker.MODIFICATION_COUNT
                )
            },
            false
        )
}
