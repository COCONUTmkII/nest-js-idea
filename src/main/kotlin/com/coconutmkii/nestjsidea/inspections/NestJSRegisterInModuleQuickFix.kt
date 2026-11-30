package com.coconutmkii.nestjsidea.inspections

import com.coconutmkii.nestjsidea.framework.model.NestJSModuleProperty
import com.coconutmkii.nestjsidea.framework.model.NestJSRegistrationChoice
import com.coconutmkii.nestjsidea.services.NestJSModuleRegistrationService
import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.psi.SmartPointerManager
import com.intellij.psi.SmartPsiElementPointer

class NestJSRegisterInModuleQuickFix(
    beanPointer: SmartPsiElementPointer<TypeScriptClass>,
    beanName: String,
    private val property: NestJSModuleProperty,
) : NestJSTargetChooserQuickFix(beanPointer, beanName, FAMILY_KEY, ADD_KEY) {

    override fun resolveChoice(bean: TypeScriptClass): NestJSRegistrationChoice =
        bean.project.service<NestJSModuleRegistrationService>().resolve(bean, property)

    override fun apply(project: Project, bean: TypeScriptClass, target: TypeScriptClass) {
        project.service<NestJSModuleRegistrationService>().register(bean, target, property)
    }

    override fun label(project: Project, target: TypeScriptClass): String =
        project.service<NestJSModuleRegistrationService>().displayLabel(target)

    companion object {
        private const val FAMILY_KEY = "nestjs.quickfix.register.in.module"
        private const val ADD_KEY = "nestjs.quickfix.add.to.module"

        fun create(bean: TypeScriptClass, property: NestJSModuleProperty): NestJSRegisterInModuleQuickFix? {
            val beanName = bean.name ?: return null
            val pointer = SmartPointerManager.getInstance(bean.project).createSmartPsiElementPointer(bean)
            return NestJSRegisterInModuleQuickFix(pointer, beanName, property)
        }
    }
}
