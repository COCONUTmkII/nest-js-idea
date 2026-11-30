package com.coconutmkii.nestjsidea.inspections

import com.coconutmkii.nestjsidea.NestJSBundle
import com.coconutmkii.nestjsidea.NestJSIcons.moduleIcon
import com.coconutmkii.nestjsidea.framework.model.NestJSRegistrationChoice
import com.coconutmkii.nestjsidea.util.previewTypeScriptClassPair
import com.intellij.codeInsight.FileModificationService
import com.intellij.codeInsight.hint.HintManager
import com.intellij.codeInsight.intention.preview.IntentionPreviewInfo
import com.intellij.codeInsight.navigation.PsiTargetNavigator
import com.intellij.codeInspection.LocalQuickFix
import com.intellij.codeInspection.ProblemDescriptor
import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.platform.backend.presentation.TargetPresentation
import com.intellij.psi.SmartPointerManager
import com.intellij.psi.SmartPsiElementPointer
import org.jetbrains.annotations.PropertyKey

/**
 * Quick fix that edits another class (usually a module) chosen from candidates.
 *
 * Nothing is searched while the inspection runs: the candidates and the preferred target are resolved on first use of
 * [getName] / [generatePreview] and again, fresh, in [applyFix]. When there is a preferred target it is used right away,
 * otherwise the user picks one from a popup.
 *
 * The fix modifies a file other than the one with the problem, so it does not run in the platform's write action.
 * It makes the files writable (VCS, read-only) and runs one command that undoes in all of them at once.
 */
abstract class NestJSTargetChooserQuickFix(
    protected val beanPointer: SmartPsiElementPointer<TypeScriptClass>,
    protected val beanName: String,
    @param:PropertyKey(resourceBundle = BUNDLE) private val familyKey: String,
    @param:PropertyKey(resourceBundle = BUNDLE) private val addKey: String,
) : LocalQuickFix {

    private val initialChoice: NestJSRegistrationChoice? by lazy { beanPointer.element?.let(::resolveChoice) }

    private val preferredName: String? get() = initialChoice?.preferred?.name

    override fun getFamilyName(): String = NestJSBundle.message(familyKey)

    override fun getName(): String =
        preferredName?.let { NestJSBundle.message(addKey, beanName, it) } ?: familyName

    override fun startInWriteAction(): Boolean = false

    override fun availableInBatchMode(): Boolean = initialChoice?.preferred != null

    override fun applyFix(project: Project, descriptor: ProblemDescriptor) {
        val bean = beanPointer.element ?: return
        val choice = resolveChoice(bean)
        val preferred = choice.preferred
        when {
            preferred != null -> applyTo(project, preferred)
            choice.candidates.isEmpty() -> showNoTargetHint(project)
            choice.candidates.size == 1 -> applyTo(project, choice.candidates.single())
            else -> showChooser(project, choice.candidates)
        }
    }

    override fun generatePreview(project: Project, previewDescriptor: ProblemDescriptor): IntentionPreviewInfo {
        val target = preferredName ?: return IntentionPreviewInfo.EMPTY
        val (previewBean, previewTarget) = previewTypeScriptClassPair(previewDescriptor.psiElement, target)
            ?: return IntentionPreviewInfo.Html(NestJSBundle.message(PREVIEW_OTHER_FILE_KEY, beanName, target))
        apply(project, previewBean, previewTarget)
        return IntentionPreviewInfo.DIFF
    }

    protected abstract fun resolveChoice(bean: TypeScriptClass): NestJSRegistrationChoice

    protected abstract fun apply(project: Project, bean: TypeScriptClass, target: TypeScriptClass)

    protected abstract fun label(project: Project, target: TypeScriptClass): String

    private fun applyTo(project: Project, target: TypeScriptClass) {
        val bean = beanPointer.element ?: return
        val beanFile = bean.containingFile
        val targetFile = target.containingFile
        if (!FileModificationService.getInstance().preparePsiElementsForWrite(beanFile, targetFile)) return

        val targetPointer = SmartPointerManager.getInstance(project).createSmartPsiElementPointer(target)
        WriteCommandAction.writeCommandAction(project, beanFile, targetFile)
            .withName(name)
            .withGlobalUndo()
            .run<RuntimeException> {
                val freshBean = beanPointer.element ?: return@run
                val freshTarget = targetPointer.element ?: return@run
                apply(project, freshBean, freshTarget)
            }
    }

    private fun showChooser(project: Project, candidates: List<TypeScriptClass>) {
        val popup = PsiTargetNavigator(candidates)
            .presentationProvider { element ->
                TargetPresentation.builder(label(project, element))
                    .icon(moduleIcon)
                    .presentation()
            }
            .createPopup(project, familyName) { chosen ->
                if (chosen.isValid) applyTo(project, chosen)
                true
            }
        val editor = FileEditorManager.getInstance(project).selectedTextEditor
        if (editor != null) popup.showInBestPositionFor(editor) else popup.showCenteredInCurrentWindow(project)
    }

    private fun showNoTargetHint(project: Project) {
        val editor = FileEditorManager.getInstance(project).selectedTextEditor ?: return
        HintManager.getInstance().showInformationHint(editor, NestJSBundle.message(NO_TARGET_KEY, beanName))
    }

    private companion object {
        const val BUNDLE = "messages.NestJSBundle"
        const val PREVIEW_OTHER_FILE_KEY = "nestjs.quickfix.preview.other.file"
        const val NO_TARGET_KEY = "nestjs.quickfix.no.target"
    }
}
