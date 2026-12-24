package com.github.zero9178.mlirods

import com.github.zero9178.mlirods.model.*
import com.intellij.openapi.application.runReadActionBlocking
import com.intellij.openapi.components.service
import com.intellij.openapi.components.serviceIfCreated
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.HeavyPlatformTestCase
import com.intellij.testFramework.PlatformTestUtil
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.flowOf

/**
 * Uses a heavy project as the include graph must not have been created by a previous test.
 */
class IncludeGraphCreationTest : HeavyPlatformTestCase() {

    fun `test created within read action after compilation commands`() {
        val file = createTempDirectory().resolve("root.td").apply { writeText("class Root;") }
        val root = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(file)!!
        ExtensionTestUtil.maskExtensions(
            getCompilationCommandsEP(), listOf(object : TableGenCompilationCommandsProvider {
                override val id = "test"
                override val displayName = "Test"

                override fun getCompilationCommandsFlow(project: Project) =
                    flowOf(CompilationCommandsState(mapOf(root to IncludePaths(listOf(root.parent)))))
            }), testRootDisposable, fireEvents = true
        )

        // The commands have to exist before the graph does.
        assertNull(project.serviceIfCreated<TableGenIncludeGraphService>())
        val commands = project.service<CompilationCommands>().flow as SharedFlow<*>
        PlatformTestUtil.waitWithEventsDispatching("no commands", { commands.replayCache.isNotEmpty() }, 5)

        val graph = runReadActionBlocking { project.service<TableGenIncludeGraphService>() }
        PlatformTestUtil.waitWithEventsDispatching("no context", {
            runReadActionBlocking { graph.getContextOf(root) } != null
        }, 5)
    }
}
