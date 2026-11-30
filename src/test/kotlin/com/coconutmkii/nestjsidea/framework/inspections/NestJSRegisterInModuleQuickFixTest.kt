package com.coconutmkii.nestjsidea.framework.inspections

import com.coconutmkii.nestjsidea.NestJSBundle
import com.coconutmkii.nestjsidea.inspections.NestJSControllerIsNotProvidedInspection
import com.coconutmkii.nestjsidea.inspections.NestJSInjectableIsNotProvidedInspection
import com.coconutmkii.nestjsidea.inspections.NestJSModuleIsNotProvidedInspection
import com.intellij.openapi.command.undo.UndoManager
import com.intellij.openapi.fileEditor.impl.text.TextEditorProvider
import com.intellij.openapi.ui.TestDialog
import com.intellij.openapi.ui.TestDialogManager
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiManager
import java.io.File

class NestJSRegisterInModuleQuickFixTest : NestJSInspectionsTestBase() {
    override fun setUp() {
        super.setUp()
        enable(
            arrayOf(
                NestJSControllerIsNotProvidedInspection(),
                NestJSInjectableIsNotProvidedInspection(),
                NestJSModuleIsNotProvidedInspection(),
            )
        )
    }

    fun testAddsControllerInSameFile() {
        myFixture.configureByFile("inspections/quickfix/sameFile.ts")
        launch(addTo("MyController", "AppModule"))
        myFixture.checkResultByFile("inspections/quickfix/sameFile.after.ts")
        assertNotReported("MyController")
    }

    fun testAddsInjectableInSameFile() {
        myFixture.configureByFile("inspections/quickfix/sameFileService.ts")
        launch(addTo("MyService", "AppModule"))
        myFixture.checkResultByFile("inspections/quickfix/sameFileService.after.ts")
        assertNotReported("MyService")
    }

    fun testAddsControllerToSiblingModule() {
        configureProjectFile("inspections/quickfix/sibling", "my.controller.ts", "MyController")
        launch(addTo("MyController", "UsersModule"))
        assertProjectFileEquals("users.module.ts", "inspections/quickfix/sibling-after/users.module.ts")
    }

    fun testImportsModuleIntoRoot() {
        configureProjectFile("inspections/quickfix/root", "feature/feature.module.ts", "FeatureModule")
        launch(addTo("FeatureModule", "AppModule"))
        assertProjectFileEquals("app.module.ts", "inspections/quickfix/root-after/app.module.ts")
    }

    fun testNothingIsWrittenWhenArrayIsCall() {
        myFixture.configureByFile("inspections/quickfix/unwritable.ts")
        val before = myFixture.file.text
        launch(NestJSBundle.message("nestjs.quickfix.register.in.module"))
        assertEquals(before, myFixture.file.text)
    }

    fun testStaticDecoratorWinsOverDynamicModule() {
        myFixture.configureByFile("inspections/quickfix/dynamicControllers.ts")
        launch(addTo("TestController", "SessionModule"))
        myFixture.checkResultByFile("inspections/quickfix/dynamicControllers.after.ts")
        assertNotReported("TestController")
    }

    fun testAddsProviderToDynamicVariableWhenDecoratorIsUnwritable() {
        myFixture.configureByFile("inspections/quickfix/dynamicProviders.ts")
        launch(addTo("ExtraService", "SessionModule"))
        myFixture.checkResultByFile("inspections/quickfix/dynamicProviders.after.ts")
        assertNotReported("ExtraService")
    }

    fun testAddsControllerToDynamicModuleReturnedThroughVariableWhenDecoratorIsUnwritable() {
        myFixture.configureByFile("inspections/quickfix/dynamicReturnVariable.ts")
        launch(addTo("TestController", "SessionModule"))
        myFixture.checkResultByFile("inspections/quickfix/dynamicReturnVariable.after.ts")
        assertNotReported("TestController")
    }

