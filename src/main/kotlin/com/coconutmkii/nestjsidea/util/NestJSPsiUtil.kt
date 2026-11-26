package com.coconutmkii.nestjsidea.util

import com.intellij.lang.javascript.psi.JSExpression
import com.intellij.lang.javascript.psi.JSReferenceExpression
import com.intellij.lang.javascript.psi.JSVariable
import com.intellij.lang.javascript.psi.util.JSUtils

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
