package com.coconutmkii.nestjsidea.marker

import com.coconutmkii.nestjsidea.framework.model.NestJSBeanType

class NestJSControllerLineMarker : NestJSBeanLineMarker(
    NestJSBeanType.CONTROLLER,
    "nestjs.marker.controller.navigate.to.modules",
    "nestjs.marker.controller.name",
)

class NestJSInjectableLineMarker : NestJSBeanLineMarker(
    NestJSBeanType.INJECTABLE,
    "nestjs.marker.injectable.navigate.to.modules",
    "nestjs.marker.injectable.name",
)

class NestJSModuleLineMarker : NestJSBeanLineMarker(
    NestJSBeanType.MODULE,
    "nestjs.marker.module.navigate.to.modules",
    "nestjs.marker.module.name",
)
