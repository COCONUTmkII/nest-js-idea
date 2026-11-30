package com.coconutmkii.nestjsidea.services

import com.intellij.lang.ecmascript6.psi.ES6ImportDeclaration
import com.intellij.lang.ecmascript6.psi.ES6ImportSpecifier
import com.intellij.lang.javascript.formatter.JSCodeStyleSettings
import com.intellij.lang.javascript.psi.JSNamedElement
import com.intellij.lang.javascript.psi.JSVarStatement
import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass
import com.intellij.lang.javascript.psi.ecmal4.JSAttributeList
import com.intellij.openapi.components.Service
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.text.StringUtil
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiComment
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiWhiteSpace
import com.intellij.psi.util.PsiTreeUtil

/**
 * Adds and finds imports in TypeScript files.
 *
 * Quotes and the trailing semicolon follow the project's code style, a module specifier gets a `.js` suffix when the
 * closest `tsconfig.json` uses `node16` / `nodenext` module resolution. `tsconfig` `paths` are not taken into account:
 * specifiers are always relative.
 */
@Service(Service.Level.PROJECT)
class NestJSImportService(private val project: Project) {

    fun ensureImport(host: PsiFile, bean: TypeScriptClass): String? {
        val exportedName = bean.name ?: return null
        if (sameFile(host, bean.containingFile)) return exportedName
        existingLocalName(host, bean)?.let { return it }
        val specifier = moduleSpecifier(host, bean.containingFile) ?: return null
        return ensureNamedImport(host, exportedName, specifier)
    }

    /** Makes `exportedName` from [specifier] available in [host] and returns the name it is known by there. */
    fun ensureNamedImport(host: PsiFile, exportedName: String, specifier: String): String {
        existingNamedImport(host, exportedName, specifier)?.let { return it }
        val localName = uniqueLocalName(host, exportedName)
        val importedAs = if (localName == exportedName) exportedName else "$exportedName as $localName"
        if (appendToExistingImport(host, importedAs, specifier) == null) insertNamedImport(host, importedAs, specifier)
        return localName
    }

    fun isNamedExport(clazz: TypeScriptClass): Boolean {
        val list = clazz.attributeList ?: return false
        if (!list.hasModifier(JSAttributeList.ModifierType.EXPORT)) return false
        val exportKeyword = list.findModifierElement(JSAttributeList.ModifierType.EXPORT) ?: return false
        return PsiTreeUtil.skipWhitespacesAndCommentsForward(exportKeyword)?.text != "default"
    }

    fun canReference(from: PsiFile, bean: TypeScriptClass): Boolean =
        sameFile(from, bean.containingFile) || isNamedExport(bean)

    fun sameFile(left: PsiFile, right: PsiFile): Boolean {
        val leftFile = left.virtualFile
        val rightFile = right.virtualFile
        return leftFile != null && leftFile == rightFile
    }

    fun moduleSpecifier(from: PsiFile, to: PsiFile): String? {
        val fromDir = from.virtualFile?.parent ?: return null
        val toFile = to.virtualFile ?: return null
        val relative = VfsUtilCore.findRelativePath(fromDir, toFile, '/') ?: return null
        val withoutExtension = relative.removeSuffix(".ts").removeSuffix(".tsx").removeSuffix(".js")
        val specifier = if (withoutExtension.startsWith(".")) withoutExtension else "./$withoutExtension"
        return if (requiresExplicitJsExtension(fromDir)) "$specifier.js" else specifier
    }

    /** `node16` / `nodenext` resolution makes relative ESM imports spell out the extension of the emitted file. */
    private fun requiresExplicitJsExtension(directory: VirtualFile): Boolean {
        var dir: VirtualFile? = directory
        while (dir != null) {
            val tsconfig = dir.findChild("tsconfig.json")
            if (tsconfig != null && !tsconfig.isDirectory) {
                val text = runCatching { VfsUtilCore.loadText(tsconfig) }.getOrNull() ?: return false
                return MODULE_RESOLUTION.find(text)?.groupValues?.get(1)?.lowercase() in EXPLICIT_EXTENSION_RESOLUTIONS
            }
            dir = dir.parent
        }
        return false
    }

    /** A local name for `exportedName` that does not clash with anything already declared or imported in [file]. */
    private fun uniqueLocalName(file: PsiFile, exportedName: String): String {
        val taken = localNames(file)
        if (exportedName !in taken) return exportedName
        var index = 2
        while ("$exportedName$index" in taken) index++
        return "$exportedName$index"
    }

    private fun localNames(file: PsiFile): Set<String> {
        val names = mutableSetOf<String>()
        for (declaration in PsiTreeUtil.getChildrenOfTypeAsList(file, ES6ImportDeclaration::class.java)) {
            declaration.importedBindings.forEach { binding -> binding.name?.let(names::add) }
            declaration.importSpecifiers.forEach { specifier ->
                (specifier.alias?.name ?: specifier.declaredName ?: specifier.referenceName)?.let(names::add)
            }
        }
        PsiTreeUtil.getChildrenOfTypeAsList(file, JSNamedElement::class.java).forEach { element -> element.name?.let(names::add) }
        PsiTreeUtil.getChildrenOfTypeAsList(file, JSVarStatement::class.java).forEach { statement ->
            statement.variables.forEach { variable -> variable.name?.let(names::add) }
        }
        return names
    }

