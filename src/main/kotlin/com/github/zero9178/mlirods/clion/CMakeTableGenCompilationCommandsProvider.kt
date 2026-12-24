package com.github.zero9178.mlirods.clion

import com.github.zero9178.mlirods.MyBundle
import com.github.zero9178.mlirods.model.COMPILE_COMMANDS_FILE_NAME
import com.github.zero9178.mlirods.model.CompilationCommandsFile
import com.github.zero9178.mlirods.model.CompilationCommandsState
import com.github.zero9178.mlirods.model.TableGenCompilationCommandsProvider
import com.github.zero9178.mlirods.model.readCompilationCommands
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.util.messages.impl.subscribeAsFlow
import com.jetbrains.cidr.cpp.cmake.workspace.CMakeWorkspace
import com.jetbrains.cidr.project.workspace.CidrWorkspace
import com.jetbrains.cidr.project.workspace.CidrWorkspaceListener
import kotlinx.coroutines.flow.*

/**
 * Provides the compilation commands LLVM's CMake generated for the active CMake profile.
 */
class CMakeTableGenCompilationCommandsProvider : TableGenCompilationCommandsProvider {

    override val id: String
        get() = "cmake"

    override val displayName: String
        get() = MyBundle.message("tableGen.compilationCommands.cmake")

    override fun isApplicableFlow(project: Project): Flow<Boolean> =
        project.messageBus.subscribeAsFlow(CidrWorkspaceListener.TOPIC) {
            send(Unit)
            object : CidrWorkspaceListener {
                override fun initialized(workspace: CidrWorkspace) {
                    trySend(Unit)
                }

                override fun shutdown(workspace: CidrWorkspace) {
                    trySend(Unit)
                }
            }
        }.map { project.service<CMakeWorkspace>().isLinked }.distinctUntilChanged()

    override fun getCompilationCommandsFlow(project: Project): Flow<CompilationCommandsState> =
        project.service<CMakeActiveProfileService>().profileFlow.mapNotNull { profile ->
            val environment = profile?.environment ?: return@mapNotNull null
            CompilationCommandsFile(
                profile.generationDir.resolve(COMPILE_COMMANDS_FILE_NAME),
                environment::toLocalPathAndCopyIfDoesNotExist
            )
        }.readCompilationCommands(project)
}
