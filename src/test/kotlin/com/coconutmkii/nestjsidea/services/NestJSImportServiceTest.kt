package com.coconutmkii.nestjsidea.services

import com.intellij.application.options.CodeStyle
import com.intellij.lang.javascript.formatter.JSCodeStyleSettings
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.components.service
import com.intellij.psi.PsiFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class NestJSImportServiceTest : BasePlatformTestCase() {

    fun `test import is added after a default import`() {
        val file = addFile("a.ts", "import Foo from './foo';\n\nexport class A {}\n")

        assertEquals("UsersService", ensure(file))

        assertEquals(
            "import Foo from './foo';\nimport { UsersService } from './users.service';\n\nexport class A {}\n",
            file.text,
        )
    }

    fun `test import is added after a namespace import`() {
        val file = addFile("a.ts", "import * as foo from './foo';\n\nexport class A {}\n")

        ensure(file)

        assertEquals(
            "import * as foo from './foo';\nimport { UsersService } from './users.service';\n\nexport class A {}\n",
            file.text,
        )
    }

    fun `test import goes below the license header`() {
        val file = addFile("a.ts", "/* Copyright */\n\nexport class A {}\n")

        ensure(file)

        assertEquals(
            "/* Copyright */\n\nimport { UsersService } from './users.service';\n\nexport class A {}\n",
            file.text,
        )
    }

    fun `test import goes above documentation of the first declaration`() {
        val file = addFile("a.ts", "/** Docs of A */\nexport class A {}\n")

        ensure(file)

        assertEquals(
            "import { UsersService } from './users.service';\n\n/** Docs of A */\nexport class A {}\n",
            file.text,
        )
    }

    fun `test clashing name is imported under an alias`() {
        val file = addFile("a.ts", "import { UsersService } from './other';\n\nexport class A {}\n")

        assertEquals("UsersService2", ensure(file))

        assertTrue(file.text, file.text.contains("import { UsersService as UsersService2 } from './users.service';"))
    }

    fun `test name declared in the file is not reused`() {
        val file = addFile("a.ts", "export class UsersService {}\n")

        assertEquals("UsersService2", ensure(file))
    }

    fun `test existing import of the same symbol is reused`() {
        val file = addFile("a.ts", "import { UsersService } from './users.service';\n")

        assertEquals("UsersService", ensure(file))

        assertEquals("import { UsersService } from './users.service';\n", file.text)
    }

    fun `test quotes and semicolons of existing imports are kept`() {
        val file = addFile("a.ts", "import Foo from \"./foo\"\n\nexport class A {}\n")

        ensure(file)

        assertTrue(file.text, file.text.contains("\nimport { UsersService } from \"./users.service\"\n"))
    }

    fun `test code style decides quotes and semicolons without imports`() {
        val file = addFile("a.ts", "export class A {}\n")
        ensure(file, useDoubleQuotes = true, useSemicolons = false)

        assertTrue(file.text, file.text.startsWith("import { UsersService } from \"./users.service\"\n"))
    }

    fun `test name is not appended to a type only import`() {
        val file = addFile("a.ts", "import type { UsersDto } from './users.service';\n\nexport class A {}\n")

        assertEquals("UsersService", ensure(file))

        assertEquals(
            "import type { UsersDto } from './users.service';\nimport { UsersService } from './users.service';\n\nexport class A {}\n",
            file.text,
        )
    }

    fun `test name is appended to a regular import of the same module`() {
        val file = addFile("a.ts", "import { UsersDto } from './users.service';\n\nexport class A {}\n")

        ensure(file)

        assertEquals("import { UsersDto, UsersService } from './users.service';\n\nexport class A {}\n", file.text)
    }

    fun `test default import named type is not a type only import`() {
        val file = addFile("a.ts", "import type, { UsersDto } from './users.service';\n\nexport class A {}\n")

        ensure(file)

        assertEquals(
            "import type, { UsersDto, UsersService } from './users.service';\n\nexport class A {}\n",
            file.text,
        )
    }

    fun `test node next resolution adds js extension`() {
        myFixture.addFileToProject("tsconfig.json", """{ "compilerOptions": { "moduleResolution": "NodeNext" } }""")
        val host = addFile("a.ts", "export class A {}\n")
        val target = addFile("users.service.ts", "export class UsersService {}\n")

        assertEquals("./users.service.js", project.service<NestJSImportService>().moduleSpecifier(host, target))
    }

    fun `test relative specifier has no extension by default`() {
        val host = addFile("a.ts", "export class A {}\n")
        val target = addFile("users.service.ts", "export class UsersService {}\n")

        assertEquals("./users.service", project.service<NestJSImportService>().moduleSpecifier(host, target))
    }

    private fun addFile(name: String, text: String): PsiFile = myFixture.addFileToProject(name, text)

    /** [useDoubleQuotes] and [useSemicolons] only matter for files without imports to copy the style from. */
    private fun ensure(host: PsiFile, useDoubleQuotes: Boolean = false, useSemicolons: Boolean = true): String {
        var result = ""
        CodeStyle.doWithTemporarySettings(project, CodeStyle.getSettings(project)) { _ ->
            val settings = JSCodeStyleSettings.getSettings(host)
            settings.USE_DOUBLE_QUOTES = useDoubleQuotes
            settings.FORCE_QUOTE_STYlE = true
            settings.USE_SEMICOLON_AFTER_STATEMENT = useSemicolons
            settings.FORCE_SEMICOLON_STYLE = true
            WriteCommandAction.runWriteCommandAction(project) {
                result = project.service<NestJSImportService>().ensureNamedImport(host, "UsersService", "./users.service")
            }
        }
        return result
    }
}
