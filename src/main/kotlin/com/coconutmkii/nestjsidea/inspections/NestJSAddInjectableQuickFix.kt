package com.coconutmkii.nestjsidea.inspections

import com.coconutmkii.nestjsidea.NestJSBundle
import com.coconutmkii.nestjsidea.services.NestJSEnhancerBindingService
import com.coconutmkii.nestjsidea.util.previewTypeScriptClass
import com.intellij.codeInsight.intention.preview.IntentionPreviewInfo
import com.intellij.codeInspection.LocalQuickFix
import com.intellij.codeInspection.ProblemDescriptor
import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.SmartPointerManager
import com.intellij.psi.SmartPsiElementPointer

class NestJSAddInjectableQuickFix(
    private val beanPointer: SmartPsiElementPointer<TypeScriptClass>,
) : LocalQuickFix {

    override fun getFamilyName(): String = NestJSBundle.message(FAMILY_KEY)

    override fun getName(): String = NestJSBundle.message(FAMILY_KEY)

    override fun getElementToMakeWritable(currentFile: PsiFile): PsiElement =
        beanPointer.element?.containingFile ?: currentFile

    override fun applyFix(project: Project, descriptor: ProblemDescriptor) {
        val bean = beanPointer.element ?: return
        project.service<NestJSEnhancerBindingService>().addInjectableDecorator(bean)
    }

    override fun generatePreview(project: Project, previewDescriptor: ProblemDescriptor): IntentionPreviewInfo {
        val previewBean = previewTypeScriptClass(previewDescriptor.psiElement)
            ?: return IntentionPreviewInfo.EMPTY
        project.service<NestJSEnhancerBindingService>().addInjectableDecorator(previewBean)
        return IntentionPreviewInfo.DIFF
    }

    companion object {
        private const val FAMILY_KEY = "nestjs.quickfix.add.injectable"

        fun create(bean: TypeScriptClass): NestJSAddInjectableQuickFix =
            NestJSAddInjectableQuickFix(
                SmartPointerManager.getInstance(bean.project).createSmartPsiElementPointer(bean),
            )
    }
}
