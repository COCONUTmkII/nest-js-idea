package com.coconutmkii.nestjsidea.framework.model

import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass

data class NestJSRegistrationChoice(
    val candidates: List<TypeScriptClass>,
    val preferred: TypeScriptClass?,
)
