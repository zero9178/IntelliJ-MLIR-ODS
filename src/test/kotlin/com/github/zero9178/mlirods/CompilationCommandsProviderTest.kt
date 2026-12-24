package com.github.zero9178.mlirods

import com.github.zero9178.mlirods.model.*
import com.intellij.openapi.application.runReadActionBlocking
import com.intellij.openapi.components.service
import com.intellij.openapi.extensions.LoadingOrder
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.HeavyPlatformTestCase
import com.intellij.testFramework.PlatformTestUtil
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import java.io.File

/**
 * Tests which compilation commands the include paths of a TableGen file are obtained from.
 *
 * This uses a heavy project as commands contained in a file can only refer to files on disk.
 */
class CompilationCommandsProviderTest : HeavyPlatformTestCase() {

    private lateinit var directory: File
    private lateinit var root: VirtualFile

    override fun setUp() {
        super.setUp()
        directory = createTempDirectory()
        listOf("first", "second", "build").forEach { directory.resolve(it).mkdir() }
        val file = directory.resolve("root.td").apply { writeText("class Root;") }
        root = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(file)!!
        VfsUtil.markDirtyAndRefresh(false, true, true, root.parent)
        project.service<TableGenIncludeGraphService>()
    }

    private fun writeCommands(file: File, includes: String) = file.writeText(
        "--- !FileInfo:\n  filepath: \"${root.path}\"\n  includes: \"$includes\"\n"
    )

    private fun refresh(file: File) = VfsUtil.markDirtyAndRefresh(
        false, true, true, LocalFileSystem.getInstance().findFileByIoFile(file.parentFile)!!
    )

    private fun waitForIncludePaths(vararg names: String) {
        val expected = names.map { "${root.parent.path}/$it" }
        PlatformTestUtil.waitWithEventsDispatching({
            "expected include paths $expected but got ${includePaths()}"
        }, { includePaths() == expected }, 20)
    }

    private fun includePaths() = runReadActionBlocking {
        project.service<TableGenIncludeGraphService>().getContextOf(root)?.includePaths?.map { it.path }
    }.orEmpty()

    private fun useFile(path: String) {
        project.service<FileCompilationCommandsSettings>().path = path
        project.service<CompilationCommandsSettings>().providerId = "file"
    }

    private fun registerProvider(id: String, include: String, applicable: Flow<Boolean> = flowOf(true)) =
        getCompilationCommandsEP().point.registerExtension(object : TableGenCompilationCommandsProvider {
            override val id = id
            override val displayName = id
            override fun isApplicableFlow(project: Project) = applicable
            override fun getCompilationCommandsFlow(project: Project) = flowOf(
                CompilationCommandsState(mapOf(root to IncludePaths(listOf(root.parent.findChild(include)!!))))
            )
        }, LoadingOrder.FIRST, testRootDisposable)

    fun `test changes of the file are picked up`() {
        val file = directory.resolve("build/commands.yml")
        useFile(file.path)

        // The file is only created after having been selected.
        writeCommands(file, "${directory.path}/first")
        refresh(file)
        waitForIncludePaths("first")

        writeCommands(file, "${directory.path}/first;${directory.path}/second")
        refresh(file)
        waitForIncludePaths("first", "second")

        file.delete()
        refresh(file)
        waitForIncludePaths()
    }

    fun `test malformed file keeps previous commands`() {
        val file = directory.resolve("build/commands.yml")
        writeCommands(file, "${directory.path}/first")
        useFile(file.path)
        waitForIncludePaths("first")

        file.writeText("--- !FileInfo:\n  filepath: \"")
        refresh(file)
        PlatformTestUtil.waitForAllBackgroundActivityToCalmDown()
        waitForIncludePaths("first")
    }

    fun `test paths are relative to the file`() {
        val file = directory.resolve("commands.yml")
        file.writeText("--- !FileInfo:\n  filepath: \"root.td\"\n  includes: \"first;second\"\n")
        useFile(file.path)
        waitForIncludePaths("first", "second")
    }

    fun `test first applicable provider is used by default`() {
        val applicable = MutableStateFlow(false)
        // Providers are considered in the order they are registered in here.
        registerProvider("preferred", "second", applicable)
        registerProvider("fallback", "first")
        waitForIncludePaths("first")

        applicable.value = true
        waitForIncludePaths("second")

        applicable.value = false
        waitForIncludePaths("first")
    }

    fun `test selected provider takes precedence`() {
        registerProvider("unsuitable", "first", flowOf(false))
        registerProvider("applicable", "second")
        waitForIncludePaths("second")

        val settings = project.service<CompilationCommandsSettings>()
        settings.providerId = "unsuitable"
        waitForIncludePaths("first")

        // E.g. due to the plugin of the provider having been disabled.
        settings.providerId = "missing"
        waitForIncludePaths("second")
    }

    fun `test switching drops the commands of the previous provider`() {
        registerProvider("applicable", "first")
        waitForIncludePaths("first")

        useFile("")
        waitForIncludePaths()
    }
}
