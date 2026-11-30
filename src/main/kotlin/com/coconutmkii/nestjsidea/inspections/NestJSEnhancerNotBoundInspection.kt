package com.coconutmkii.nestjsidea.inspections

import com.coconutmkii.nestjsidea.NestJSBundle
import com.coconutmkii.nestjsidea.framework.model.NestJSEnhancerType
import com.coconutmkii.nestjsidea.services.NestJSEnhancerService
import com.coconutmkii.nestjsidea.util.isNestProject
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.LocalQuickFix
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.lang.javascript.psi.JSElementVisitor
import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass
import com.intellij.openapi.components.service
import com.intellij.psi.PsiElementVisitor

abstract class NestJSEnhancerNotBoundInspection(
    private val enhancerType: NestJSEnhancerType,
) : LocalInspectionTool() {

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if (!isNestProject(holder.project)) return JSElementVisitor()
        val enhancerService = holder.project.service<NestJSEnhancerService>()

        return object : JSElementVisitor() {
            override fun visitTypeScriptClass(clazz: TypeScriptClass) {
                val name = clazz.nameIdentifier ?: return
                if (enhancerService.kindOf(clazz) != enhancerType) return
                if (enhancerService.isBound(clazz)) return

                val message = NestJSBundle.message(enhancerType.messageKey)
                val fixes = fixesFor(clazz, enhancerType)
                if (fixes.isEmpty()) {
                    holder.registerProblem(name, message)
                } else {
                    holder.registerProblem(name, message, *fixes.toTypedArray())
                }
            }
        }
    }

    private fun fixesFor(clazz: TypeScriptClass, type: NestJSEnhancerType): List<LocalQuickFix> {
        val fixes = mutableListOf<LocalQuickFix>()
        if (type == NestJSEnhancerType.MIDDLEWARE) {
            NestJSApplyMiddlewareQuickFix.create(clazz)?.let(fixes::add)
        } else {
            NestJSRegisterEnhancerGloballyQuickFix.create(clazz, type)?.let(fixes::add)
            NestJSApplyEnhancerToControllerQuickFix.create(clazz, type)?.let(fixes::add)
        }
        return fixes
    }
}

class NestJSGuardIsNotUsedInspection : NestJSEnhancerNotBoundInspection(NestJSEnhancerType.GUARD)

class NestJSPipeIsNotUsedInspection : NestJSEnhancerNotBoundInspection(NestJSEnhancerType.PIPE)

class NestJSInterceptorIsNotUsedInspection : NestJSEnhancerNotBoundInspection(NestJSEnhancerType.INTERCEPTOR)

class NestJSExceptionFilterIsNotUsedInspection : NestJSEnhancerNotBoundInspection(NestJSEnhancerType.FILTER)

class NestJSMiddlewareIsNotUsedInspection : NestJSEnhancerNotBoundInspection(NestJSEnhancerType.MIDDLEWARE)
