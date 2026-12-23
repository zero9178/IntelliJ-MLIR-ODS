package com.github.zero9178.mlirods.clion

import com.github.zero9178.mlirods.awaitOffEdt
import com.github.zero9178.mlirods.model.CompilationCommandsSettings
import com.github.zero9178.mlirods.model.FileCompilationCommandsSettings
import com.github.zero9178.mlirods.model.TableGenIncludeGraphService
import com.intellij.execution.ExecutionTargetManager
import com.intellij.openapi.application.runReadActionBlocking
import com.intellij.openapi.components.service
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.HeavyPlatformTestCase
import com.intellij.testFramework.PlatformTestUtil
import com.jetbrains.cidr.cpp.cmake.workspace.CMakeWorkspace
import com.jetbrains.cidr.cpp.compdb.CompDBUtil
import com.jetbrains.cidr.cpp.execution.CMakeBuildProfileExecutionTarget
import java.io.File

/**
 * Tests that TableGen files are given the include paths of the compilation commands of the build system a project uses.
 */
class BuildSystemCompilationCommandsTest : HeavyPlatformTestCase() {

    private lateinit var directory: File
    private lateinit var root: VirtualFile

    override fun setUp() {
        super.setUp()
        directory = createTempDirectory()
        listOf("first", "second").forEach { directory.resolve(it).mkdir() }
        directory.resolve("root.td").writeText("class Root;")
        root = find("root.td")
        project.service<TableGenIncludeGraphService>()
    }

    private fun find(name: String) =
        LocalFileSystem.getInstance().refreshAndFindFileByIoFile(directory.resolve(name))!!

    private fun commands(include: String) =
        "--- !FileInfo:\n  filepath: \"${root.path}\"\n  includes: \"${directory.path}/$include\"\n"

    private fun includePaths() = runReadActionBlocking {
        project.service<TableGenIncludeGraphService>().getContextOf(root)?.includePaths?.map { it.path }
    }.orEmpty()

    private fun waitForIncludePath(name: String) {
        val expected = listOf("${directory.path}/$name")
        PlatformTestUtil.waitWithEventsDispatching({
            "expected include paths $expected but got ${includePaths()}"
        }, { includePaths() == expected }, 30)
    }

    fun `test CMake project`() {
        directory.resolve("commands.yml.in").writeText(commands("first"))
        directory.resolve("other.yml").writeText(commands("second"))
        directory.resolve("CMakeLists.txt").writeText(
            """
            cmake_minimum_required(VERSION 3.20)
            project(Test NONE)
            configure_file(commands.yml.in tablegen_compile_commands.yml COPYONLY)
            """.trimIndent()
        )

        // Nothing has to be configured.
        val workspace = CMakeWorkspace.getInstance(project)
        awaitOffEdt { workspace.linkCMakeProject(directory) }
        // CLion itself only does so once there is a run configuration, which requires the project to have targets.
        project.messageBus.syncPublisher(ExecutionTargetManager.TOPIC)
            .activeTargetChanged(CMakeBuildProfileExecutionTarget("Debug", "Debug"))
        waitForIncludePath("first")

        // The user is nevertheless free to use something else.
        project.service<FileCompilationCommandsSettings>().path = directory.resolve("other.yml").path
        project.service<CompilationCommandsSettings>().providerId = "file"
        waitForIncludePath("second")
    }

    fun `test compilation database project`() {
        val commands = directory.resolve("tablegen_compile_commands.yml")
        commands.writeText(commands("first"))
        directory.resolve("main.c").writeText("int main(void) { return 0; }")
        directory.resolve("compile_commands.json").writeText(
            """[{"directory": "${directory.path}", "command": "cc -c main.c", "file": "main.c"}]"""
        )

        CompDBUtil.linkCompDBProject(project, find("compile_commands.json"))
        waitForIncludePath("first")

        commands.writeText(commands("second"))
        VfsUtil.markDirtyAndRefresh(false, true, true, root.parent)
        waitForIncludePath("second")
    }
}