    private fun existingLocalName(file: PsiFile, bean: TypeScriptClass): String? =
        PsiTreeUtil.findChildrenOfType(file, ES6ImportSpecifier::class.java).firstNotNullOfOrNull { specifier ->
            if (!resolvesTo(specifier.resolve(), bean)) return@firstNotNullOfOrNull null
            specifier.alias?.name ?: specifier.declaredName ?: specifier.referenceName
        }

    private fun existingNamedImport(file: PsiFile, exportedName: String, specifier: String): String? {
        for (declaration in PsiTreeUtil.findChildrenOfType(file, ES6ImportDeclaration::class.java)) {
            if (!sameSpecifier(fromClause(declaration), specifier)) continue
            for (importSpecifier in declaration.importSpecifiers) {
                if (importSpecifier.referenceName == exportedName || importSpecifier.declaredName == exportedName) {
                    return importSpecifier.alias?.name ?: importSpecifier.declaredName ?: importSpecifier.referenceName
                }
            }
        }
        return null
    }

    private fun appendToExistingImport(host: PsiFile, importedAs: String, specifier: String): String? {
        val declaration = PsiTreeUtil.findChildrenOfType(host, ES6ImportDeclaration::class.java)
            .lastOrNull {
                sameSpecifier(fromClause(it), specifier) && it.importSpecifiers.isNotEmpty() && !isTypeOnly(it)
            }
            ?: return null
        val lastSpecifier = declaration.importSpecifiers.lastOrNull() ?: return null
        val manager = PsiDocumentManager.getInstance(project)
        val document = manager.getDocument(host)
            ?: host.virtualFile?.let { FileDocumentManager.getInstance().getDocument(it) }
            ?: return null
        manager.doPostponedOperationsAndUnblockDocument(document)
        document.insertString(lastSpecifier.textRange.endOffset, ", $importedAs")
        manager.commitDocument(document)
        return importedAs
    }

    private fun insertNamedImport(host: PsiFile, importedAs: String, specifier: String) {
        val manager = PsiDocumentManager.getInstance(project)
        val document = manager.getDocument(host)
            ?: host.virtualFile?.let { FileDocumentManager.getInstance().getDocument(it) }
            ?: return
        manager.doPostponedOperationsAndUnblockDocument(document)
        val lastImport = PsiTreeUtil.getChildrenOfTypeAsList(host, ES6ImportDeclaration::class.java)
            .maxByOrNull { it.textRange.endOffset }
        val line = "import { $importedAs } from ${quoted(host, specifier, lastImport)}${semicolon(host, lastImport)}"
        if (lastImport != null) {
            document.insertString(lastImport.textRange.endOffset, "\n$line")
        } else {
            val headerEnd = headerCommentEnd(host)
            if (headerEnd == 0) {
                document.insertString(0, line + "\n" + if (host.textLength > 0) "\n" else "")
            } else {
                document.insertString(headerEnd, "\n\n$line")
            }
        }
        manager.commitDocument(document)
    }

    /** Follows the quotes of the file's existing imports, the code style is used when there is none to copy. */
    private fun quoted(host: PsiFile, specifier: String, lastImport: ES6ImportDeclaration?): String {
        val quote = lastImport?.fromClause?.referenceText?.firstOrNull()?.takeIf { it == '\'' || it == '"' }
            ?: return JSCodeStyleSettings.wrapWithQuotes(host, specifier)
        return "$quote$specifier$quote"
    }

    private fun semicolon(host: PsiFile, lastImport: ES6ImportDeclaration?): String =
        if (lastImport != null) {
            if (lastImport.text.trimEnd().endsWith(";")) ";" else ""
        } else {
            JSCodeStyleSettings.getSemicolon(host)
        }

    /**
     * End offset of the license / header comments at the top of the file, i.e. comments followed by a blank line.
     * A comment directly above a declaration is its documentation and stays attached to it.
     */
    private fun headerCommentEnd(file: PsiFile): Int {
        var end = 0
        var child = file.firstChild
        while (child != null) {
            if (child !is PsiWhiteSpace) {
                if (child !is PsiComment) break
                val separator = child.nextSibling as? PsiWhiteSpace
                if (separator == null || separator.text.count { it == '\n' } < 2) break
                end = child.textRange.endOffset
            }
            child = child.nextSibling
        }
        return end
    }

    /** `import type { X } from '...'`: names added there could not be used as values (decorators, tokens). */
    private fun isTypeOnly(declaration: ES6ImportDeclaration): Boolean = TYPE_ONLY_IMPORT.containsMatchIn(declaration.text)

    private fun sameSpecifier(left: String?, right: String): Boolean =
        left != null && left.removeSuffix(".js") == right.removeSuffix(".js")

    private fun fromClause(declaration: ES6ImportDeclaration): String? =
        declaration.fromClause?.referenceText?.let { StringUtil.unquoteString(it) }

    private fun resolvesTo(resolved: PsiElement?, bean: TypeScriptClass): Boolean {
        val clazz = when (resolved) {
            is TypeScriptClass -> resolved
            else -> resolved?.let { PsiTreeUtil.getParentOfType(it, TypeScriptClass::class.java) }
        } ?: return false
        return bean.manager.areElementsEquivalent(clazz, bean)
    }

    private companion object {
        val MODULE_RESOLUTION = Regex(""""moduleResolution"\s*:\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
        val TYPE_ONLY_IMPORT = Regex("""^import\s+type(?:\s*[{*]|\s+(?!from\b)[\w$])""")
        val EXPLICIT_EXTENSION_RESOLUTIONS = setOf("node16", "nodenext")
    }
}
