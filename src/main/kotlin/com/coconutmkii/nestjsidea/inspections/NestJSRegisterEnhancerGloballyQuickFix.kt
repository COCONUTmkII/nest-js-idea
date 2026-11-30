package com.coconutmkii.nestjsidea.inspections

import com.coconutmkii.nestjsidea.framework.model.NestJSEnhancerType
import com.coconutmkii.nestjsidea.framework.model.NestJSRegistrationChoice
import com.coconutmkii.nestjsidea.services.NestJSEnhancerBindingService
import com.coconutmkii.nestjsidea.services.NestJSModuleRegistrationService
import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.psi.SmartPointerManager
import com.intellij.psi.SmartPsiElementPointer

class NestJSRegisterEnhancerGloballyQuickFix(
    beanPointer: SmartPsiElementPointer<TypeScriptClass>,
    beanName: String,
    private val type: NestJSEnhancerType,
) : NestJSTargetChooserQuickFix(beanPointer, beanName, FAMILY_KEY, ADD_KEY) {

    override fun resolveChoice(bean: TypeScriptClass): NestJSRegistrationChoice =
        bean.project.service<NestJSModuleRegistrationService>().resolveRootProviders(bean)

    override fun apply(project: Project, bean: TypeScriptClass, target: TypeScriptClass) {
        project.service<NestJSEnhancerBindingService>().registerGlobally(bean, target, type)
    }

    override fun label(project: Project, target: TypeScriptClass): String =
        project.service<NestJSModuleRegistrationService>().displayLabel(target)

    companion object {
        private const val FAMILY_KEY = "nestjs.quickfix.register.enhancer.globally"
        private const val ADD_KEY = "nestjs.quickfix.register.enhancer.in.module"

        fun create(bean: TypeScriptClass, type: NestJSEnhancerType): NestJSRegisterEnhancerGloballyQuickFix? {
            val beanName = bean.name ?: return null
            val pointer = SmartPointerManager.getInstance(bean.project).createSmartPsiElementPointer(bean)
            return NestJSRegisterEnhancerGloballyQuickFix(pointer, beanName, type)
        }
    }
}
