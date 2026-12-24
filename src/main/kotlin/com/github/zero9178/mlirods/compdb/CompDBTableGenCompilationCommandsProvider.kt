package com.github.zero9178.mlirods.compdb

import com.github.zero9178.mlirods.MyBundle
import com.github.zero9178.mlirods.model.COMPILE_COMMANDS_FILE_NAME
import com.github.zero9178.mlirods.model.CompilationCommandsFile
import com.github.zero9178.mlirods.model.CompilationCommandsState
import com.github.zero9178.mlirods.model.TableGenCompilationCommandsProvider
import com.github.zero9178.mlirods.model.readCompilationCommands
import com.intellij.execution.ExecutionException
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.project.Project
import com.intellij.util.messages.impl.subscribeAsFlow
import com.jetbrains.cidr.cpp.compdb.CompDBWorkspace
import com.jetbrains.cidr.cpp.compdb.settings.CompDBProjectSettings
import com.jetbrains.cidr.cpp.compdb.settings.CompDBSettings
import com.jetbrains.cidr.cpp.compdb.settings.CompDBSettingsListener
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.File

private const val COMPILATION_DATABASE_FILE_NAME = "compile_commands.json"

/**
 * Provides the compilation commands of projects opened from a compilation database, i.e. a 'compile_commands.json'. The
 * TableGen compilation commands are expected to be right next to it, which is where LLVM's CMake places both.
 */
class CompDBTableGenCompilationCommandsProvider : TableGenCompilationCommandsProvider {

    companion object {
        private val LOGGER = logger<CompDBTableGenCompilationCommandsProvider>()
    }

    override val id: String
        get() = "compdb"

    override val displayName: String
        get() = MyBundle.message("tableGen.compilationCommands.compdb")

    override fun isApplicableFlow(project: Project): Flow<Boolean> =
        databaseDirectoryFlow(project).map { it != null }.distinctUntilChanged()

    override fun getCompilationCommandsFlow(project: Project): Flow<CompilationCommandsState> =
        databaseDirectoryFlow(project).map { directory ->
            if (directory == null) return@map null

            val file = directory.resolve(COMPILE_COMMANDS_FILE_NAME)
            val environment = try {
                CompDBWorkspace.getInstance(project).environment
            } catch (e: ExecutionException) {
                // Not having a working C++ toolchain is of no concern to TableGen unless paths have to be translated.
                LOGGER.info("No toolchain for the compilation database; assuming its paths to be local", e)
                return@map CompilationCommandsFile(file)
            }
            CompilationCommandsFile(file, environment::toLocalPathAndCopyIfDoesNotExist)
        }.readCompilationCommands(project)

    /**
     * Returns a flow yielding the directory of the compilation database of [project], or null if it does not have any,
     * whenever it or the toolchain it is used with changes.
     */
    private fun databaseDirectoryFlow(project: Project): Flow<File?> =
        project.messageBus.subscribeAsFlow(CompDBSettingsListener.TOPIC) {
            send(Unit)
            object : CompDBSettingsListener {
                override fun onProjectsLoaded(settings: Collection<CompDBProjectSettings>) {
                    trySend(Unit)
                }

                override fun onProjectsLinked(settings: Collection<CompDBProjectSettings>) {
                    trySend(Unit)
                }

                override fun onProjectsUnlinked(linkedProjectPaths: Set<String>) {
                    trySend(Unit)
                }

                override fun onToolchainChanged(oldToolchainName: String?, newToolchainName: String?) {
                    trySend(Unit)
                }
            }
        }.map {
            // The path is either that of the database or of the directory containing it.
            CompDBSettings.getInstance(project).linkedProjectsSettings.firstOrNull()?.externalProjectPath?.let(::File)
                ?.let { if (it.name == COMPILATION_DATABASE_FILE_NAME) it.parentFile else it }
        }
}
