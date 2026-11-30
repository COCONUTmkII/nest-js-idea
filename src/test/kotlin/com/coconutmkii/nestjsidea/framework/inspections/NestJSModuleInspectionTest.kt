package com.coconutmkii.nestjsidea.framework.inspections

import com.coconutmkii.nestjsidea.inspections.NestJSModuleIsNotProvidedInspection

class NestJSModuleInspectionTest : NestJSInspectionsTestBase() {
    override fun setUp() {
        super.setUp()
        enable(arrayOf(NestJSModuleIsNotProvidedInspection()))
    }

    fun `test plain import is not reported`() {
        checkDirectory(
            "inspections/module/plainImport",
            "config.module.ts"
        )
    }

    // The same module but with forRoot()
    fun `test for root import is not reported`() {
        checkDirectory(
            "inspections/module/forRoot",
            "config.module.ts"
        )
    }

    // Module imported inside static forRoot(): DynamicModule
    fun `test dynamic module import is not reported`() {
        checkDirectory(
            "inspections/module/dynamicImport",
            "database.module.ts"
        )
    }

    fun `test same named module in another application is not root`() {
        checkDirectory(
            "inspections/module/sameNameRoot",
            "b/app.module.ts"
        )
    }

    fun `test bootstrapped module is root`() {
        checkDirectory(
            "inspections/module/sameNameRoot",
            "a/app.module.ts"
        )
    }
}
