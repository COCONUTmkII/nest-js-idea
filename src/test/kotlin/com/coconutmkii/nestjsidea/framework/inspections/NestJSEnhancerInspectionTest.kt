package com.coconutmkii.nestjsidea.framework.inspections

import com.coconutmkii.nestjsidea.inspections.NestJSEnhancerMissingInjectableInspection
import com.coconutmkii.nestjsidea.inspections.NestJSExceptionFilterIsNotUsedInspection
import com.coconutmkii.nestjsidea.inspections.NestJSGuardIsNotUsedInspection
import com.coconutmkii.nestjsidea.inspections.NestJSInjectableIsNotProvidedInspection
import com.coconutmkii.nestjsidea.inspections.NestJSInterceptorIsNotUsedInspection
import com.coconutmkii.nestjsidea.inspections.NestJSMiddlewareIsNotUsedInspection
import com.coconutmkii.nestjsidea.inspections.NestJSPipeIsNotUsedInspection

class NestJSEnhancerInspectionTest : NestJSInspectionsTestBase() {
    override fun setUp() {
        super.setUp()
        enable(
            arrayOf(
                NestJSGuardIsNotUsedInspection(),
                NestJSPipeIsNotUsedInspection(),
                NestJSInterceptorIsNotUsedInspection(),
                NestJSExceptionFilterIsNotUsedInspection(),
                NestJSMiddlewareIsNotUsedInspection(),
                NestJSEnhancerMissingInjectableInspection(),
                NestJSInjectableIsNotProvidedInspection(),
            )
        )
    }

    fun testUnboundGuardIsReported() = checkFile("inspections/enhancer/unboundGuard.ts")

    fun testUnboundPipeWithGenericsIsReported() = checkFile("inspections/enhancer/unboundPipe.ts")

    fun testUnboundInterceptorIsReported() = checkFile("inspections/enhancer/unboundInterceptor.ts")

    fun testCatchFilterIsReported() = checkFile("inspections/enhancer/unboundCatchFilter.ts")

    fun testUnboundMiddlewareIsReported() = checkFile("inspections/enhancer/unboundMiddleware.ts")

    fun testAuthGuardSubclassIsReported() = checkFile("inspections/enhancer/authGuard.ts")

    fun testBoundUseGuardsIsSilent() = checkDirectory("inspections/enhancer/boundGuard", "jwt.guard.ts")

    fun testBoundParamPipeIsSilent() = checkDirectory("inspections/enhancer/boundParamPipe", "parse.pipe.ts")

    fun testBoundAppInterceptorIsSilent() = checkDirectory("inspections/enhancer/boundAppInterceptor", "logging.interceptor.ts")

    fun testBoundGlobalFilterIsSilent() = checkDirectory("inspections/enhancer/boundGlobalFilter", "http.filter.ts")

    fun testBoundMiddlewareIsSilent() = checkDirectory("inspections/enhancer/boundMiddleware", "logger.middleware.ts")

    fun testBoundAppGuardWithUseValueIsSilent() = checkDirectory("inspections/enhancer/boundAppGuardUseValue", "jwt.guard.ts")

    fun testPlainApplyCallIsNotABinding() = checkFile("inspections/enhancer/plainApplyIsNotBinding.ts")

    fun testGuardSubclassViaExtendsIsSilent() = checkDirectory("inspections/enhancer/extendsGuard", "base.guard.ts")

    fun testInjectableDoesNotReportGuard() = checkFile("inspections/enhancer/noConflictGuard.ts")

    fun testInjectableStillReportsService() = checkFile("inspections/enhancer/serviceStillReported.ts")

    fun testInjectedServiceIsStillReportedWhenNotProvided() =
        checkFile("inspections/enhancer/injectedServiceStillReported.ts")

    fun testInjectedGuardIsStillReportedWhenNotApplied() =
        checkFile("inspections/enhancer/injectedGuardStillReported.ts")

    fun testInjectableStillReportsPassportStrategy() = checkFile("inspections/enhancer/passportStillReported.ts")

    fun testMissingInjectableIsReported() = checkFile("inspections/enhancer/missingInjectable.ts")

    fun testCatchFilterDoesNotNeedInjectable() = checkFile("inspections/enhancer/catchHasDecorator.ts")
}