    fun testEmptyModuleDecoratorGetsMetadataInsteadOfDynamicReturn() {
        myFixture.configureByFile("inspections/quickfix/dynamicForFeature.ts")
        launch(addTo("TestController", "SessionModule"))
        myFixture.checkResultByFile("inspections/quickfix/dynamicForFeature.after.ts")
        assertNotReported("TestController")
    }

    fun testFallsBackToDecoratorWhenDynamicHasNoProperty() {
        myFixture.configureByFile("inspections/quickfix/dynamicFallback.ts")
        launch(addTo("TestController", "SessionModule"))
        myFixture.checkResultByFile("inspections/quickfix/dynamicFallback.after.ts")
        assertNotReported("TestController")
    }

    fun testAddsToDynamicArrayWhenDecoratorIsUnwritable() {
        myFixture.configureByFile("inspections/quickfix/dynamicUnwritable.ts")
        launch(addTo("TestController", "TestModule"))
        myFixture.checkResultByFile("inspections/quickfix/dynamicUnwritable.after.ts")
        assertNotReported("TestController")
    }

    fun testSharedArrayFromAnotherFileIsNeverWritten() {
        configureProjectFile("inspections/quickfix/sharedArray", "my.controller.ts", "MyController")
        val shared = myFixture.findFileInTempDir("shared.ts")
        val module = myFixture.findFileInTempDir("a.module.ts")
        val sharedBefore = PsiManager.getInstance(project).findFile(shared)!!.text
        val moduleBefore = PsiManager.getInstance(project).findFile(module)!!.text

        launch(NestJSBundle.message("nestjs.quickfix.register.in.module"))

        assertEquals(sharedBefore, PsiManager.getInstance(project).findFile(shared)!!.text)
        assertEquals(moduleBefore, PsiManager.getInstance(project).findFile(module)!!.text)
    }

    fun testUndoRevertsTheModuleFile() {
        configureProjectFile("inspections/quickfix/sibling", "my.controller.ts", "MyController")
        val module = PsiManager.getInstance(project).findFile(myFixture.findFileInTempDir("users.module.ts"))!!
        val before = module.text

        launch(addTo("MyController", "UsersModule"))
        assertFalse(before == module.text)

        val undoManager = UndoManager.getInstance(project)
        val editor = TextEditorProvider.getInstance().getTextEditor(myFixture.editor)
        assertTrue(undoManager.isUndoAvailable(editor))
        // A command touching several files is a global action, the platform confirms it before undoing.
        val previousDialog = TestDialogManager.setTestDialog(TestDialog.OK)
        try {
            undoManager.undo(editor)
        } finally {
            TestDialogManager.setTestDialog(previousDialog)
        }

        PsiDocumentManager.getInstance(project).commitAllDocuments()
        assertEquals(before, module.text)
    }

    fun testChooserWhenSeveralModules() {
        configureProjectFile("inspections/quickfix/ambiguous", "c/my.controller.ts", "MyController")
        assertEquals(listOf(NestJSBundle.message("nestjs.quickfix.register.in.module")), nestFixNames())
    }

    private fun launch(name: String) {
        myFixture.launchAction(myFixture.findSingleIntention(name))
    }

    private fun assertNotReported(bean: String) {
        val messages = setOf(
            NestJSBundle.message("nestjs.inspection.controller.is.not.provided"),
            NestJSBundle.message("nestjs.inspection.injectable.is.not.used"),
            NestJSBundle.message("nestjs.inspection.module.is.not.used"),
        )
        val reported = myFixture.doHighlighting().filter { it.description in messages && it.text == bean }
        assertEmpty("$bean is still reported after the fix", reported)
    }

    private fun addTo(bean: String, module: String): String =
        NestJSBundle.message("nestjs.quickfix.add.to.module", bean, module)

    private fun nestFixNames(): List<String> {
        val family = NestJSBundle.message("nestjs.quickfix.register.in.module")
        return myFixture.availableIntentions
            .filter { it.familyName == family }
            .map { it.text }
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
