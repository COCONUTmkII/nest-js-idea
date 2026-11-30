package com.coconutmkii.nestjsidea.inspections

import com.coconutmkii.nestjsidea.framework.model.NestJSRegistrationChoice
import com.coconutmkii.nestjsidea.services.NestJSEnhancerBindingService
import com.coconutmkii.nestjsidea.services.NestJSModuleRegistrationService
import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.psi.SmartPointerManager
import com.intellij.psi.SmartPsiElementPointer

class NestJSApplyMiddlewareQuickFix(
    beanPointer: SmartPsiElementPointer<TypeScriptClass>,
    beanName: String,
) : NestJSTargetChooserQuickFix(beanPointer, beanName, FAMILY_KEY, ADD_KEY) {

    override fun resolveChoice(bean: TypeScriptClass): NestJSRegistrationChoice =
        bean.project.service<NestJSEnhancerBindingService>().resolveMiddlewareModules(bean)

    override fun apply(project: Project, bean: TypeScriptClass, target: TypeScriptClass) {
        project.service<NestJSEnhancerBindingService>().applyMiddleware(bean, target)
    }

    override fun label(project: Project, target: TypeScriptClass): String =
        project.service<NestJSModuleRegistrationService>().displayLabel(target)

    companion object {
        private const val FAMILY_KEY = "nestjs.quickfix.apply.middleware"
        private const val ADD_KEY = "nestjs.quickfix.apply.middleware.to"

        fun create(bean: TypeScriptClass): NestJSApplyMiddlewareQuickFix? {
            val beanName = bean.name ?: return null
            val pointer = SmartPointerManager.getInstance(bean.project).createSmartPsiElementPointer(bean)
            return NestJSApplyMiddlewareQuickFix(pointer, beanName)
        }
    }
}
