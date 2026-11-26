package com.coconutmkii.nestjsidea.inspections

import com.coconutmkii.nestjsidea.NestJSBundle
import com.coconutmkii.nestjsidea.services.NestJSEnhancerBindingService
import com.coconutmkii.nestjsidea.services.NestJSModuleRegistrationService
import com.coconutmkii.nestjsidea.util.previewTypeScriptClassPair
import com.intellij.codeInsight.intention.preview.IntentionPreviewInfo
import com.intellij.codeInspection.ProblemDescriptor
import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.psi.SmartPointerManager
import com.intellij.psi.SmartPsiElementPointer

class NestJSApplyMiddlewareQuickFix(
    beanPointer: SmartPsiElementPointer<TypeScriptClass>,
    targetPointer: SmartPsiElementPointer<TypeScriptClass>?,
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
        project.service<NestJSEnhancerBindingService>().resolveMiddlewareModules(bean).candidates

    override fun apply(project: Project, bean: TypeScriptClass, target: TypeScriptClass) {
        project.service<NestJSEnhancerBindingService>().applyMiddleware(bean, target)
    }

    override fun label(project: Project, target: TypeScriptClass): String =
        project.service<NestJSModuleRegistrationService>().displayLabel(target)

    override fun generatePreview(project: Project, previewDescriptor: ProblemDescriptor): IntentionPreviewInfo {
        val (previewBean, previewModule) = previewTypeScriptClassPair(previewDescriptor.psiElement, targetName)
            ?: return IntentionPreviewInfo.EMPTY
        project.service<NestJSEnhancerBindingService>().applyMiddleware(previewBean, previewModule)
        return IntentionPreviewInfo.DIFF
    }

    companion object {
        private const val FAMILY_KEY = "nestjs.quickfix.apply.middleware"
        private const val ADD_KEY = "nestjs.quickfix.apply.middleware.to"

        fun create(bean: TypeScriptClass): NestJSApplyMiddlewareQuickFix? {
            val choice = bean.project.service<NestJSEnhancerBindingService>().resolveMiddlewareModules(bean)
            if (choice.candidates.isEmpty()) return null
            val beanName = bean.name ?: return null
            val preferred = choice.preferred
            val pointers = SmartPointerManager.getInstance(bean.project)
            return NestJSApplyMiddlewareQuickFix(
                beanPointer = pointers.createSmartPsiElementPointer(bean),
                targetPointer = preferred?.let { pointers.createSmartPsiElementPointer(it) },
                beanName = beanName,
                targetName = preferred?.name,
            )
        }
    }
}
