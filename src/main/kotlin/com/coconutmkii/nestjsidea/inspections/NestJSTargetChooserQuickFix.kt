package com.coconutmkii.nestjsidea.inspections

import com.coconutmkii.nestjsidea.NestJSIcons.moduleIcon
import com.intellij.codeInsight.navigation.PsiTargetNavigator
import com.intellij.codeInspection.LocalQuickFix
import com.intellij.codeInspection.ProblemDescriptor
import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.platform.backend.presentation.TargetPresentation
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.SmartPsiElementPointer

abstract class NestJSTargetChooserQuickFix(
    protected val beanPointer: SmartPsiElementPointer<TypeScriptClass>,
    protected val targetPointer: SmartPsiElementPointer<TypeScriptClass>?,
    protected val beanName: String,
    protected val targetName: String?,
) : LocalQuickFix {

    override fun startInWriteAction(): Boolean = targetPointer != null

    override fun availableInBatchMode(): Boolean = targetPointer != null

    override fun getElementToMakeWritable(currentFile: PsiFile): PsiElement =
        targetPointer?.element?.containingFile ?: currentFile

    override fun applyFix(project: Project, descriptor: ProblemDescriptor) {
        val target = targetPointer?.element
        if (target != null) {
            val bean = beanPointer.element ?: return
            apply(project, bean, target)
            return
        }
        val bean = beanPointer.element ?: return
        val candidates = candidates(project, bean)
        when (candidates.size) {
            0 -> return
            1 -> WriteCommandAction.runWriteCommandAction(project) {
                val freshBean = beanPointer.element ?: return@runWriteCommandAction
                apply(project, freshBean, candidates.single())
            }
            else -> showChooser(project, candidates)
        }
    }

    protected abstract fun candidates(project: Project, bean: TypeScriptClass): List<TypeScriptClass>

    protected abstract fun apply(project: Project, bean: TypeScriptClass, target: TypeScriptClass)

    protected abstract fun label(project: Project, target: TypeScriptClass): String

    private fun showChooser(project: Project, candidates: List<TypeScriptClass>) {
        val popup = PsiTargetNavigator(candidates)
            .presentationProvider { element ->
                TargetPresentation.builder(label(project, element))
                    .icon(moduleIcon)
                    .presentation()
            }
            .createPopup(project, familyName) { chosen ->
                if (!chosen.isValid) return@createPopup true
                WriteCommandAction.runWriteCommandAction(project) {
                    val freshBean = beanPointer.element ?: return@runWriteCommandAction
                    if (!chosen.isValid) return@runWriteCommandAction
                    apply(project, freshBean, chosen)
                }
                true
            }
        val editor = FileEditorManager.getInstance(project).selectedTextEditor
        if (editor != null) popup.showInBestPositionFor(editor) else popup.showCenteredInCurrentWindow(project)
    }
}
