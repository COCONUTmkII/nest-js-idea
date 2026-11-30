package com.coconutmkii.nestjsidea.framework.model

import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass

/**
 * A class mentioned in module metadata. [name] is the declared name of the class (not the local alias it was
 * imported under) and [fileUrl] the file declaring it. [fileUrl] is `null` when the reference could not be resolved,
 * in which case matching falls back to the name alone.
 */
data class BeanRef(val name: String, val fileUrl: String?) {
    fun matches(clazz: TypeScriptClass): Boolean {
        return name == clazz.name && (fileUrl == null || fileUrl == clazz.containingFile.virtualFile?.url)
    }
}

fun Set<BeanRef>.containsBean(clazz: TypeScriptClass): Boolean = any { it.matches(clazz) }

data class NestJsModuleMetadata(
    val controllers: Set<BeanRef>,
    val providers: Set<BeanRef>,
    val exports: Set<BeanRef>,
    val imports: Set<BeanRef>,
) {
    fun merge(
        other: NestJsModuleMetadata
    ): NestJsModuleMetadata {

        return NestJsModuleMetadata(
            controllers = controllers + other.controllers,
            providers = providers + other.providers,
            imports = imports + other.imports,
            exports = exports + other.exports
        )
    }

    companion object {
        val EMPTY = NestJsModuleMetadata(
            controllers = emptySet(),
            providers = emptySet(),
            exports = emptySet(),
            imports = emptySet(),
        )
    }
}

const val DYNAMIC_MODULE_DISCRIMINATOR = "module"

const val FORWARD_REF_FUNCTION = "forwardRef"

enum class NestJSModuleProperty(val key: String) {
    IMPORTS("imports"),
    CONTROLLERS("controllers"),
    EXPORTS("exports"),
    PROVIDERS("providers"),
}

enum class NestJSProviderProperty(val key: String) {
    PROVIDE("provide"),
    USE_CLASS("useClass"),
    USE_EXISTING("useExisting"),
}
