package com.coconutmkii.nestjsidea.inspections

import com.coconutmkii.nestjsidea.NestJSBundle
import com.coconutmkii.nestjsidea.services.NestJSEnhancerService
import com.coconutmkii.nestjsidea.util.isNestProject
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.lang.javascript.psi.JSElementVisitor
import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass
import com.intellij.openapi.components.service
import com.intellij.psi.PsiElementVisitor

class NestJSEnhancerMissingInjectableInspection : LocalInspectionTool() {

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if (!isNestProject(holder.project)) return JSElementVisitor()
        val enhancerService = holder.project.service<NestJSEnhancerService>()

        return object : JSElementVisitor() {
            override fun visitTypeScriptClass(clazz: TypeScriptClass) {
                val name = clazz.nameIdentifier ?: return
                if (enhancerService.kindOf(clazz) == null) return
                if (!enhancerService.hasConstructorDependencies(clazz)) return
                if (enhancerService.hasInjectableDecorator(clazz)) return
                if (enhancerService.hasCatchDecorator(clazz)) return

                val message = NestJSBundle.message("nestjs.inspection.enhancer.missing.injectable")
                val fix = NestJSAddInjectableQuickFix.create(clazz)
                holder.registerProblem(name, message, fix)
            }
        }
    }
}
