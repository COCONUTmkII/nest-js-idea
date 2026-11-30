package com.coconutmkii.nestjsidea.index

import com.intellij.lang.javascript.psi.JSCallExpression
import com.intellij.lang.javascript.psi.JSReferenceExpression
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.indexing.DataIndexer
import com.intellij.util.indexing.FileBasedIndex
import com.intellij.util.indexing.FileContent
import com.intellij.util.indexing.ID
import com.intellij.util.indexing.ScalarIndexExtension
import com.intellij.util.io.EnumeratorStringDescriptor
import com.intellij.util.io.KeyDescriptor

/**
 * Indexes the names of classes passed as the root module to a Nest bootstrap call:
 * `NestFactory.create|createMicroservice|createApplicationContext(X)` and `CommandFactory.run|runWithoutClosing(X)`.
 *
 * Not recognised: a non-identifier argument (`NestFactory.create(await bootstrapModule())`) and
 * `Test.createTestingModule({ imports: [AppModule] })`, which does not bootstrap an application.
 * The index key is only a name-based prefilter, [rootModuleReferences] is used to confirm which class it is.
 */
class NestJSRootModuleIndex : ScalarIndexExtension<String>() {
    override fun getName(): ID<String, Void> = KEY

    override fun getInputFilter(): FileBasedIndex.InputFilter = typescriptInputFilter()

    override fun dependsOnFileContent(): Boolean = true

    override fun getIndexer(): DataIndexer<String, Void, FileContent> = DataIndexer { content ->
        val text = content.contentAsText
        if (FACTORIES.keys.none { text.contains(it) }) return@DataIndexer emptyMap()

        val result = mutableMapOf<String, Void?>()
        rootModuleReferences(content.psiFile).forEach { reference -> reference.referenceName?.let { result[it] = null } }
        result
    }

    override fun getKeyDescriptor(): KeyDescriptor<String> = EnumeratorStringDescriptor.INSTANCE

    override fun getVersion(): Int = 2

    companion object {
        private val FACTORIES = mapOf(
            "NestFactory" to setOf("create", "createMicroservice", "createApplicationContext"),
            "CommandFactory" to setOf("run", "runWithoutClosing"),
        )
        val KEY: ID<String, Void> = ID.create("nestjs.root.module.index")

        /** References passed as the first argument to a bootstrap call in [file]. */
        fun rootModuleReferences(file: PsiFile): List<JSReferenceExpression> =
            PsiTreeUtil.findChildrenOfType(file, JSCallExpression::class.java).mapNotNull { call ->
                val method = call.methodExpression as? JSReferenceExpression ?: return@mapNotNull null
                val methods = FACTORIES[method.qualifier?.text] ?: return@mapNotNull null
                if (method.referenceName !in methods) return@mapNotNull null
                call.arguments.firstOrNull() as? JSReferenceExpression
            }
    }
}
