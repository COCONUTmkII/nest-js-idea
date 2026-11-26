package com.coconutmkii.nestjsidea.util

import com.intellij.lang.javascript.psi.JSExpression
import com.intellij.lang.javascript.psi.JSReferenceExpression
import com.intellij.lang.javascript.psi.JSVariable
import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass
import com.intellij.lang.javascript.psi.util.JSUtils
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil

/**
 * The value an expression stands for in module metadata: parentheses are dropped and an unqualified reference
 * is followed to its variable's initializer, so `providers` in `const providers = [A]; ... { providers }` yields `[A]`.
 * Returns `null` for references that don't point to a variable (classes, imports, `config.providers`).
 *
 * Reading metadata and writing into it must agree on this, otherwise a quick fix can edit an array
 * the inspection never looks at.
 */
fun JSExpression.resolveLocalInitializer(): JSExpression? {
    val expr = JSUtils.unparenthesize(this) ?: return null
    if (expr !is JSReferenceExpression) return expr
    if (expr.qualifier != null) return null
    return (expr.resolve() as? JSVariable)?.initializer?.let(JSUtils::unparenthesize)
}

/** The enclosing [TypeScriptClass] for intention-preview PSI, or `null` when the caret is not on a class. */
fun previewTypeScriptClass(element: PsiElement): TypeScriptClass? =
    PsiTreeUtil.getParentOfType(element, TypeScriptClass::class.java)

/**
 * Bean under the caret plus a same-file class named [targetName].
 * Used by quick-fix previews that only work when the preferred target lives in the same file.
 */
fun previewTypeScriptClassPair(
    element: PsiElement,
    targetName: String?,
): Pair<TypeScriptClass, TypeScriptClass>? {
    if (targetName == null) return null
    val bean = previewTypeScriptClass(element) ?: return null
    val target = PsiTreeUtil.findChildrenOfType(bean.containingFile, TypeScriptClass::class.java)
        .firstOrNull { it.name == targetName }
        ?: return null
    return bean to target
}
