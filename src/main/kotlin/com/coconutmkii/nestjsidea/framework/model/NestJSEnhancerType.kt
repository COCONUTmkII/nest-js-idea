package com.coconutmkii.nestjsidea.framework.model

enum class NestJSEnhancerType(
    val interfaceName: String?,
    val bindingDecorator: String?,
    val globalMethod: String?,
    val appToken: String?,
    val messageKey: String,
) {
    GUARD(
        interfaceName = "CanActivate",
        bindingDecorator = "UseGuards",
        globalMethod = "useGlobalGuards",
        appToken = "APP_GUARD",
        messageKey = "nestjs.inspection.guard.is.not.used",
    ),
    PIPE(
        interfaceName = "PipeTransform",
        bindingDecorator = "UsePipes",
        globalMethod = "useGlobalPipes",
        appToken = "APP_PIPE",
        messageKey = "nestjs.inspection.pipe.is.not.used",
    ),
    INTERCEPTOR(
        interfaceName = "NestInterceptor",
        bindingDecorator = "UseInterceptors",
        globalMethod = "useGlobalInterceptors",
        appToken = "APP_INTERCEPTOR",
        messageKey = "nestjs.inspection.interceptor.is.not.used",
    ),
    FILTER(
        interfaceName = "ExceptionFilter",
        bindingDecorator = "UseFilters",
        globalMethod = "useGlobalFilters",
        appToken = "APP_FILTER",
        messageKey = "nestjs.inspection.filter.is.not.used",
    ),
    MIDDLEWARE(
        interfaceName = "NestMiddleware",
        bindingDecorator = null,
        globalMethod = null,
        appToken = null,
        messageKey = "nestjs.inspection.middleware.is.not.used",
    ),
    ;

    companion object {
        const val CATCH_DECORATOR = "Catch"
        const val AUTH_GUARD = "AuthGuard"
        const val APPLY_METHOD = "apply"

        val BINDING_CALLS: Set<String> = entries.mapNotNull { it.bindingDecorator }.toSet() +
            entries.mapNotNull { it.globalMethod }.toSet() +
            setOf(APPLY_METHOD)

        val APP_TOKENS: Set<String> = entries.mapNotNull { it.appToken }.toSet()

        fun byInterfaceName(name: String): NestJSEnhancerType? =
            entries.firstOrNull { it.interfaceName == name }
    }
}
