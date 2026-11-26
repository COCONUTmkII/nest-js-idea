package com.coconutmkii.nestjsidea.framework.inspections

import com.coconutmkii.nestjsidea.NestJSBundle
import com.coconutmkii.nestjsidea.inspections.NestJSEnhancerMissingInjectableInspection
import com.coconutmkii.nestjsidea.inspections.NestJSExceptionFilterIsNotUsedInspection
import com.coconutmkii.nestjsidea.inspections.NestJSGuardIsNotUsedInspection
import com.coconutmkii.nestjsidea.inspections.NestJSInterceptorIsNotUsedInspection
import com.coconutmkii.nestjsidea.inspections.NestJSMiddlewareIsNotUsedInspection
import com.coconutmkii.nestjsidea.inspections.NestJSPipeIsNotUsedInspection
import com.intellij.psi.PsiManager
import java.io.File

class NestJSEnhancerQuickFixTest : NestJSInspectionsTestBase() {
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
            )
        )
    }

    fun testRegisterGuardGlobally() {
        configureProjectFile("inspections/enhancer/quickfix/globalGuard", "jwt.guard.ts", "JwtAuthGuard")
        launch(NestJSBundle.message("nestjs.quickfix.register.enhancer.in.module", "JwtAuthGuard", "AppModule"))
        assertProjectFileEquals("app.module.ts", "inspections/enhancer/quickfix/globalGuard-after/app.module.ts")
        assertNotReported("JwtAuthGuard")
    }

    fun testApplyGuardToController() {
        myFixture.configureByFile("inspections/enhancer/quickfix/applyGuard.ts")
        launch(NestJSBundle.message("nestjs.quickfix.apply.enhancer.to", "AuthGuard", "UsersController"))
        assertEquals(
            File(testDataPath, "inspections/enhancer/quickfix/applyGuard.after.ts").readText().trim(),
            myFixture.file.text.trim(),
        )
        assertNotReported("AuthGuard")
    }

    fun testAppendGuardToExistingUseGuards() {
        myFixture.configureByFile("inspections/enhancer/quickfix/appendGuard.ts")
        launch(NestJSBundle.message("nestjs.quickfix.apply.enhancer.to", "RolesGuard", "UsersController"))
        myFixture.checkResultByFile("inspections/enhancer/quickfix/appendGuard.after.ts")
        assertNotReported("RolesGuard")
    }

    fun testApplyMiddlewareToExistingConfigure() {
        myFixture.configureByFile("inspections/enhancer/quickfix/middlewareExisting.ts")
        launch(NestJSBundle.message("nestjs.quickfix.apply.middleware.to", "LoggerMiddleware", "AppModule"))
        assertEquals(
            File(testDataPath, "inspections/enhancer/quickfix/middlewareExisting.after.ts").readText().trim(),
            myFixture.file.text.trim(),
        )
        assertNotReported("LoggerMiddleware")
    }

    fun testApplyMiddlewareCreatesConfigure() {
        myFixture.configureByFile("inspections/enhancer/quickfix/middlewareCreate.ts")
        launch(NestJSBundle.message("nestjs.quickfix.apply.middleware.to", "LoggerMiddleware", "AppModule"))
        assertEquals(
            File(testDataPath, "inspections/enhancer/quickfix/middlewareCreate.after.ts").readText().trim(),
            myFixture.file.text.trim(),
        )
        assertNotReported("LoggerMiddleware")
    }

    fun testAddInjectable() {
        myFixture.configureByFile("inspections/enhancer/quickfix/addInjectable.ts")
        launch(NestJSBundle.message("nestjs.quickfix.add.injectable"))
        assertEquals(
            File(testDataPath, "inspections/enhancer/quickfix/addInjectable.after.ts").readText().trim(),
            myFixture.file.text.trim(),
        )
    }

    private fun launch(name: String) {
        myFixture.launchAction(myFixture.findSingleIntention(name))
    }

    private fun assertNotReported(bean: String) {
        val messages = setOf(
            NestJSBundle.message("nestjs.inspection.guard.is.not.used"),
            NestJSBundle.message("nestjs.inspection.pipe.is.not.used"),
            NestJSBundle.message("nestjs.inspection.interceptor.is.not.used"),
            NestJSBundle.message("nestjs.inspection.filter.is.not.used"),
            NestJSBundle.message("nestjs.inspection.middleware.is.not.used"),
            NestJSBundle.message("nestjs.inspection.enhancer.missing.injectable"),
        )
        val reported = myFixture.doHighlighting().filter { it.description in messages && it.text == bean }
        assertEmpty("$bean is still reported after the fix", reported)
    }

    private fun configureProjectFile(directory: String, entry: String, caretOn: String) {
        myFixture.copyDirectoryToProject(directory, "")
        val psi = myFixture.configureFromTempProjectFile(entry)
        val offset = psi.text.indexOf(caretOn)
        assertTrue("Missing '$caretOn' in $entry", offset >= 0)
        myFixture.editor.caretModel.moveToOffset(offset + caretOn.length / 2)
    }

    private fun assertProjectFileEquals(projectRelative: String, expectedRelative: String) {
        val file = myFixture.findFileInTempDir(projectRelative)
        val psi = PsiManager.getInstance(project).findFile(file)
        assertNotNull(psi)
        val expected = File(testDataPath, expectedRelative).readText()
        assertEquals(expected.trim(), psi!!.text.trim())
    }
}
