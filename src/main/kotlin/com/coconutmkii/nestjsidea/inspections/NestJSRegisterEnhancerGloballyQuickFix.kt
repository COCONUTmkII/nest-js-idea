package com.coconutmkii.nestjsidea.inspections

import com.coconutmkii.nestjsidea.NestJSBundle
import com.coconutmkii.nestjsidea.framework.model.NestJSEnhancerType
import com.coconutmkii.nestjsidea.services.NestJSEnhancerBindingService
import com.coconutmkii.nestjsidea.services.NestJSModuleRegistrationService
import com.coconutmkii.nestjsidea.util.previewTypeScriptClassPair
import com.intellij.codeInsight.intention.preview.IntentionPreviewInfo
import com.intellij.codeInspection.ProblemDescriptor
import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.psi.SmartPointerManager

class NestJSRegisterEnhancerGloballyQuickFix(
    beanPointer: com.intellij.psi.SmartPsiElementPointer<TypeScriptClass>,
    private val type: NestJSEnhancerType,
    targetPointer: com.intellij.psi.SmartPsiElementPointer<TypeScriptClass>?,
    beanName: String,
    targetName: String?,
) : NestJSTargetChooserQuickFix(beanPointer, targetPointer, beanName, targetName) {

    override fun getFamilyName(): String = NestJSBundle.message(FAMILY_KEY)

    override fun getName(): String =
        if (targetName != null) {
            NestJSBundle.message(ADD_KEY, beanName, targetName)
        } else {
            NestJSBundle.message(FAMILY_KEY)
        }

    override fun candidates(project: Project, bean: TypeScriptClass): List<TypeScriptClass> =
        project.service<NestJSModuleRegistrationService>().resolveRootProviders(bean).candidates

    override fun apply(project: Project, bean: TypeScriptClass, target: TypeScriptClass) {
        project.service<NestJSEnhancerBindingService>().registerGlobally(bean, target, type)
    }

    override fun label(project: Project, target: TypeScriptClass): String =
        project.service<NestJSModuleRegistrationService>().displayLabel(target)

    override fun generatePreview(project: Project, previewDescriptor: ProblemDescriptor): IntentionPreviewInfo {
        val (previewBean, previewModule) = previewTypeScriptClassPair(previewDescriptor.psiElement, targetName)
            ?: return IntentionPreviewInfo.EMPTY
        project.service<NestJSEnhancerBindingService>().registerGlobally(previewBean, previewModule, type)
        return IntentionPreviewInfo.DIFF
    }

    companion object {
        private const val FAMILY_KEY = "nestjs.quickfix.register.enhancer.globally"
        private const val ADD_KEY = "nestjs.quickfix.register.enhancer.in.module"

        fun create(bean: TypeScriptClass, type: NestJSEnhancerType): NestJSRegisterEnhancerGloballyQuickFix? {
            val choice = bean.project.service<NestJSModuleRegistrationService>().resolveRootProviders(bean)
            if (choice.candidates.isEmpty()) return null
            val beanName = bean.name ?: return null
            val preferred = choice.preferred
            val pointers = SmartPointerManager.getInstance(bean.project)
            return NestJSRegisterEnhancerGloballyQuickFix(
                beanPointer = pointers.createSmartPsiElementPointer(bean),
                type = type,
                targetPointer = preferred?.let { pointers.createSmartPsiElementPointer(it) },
                beanName = beanName,
                targetName = preferred?.name,
            )
        }
    }
}
