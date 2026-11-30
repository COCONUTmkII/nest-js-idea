package com.coconutmkii.nestjsidea.util

import com.coconutmkii.nestjsidea.framework.file.NestJSFileTemplate
import com.intellij.execution.RunManager
import com.intellij.execution.RunnerAndConfigurationSettings
import com.intellij.javascript.JSRunConfigurationBuilder
import com.intellij.javascript.nodejs.CompletionModuleInfo
import com.intellij.javascript.nodejs.NodeModuleSearchUtil
import com.intellij.javascript.nodejs.PackageJsonData
import com.intellij.javascript.nodejs.packageJson.PackageJsonFileManager
import com.intellij.javascript.nodejs.util.NodePackage
import com.intellij.lang.javascript.JSStringUtil
import com.intellij.lang.javascript.buildTools.npm.PackageJsonUtil
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.module.ModuleManager
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ContentEntry
import com.intellij.openapi.util.Key
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiDirectory
import com.intellij.psi.util.CachedValue
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.intellij.util.text.SemVer
import org.jetbrains.annotations.NonNls

const val NESTJS_CLI_PACKAGE = "@nestjs/cli"
const val NESTJS_COMMON_PACKAGE = "@nestjs/common"
const val NESTJS_CORE_PACKAGE = "@nestjs/core"
private val NESTJS_JSON_NAMES = listOf("nest-cli.json", ".nest-cli.json")
private val NEST_JS_EXCLUDES = listOf("dist", "out", "tmp", "coverage", "build")
private val nestProjectCacheKey = Key.create<CachedValue<Boolean>>("nestjs.is.nest.project")

fun isNestJsonFile(fileName: String): Boolean = NESTJS_JSON_NAMES.contains(fileName)

fun nestFileName(typedName: String, kind: NestJSFileTemplate?): String {
    val cleanName = typedName.trim().replace("\\s+".toRegex(), "").removeSuffix(".ts")
    return if (kind == null) "$cleanName.ts"
    else "${toKebabCase(cleanName.removeSuffix(kind.classSuffix))}.${kind.fileSuffix}.ts"
}

fun ContentEntry.addDefaultNestExcludes(rootDir: VirtualFile) {
    for (name in NEST_JS_EXCLUDES) {
        val dir = rootDir.findChild(name)
        if (dir != null && dir.isDirectory) {
            this.addExcludeFolder(dir)
        }
    }
}

fun findPackageJsonFile(rootDir: VirtualFile?): VirtualFile? {
    if (rootDir == null || !rootDir.isValid) {
        return null
    }
    for (name in NESTJS_JSON_NAMES) {
        val cliJson = rootDir.findChild(name)
        if (cliJson != null) {
            return cliJson
        }
    }
    return null
}

fun createNestRunConfigurations(project: Project, baseDir: VirtualFile) {
    ApplicationManager.getApplication().executeOnPooledThread {
        DumbService.getInstance(project).runReadActionInSmartMode {
            if (project.isDisposed) {
                return@runReadActionInSmartMode
            }

            val packageJsonPath = getPackageJson(baseDir)
                ?: return@runReadActionInSmartMode

            val nameSuffix = if (ModuleManager.getInstance(project).modules.size > 1)
                " (" + baseDir.name + ")"
            else
                ""

            RunManager.getInstance(project).selectedConfiguration = createNpmConfiguration(
                project, packageJsonPath, "Nest CLI Server$nameSuffix"
            )
        }
    }
}

fun findNestJSCliFolder(project: Project, file: VirtualFile?): VirtualFile? {
    var current = file
    while (current != null) {
        if (current.isDirectory && findPackageJsonFile(current) != null) {
            return current
        }
        current = current.parent
    }
    @Suppress("DEPRECATION")
    return if (findPackageJsonFile(project.baseDir) != null) {
        project.baseDir
    }
    else null
}

fun getNestCliPackageVersion(cli: VirtualFile): SemVer? {
    val moduleInfo = findNestCliModuleInfo(cli) ?: return null

    return NodePackage(moduleInfo.virtualFile!!.path).version
}

