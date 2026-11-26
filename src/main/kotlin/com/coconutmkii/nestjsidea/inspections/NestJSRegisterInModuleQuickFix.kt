package com.coconutmkii.nestjsidea.inspections

import com.coconutmkii.nestjsidea.NestJSBundle
import com.coconutmkii.nestjsidea.NestJSIcons.moduleIcon
import com.coconutmkii.nestjsidea.framework.model.NestJSModuleProperty
import com.coconutmkii.nestjsidea.services.NestJSModuleRegistrationService
import com.intellij.codeInsight.intention.preview.IntentionPreviewInfo
import com.intellij.codeInsight.navigation.PsiTargetNavigator
import com.intellij.codeInspection.LocalQuickFix
import com.intellij.codeInspection.ProblemDescriptor
import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.components.service
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.platform.backend.presentation.TargetPresentation
import com.intellij.psi.SmartPointerManager
import com.intellij.psi.SmartPsiElementPointer
import com.intellij.psi.util.PsiTreeUtil

class NestJSRegisterInModuleQuickFix(
    private val beanPointer: SmartPsiElementPointer<TypeScriptClass>,
    private val property: NestJSModuleProperty,
    private val targetPointer: SmartPsiElementPointer<TypeScriptClass>?,
    private val beanName: String,
    private val targetName: String?,
) : LocalQuickFix {

    override fun getFamilyName(): String = NestJSBundle.message(FAMILY_KEY)

    override fun getName(): String =
        if (targetName != null) {
            NestJSBundle.message(ADD_KEY, beanName, targetName)
        } else {
            NestJSBundle.message(FAMILY_KEY)
        }

    override fun startInWriteAction(): Boolean = targetPointer != null

    override fun availableInBatchMode(): Boolean = targetPointer != null

    override fun applyFix(project: Project, descriptor: ProblemDescriptor) {
        val registrationService = project.service<NestJSModuleRegistrationService>()
        val target = targetPointer?.element
        if (target != null) {
            val bean = beanPointer.element ?: return
            registrationService.register(bean, target, property)
            return
        }
        val bean = beanPointer.element ?: return
        val candidates = registrationService.resolve(bean, property).candidates
        when (candidates.size) {
            0 -> return
            1 -> WriteCommandAction.runWriteCommandAction(project) {
                val freshBean = beanPointer.element ?: return@runWriteCommandAction
                registrationService.register(freshBean, candidates.single(), property)
            }
            else -> showChooser(project, candidates)
        }
    }

    override fun generatePreview(project: Project, previewDescriptor: ProblemDescriptor): IntentionPreviewInfo {
        val moduleName = targetName ?: return IntentionPreviewInfo.EMPTY
        val previewBean = PsiTreeUtil.getParentOfType(previewDescriptor.psiElement, TypeScriptClass::class.java)
            ?: return IntentionPreviewInfo.EMPTY
        val previewModule = PsiTreeUtil.findChildrenOfType(previewBean.containingFile, TypeScriptClass::class.java)
            .firstOrNull { it.name == moduleName }
            ?: return IntentionPreviewInfo.EMPTY
        project.service<NestJSModuleRegistrationService>().register(previewBean, previewModule, property)
        return IntentionPreviewInfo.DIFF
    }

    private fun showChooser(project: Project, candidates: List<TypeScriptClass>) {
        val registrationService = project.service<NestJSModuleRegistrationService>()
        val popup = PsiTargetNavigator(candidates)
            .presentationProvider { element ->
                TargetPresentation.builder(registrationService.displayLabel(element))
                    .icon(moduleIcon)
                    .presentation()
            }
            .createPopup(project, NestJSBundle.message(FAMILY_KEY)) { chosen ->
                if (!chosen.isValid) return@createPopup true
                WriteCommandAction.runWriteCommandAction(project) {
                    val freshBean = beanPointer.element ?: return@runWriteCommandAction
                    if (!chosen.isValid) return@runWriteCommandAction
                    registrationService.register(freshBean, chosen, property)
                }
                true
            }
        val editor = FileEditorManager.getInstance(project).selectedTextEditor
        if (editor != null) popup.showInBestPositionFor(editor) else popup.showCenteredInCurrentWindow(project)
    }

    companion object {
        private const val FAMILY_KEY = "nestjs.quickfix.register.in.module"
        private const val ADD_KEY = "nestjs.quickfix.add.to.module"

        fun create(bean: TypeScriptClass, property: NestJSModuleProperty): NestJSRegisterInModuleQuickFix? {
            val choice = bean.project.service<NestJSModuleRegistrationService>().resolve(bean, property)
            if (choice.candidates.isEmpty()) return null
            val beanName = bean.name ?: return null
            val preferred = choice.preferred
            val pointers = SmartPointerManager.getInstance(bean.project)
            return NestJSRegisterInModuleQuickFix(
                beanPointer = pointers.createSmartPsiElementPointer(bean),
                property = property,
                targetPointer = preferred?.let { pointers.createSmartPsiElementPointer(it) },
                beanName = beanName,
                targetName = preferred?.name,
            )
        }
    }
}
