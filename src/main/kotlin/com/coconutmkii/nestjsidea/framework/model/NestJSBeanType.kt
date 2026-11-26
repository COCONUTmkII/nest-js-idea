package com.coconutmkii.nestjsidea.framework.model

enum class NestJSBeanType(
    val normalizedName: String,
    val registrationProperty: NestJSModuleProperty? = null,
) {
    MODULE("Module", NestJSModuleProperty.IMPORTS),
    CONTROLLER("Controller", NestJSModuleProperty.CONTROLLERS),
    INJECTABLE("Injectable", NestJSModuleProperty.PROVIDERS),
    GUARD("Guard"),
    PIPE("Pipe"),
    RESOLVER("Resolver"),
}