fun isNestProject(directory: PsiDirectory): Boolean = isNestProject(directory.project)

/**
 * Called from [com.coconutmkii.nestjsidea.framework.file.NestJSFileIconProvider] for every file painted in the
 * project tree, so the answer is cached until any package.json in the project is added, removed or edited.
 */
fun isNestProject(project: Project): Boolean = CachedValuesManager.getManager(project).getCachedValue(
    project,
    nestProjectCacheKey,
    {
        val packageJsonManager = PackageJsonFileManager.getInstance(project)
        val packageJsonFiles = packageJsonManager.validPackageJsonFiles.ifEmpty { rootPackageJson(project) }

        CachedValueProvider.Result.create(
            packageJsonFiles.any { PackageJsonData.getOrCreate(it).isDependencyOfAnyType(NESTJS_CORE_PACKAGE) },
            packageJsonManager.modificationTracker
        )
    },
    false
)

// PackageJsonFileManager fills its file set from VFS events, which may not have arrived yet right after project open.
private fun rootPackageJson(project: Project): Set<VirtualFile> = project.basePath
    ?.let { LocalFileSystem.getInstance().findFileByPath(it) }
    ?.let { PackageJsonUtil.findChildPackageJsonFile(it) }
    ?.let { setOf(it) }
    .orEmpty()

/**
 * Major version of `@nestjs/core` declared by the closest `package.json` above [file] that depends on it, or `null`
 * when there is none or the range has no number in it (`latest`, a tag, a git url).
 */
fun nestCoreMajorVersion(file: VirtualFile?): Int? {
    var dir = file?.takeIf { it.isValid }?.let { if (it.isDirectory) it else it.parent }
    while (dir != null) {
        val packageJson = dir.findChild("package.json")
        if (packageJson != null && !packageJson.isDirectory) {
            val range = PackageJsonData.getOrCreate(packageJson).allDependencyEntries[NESTJS_CORE_PACKAGE]?.versionRange
            if (range != null) return FIRST_NUMBER.find(range)?.value?.toIntOrNull()
        }
        dir = dir.parent
    }
    return null
}

private val FIRST_NUMBER = Regex("\\d+")

fun getCliParamText(name: String, cliVersion: SemVer): String {
    val toKebabCase = cliVersion.isGreaterOrEqualThan(12, 0, 0)
    val paramText = if (toKebabCase)
        JSStringUtil.toKebabCase(name, true, true, false)
    else
        name
    return "$paramText"
}

private fun findNestCliModuleInfo(cli: VirtualFile?): CompletionModuleInfo? {
    val modules = ArrayList<CompletionModuleInfo>()
    NodeModuleSearchUtil.findModulesWithName(modules, NESTJS_CLI_PACKAGE, cli, null)
    val moduleInfo = modules.firstOrNull()
    return if (moduleInfo?.virtualFile != null) moduleInfo else null
}

private fun getPackageJson(baseDir: VirtualFile): String? {
    val pkg = PackageJsonUtil.findChildPackageJsonFile(baseDir)
    return pkg?.path
}

private fun createNpmConfiguration(
    project: Project,
    packageJsonPath: String,
    @NonNls label: String
): RunnerAndConfigurationSettings? {
    return createIfNoSimilar(
        project, label, null, packageJsonPath,
        mapOf("run-script" to "start")
    )
}

private fun createIfNoSimilar(
    project: Project,
    @NonNls label: String,
    baseDir: VirtualFile?,
    configPath: String?,
    options: Map<String, Any>
): RunnerAndConfigurationSettings? {
    return JSRunConfigurationBuilder.getForName("npm", project)?.let { builder ->
        builder.findSimilarRunConfiguration(baseDir, configPath, options)
            ?: builder.createRunConfiguration(label, baseDir, configPath, options)
    }
}

// Mirrors normalizeToKebabOrSnakeCase from @nestjs/schematics so generated names match `nest generate`.
private fun toKebabCase(input: String): String = input
    .replace(Regex("([a-z\\d])([A-Z])"), "$1-$2")
    .lowercase()
