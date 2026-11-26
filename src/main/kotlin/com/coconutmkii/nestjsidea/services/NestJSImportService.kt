package com.coconutmkii.nestjsidea.services

import com.intellij.lang.ecmascript6.psi.ES6ImportDeclaration
import com.intellij.lang.ecmascript6.psi.ES6ImportSpecifier
import com.intellij.lang.javascript.psi.ecma6.TypeScriptClass
import com.intellij.lang.javascript.psi.ecmal4.JSAttributeList
import com.intellij.openapi.components.Service
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.text.StringUtil
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil

@Service(Service.Level.PROJECT)
class NestJSImportService(private val project: Project) {

    fun ensureImport(host: PsiFile, bean: TypeScriptClass): String? {
        val exportedName = bean.name ?: return null
        if (sameFile(host, bean.containingFile)) return exportedName
        existingLocalName(host, bean)?.let { return it }
        val specifier = moduleSpecifier(host, bean.containingFile) ?: return null
        return ensureNamedImport(host, exportedName, specifier)
    }

    fun ensureNamedImport(host: PsiFile, exportedName: String, specifier: String): String {
        existingNamedImport(host, exportedName, specifier)?.let { return it }
        appendToExistingImport(host, exportedName, specifier)?.let { return exportedName }
        insertNamedImport(host, exportedName, specifier)
        return exportedName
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
        return if (withoutExtension.startsWith(".")) withoutExtension else "./$withoutExtension"
    }

    private fun existingLocalName(file: PsiFile, bean: TypeScriptClass): String? =
        PsiTreeUtil.findChildrenOfType(file, ES6ImportSpecifier::class.java).firstNotNullOfOrNull { specifier ->
            if (!resolvesTo(specifier.resolve(), bean)) return@firstNotNullOfOrNull null
            specifier.alias?.name ?: specifier.declaredName ?: specifier.referenceName
        }

    private fun existingNamedImport(file: PsiFile, exportedName: String, specifier: String): String? {
        for (declaration in PsiTreeUtil.findChildrenOfType(file, ES6ImportDeclaration::class.java)) {
            if (fromClause(declaration) != specifier) continue
            for (importSpecifier in declaration.importSpecifiers) {
                if (importSpecifier.referenceName == exportedName || importSpecifier.declaredName == exportedName) {
                    return importSpecifier.alias?.name ?: importSpecifier.declaredName ?: importSpecifier.referenceName
                }
            }
        }
        return null
    }

    private fun appendToExistingImport(host: PsiFile, exportedName: String, specifier: String): String? {
        val declaration = PsiTreeUtil.findChildrenOfType(host, ES6ImportDeclaration::class.java)
            .lastOrNull { fromClause(it) == specifier && it.importSpecifiers.isNotEmpty() }
            ?: return null
        val lastSpecifier = declaration.importSpecifiers.lastOrNull() ?: return null
        val manager = PsiDocumentManager.getInstance(project)
        val document = manager.getDocument(host)
            ?: host.virtualFile?.let { FileDocumentManager.getInstance().getDocument(it) }
            ?: return null
        manager.doPostponedOperationsAndUnblockDocument(document)
        document.insertString(lastSpecifier.textRange.endOffset, ", $exportedName")
        manager.commitDocument(document)
        return exportedName
    }

    private fun insertNamedImport(host: PsiFile, exportedName: String, specifier: String) {
        val manager = PsiDocumentManager.getInstance(project)
        val document = manager.getDocument(host)
            ?: host.virtualFile?.let { FileDocumentManager.getInstance().getDocument(it) }
            ?: return
        manager.doPostponedOperationsAndUnblockDocument(document)
        val lastImport = PsiTreeUtil.findChildrenOfType(host, ES6ImportDeclaration::class.java)
            .maxByOrNull { it.textRange.endOffset }
        val line = "import { $exportedName } from '$specifier';"
        if (lastImport == null) {
            val suffix = if (document.text.startsWith("\n")) "" else "\n"
            document.insertString(0, line + suffix)
        } else {
            document.insertString(lastImport.textRange.endOffset, "\n$line")
        }
        manager.commitDocument(document)
    }

    private fun fromClause(declaration: ES6ImportDeclaration): String? =
        declaration.fromClause?.referenceText?.let { StringUtil.unquoteString(it) }

    private fun resolvesTo(resolved: PsiElement?, bean: TypeScriptClass): Boolean {
        val clazz = when (resolved) {
            is TypeScriptClass -> resolved
            else -> resolved?.let { PsiTreeUtil.getParentOfType(it, TypeScriptClass::class.java) }
        } ?: return false
        return bean.manager.areElementsEquivalent(clazz, bean)
    }
}
