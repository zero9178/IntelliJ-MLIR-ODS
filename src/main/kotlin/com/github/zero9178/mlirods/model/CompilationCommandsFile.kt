package com.github.zero9178.mlirods.model

import com.github.zero9178.mlirods.rethrowIfControlFlow
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.io.FileUtil
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.events.*
import com.intellij.util.messages.impl.subscribeAsFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.Constructor
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import java.nio.file.InvalidPathException

/**
 * Name of the file LLVM's CMake writes the compilation commands of all TableGen files to.
 */
const val COMPILE_COMMANDS_FILE_NAME = "tablegen_compile_commands.yml"

/**
 * Compilation command of the file [filepath] with [includes] being its include paths separated by ';'.
 */
// Note: Needs to be public and mutable due to limitations in snakeyaml.
data class FileInfoDto(
    var filepath: String = "",
    var includes: String = "",
)

/**
 * Reads compilation commands in the format of [COMPILE_COMMANDS_FILE_NAME] from [inputStream].
 */
fun readCompilationCommands(inputStream: InputStream): List<FileInfoDto> =
    Yaml(Constructor(FileInfoDto::class.java, LoaderOptions())).loadAll(inputStream).filterIsInstance<FileInfoDto>()

/**
 * A file containing compilation commands in the format of [COMPILE_COMMANDS_FILE_NAME]. The file does not have to exist.
 *
 * [toLocalPath] translates paths found within the file to paths of this machine, or to null if there is no
 * corresponding one. The two differ if e.g. the file was generated within a container. Relative paths are relative to
 * the directory containing the file.
 */
class CompilationCommandsFile(val file: File, val toLocalPath: (String) -> String? = { it }) {

    /**
     * Returns the file or directory that is referred to by [path] within the file.
     */
    internal fun findFile(path: String): VirtualFile? = try {
        toLocalPath(path)?.let {
            VirtualFileManager.getInstance().findFileByNioPath(file.toPath().resolveSibling(it).normalize())
        }
    } catch (_: InvalidPathException) {
        null
    }
}

private val LOGGER = logger<CompilationCommandsFile>()

private enum class VFSChange {
    IncludeChanges, CompileCommandChange,
}

/**
 * Returns a flow yielding the compilation commands contained in the latest file yielded by [this], or no commands at all
 * if it is null. Changes of the file, including it being created or deleted, are reflected by the flow.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun Flow<CompilationCommandsFile?>.readCompilationCommands(project: Project): Flow<CompilationCommandsState> =
    flatMapLatest { it?.getCompilationCommandsFlow(project) ?: flowOf(CompilationCommandsState()) }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)

private fun CompilationCommandsFile.getCompilationCommandsFlow(project: Project): Flow<CompilationCommandsState> {
    val path = FileUtil.toSystemIndependentName(file.path)

    // React to VFS changes that might create, move or delete one of the files returned by the flow.
    val vfsChangeFlow = project.messageBus.subscribeAsFlow(VirtualFileManager.VFS_CHANGES) {
        send(VFSChange.IncludeChanges)
        send(VFSChange.CompileCommandChange)
        object : BulkFileListener {
            override fun after(events: List<VFileEvent>) {
                events.forEach { event ->
                    if (event.affectedPaths().any { FileUtil.isAncestor(it, path, false) })
                        trySend(VFSChange.CompileCommandChange)

                    when (event) {
                        is VFileCreateEvent -> if (event.isDirectory) trySend(VFSChange.IncludeChanges)
                        is VFileMoveEvent -> if (event.file.isDirectory) trySend(VFSChange.IncludeChanges)
                        is VFileDeleteEvent -> if (event.file.isDirectory) trySend(VFSChange.IncludeChanges)
                    }
                }
            }
        }
    }
    val compileCommandsChangeFlow = vfsChangeFlow.filter { it == VFSChange.CompileCommandChange }
    val includeChangesFlow = vfsChangeFlow.filter { it == VFSChange.IncludeChanges }

    val commandsFlow = flow {
        var hasCommands = false
        compileCommandsChangeFlow.collect {
            try {
                emit(file.inputStream().use { readCompilationCommands(it) })
                hasCommands = true
            } catch (_: FileNotFoundException) {
                // Swallow completely.
                emit(emptyList())
                hasCommands = false
            } catch (e: Throwable) {
                // Rethrow cancellations.
                rethrowIfControlFlow(e)

                // Otherwise just warn. The file may just be in the process of being written, so keep any previous
                // commands.
                LOGGER.warn("failed to read $file", e)
                if (!hasCommands) emit(emptyList())
            }
        }
    }.distinctUntilChanged()

    return flow {
        val fileSystem = LocalFileSystem.getInstance()
        // The IDE only reports changes of files it has seen before and, if outside the content of the project, that it
        // was asked to watch.
        fileSystem.refreshAndFindFileByIoFile(file)
        val watchRequest = file.parent?.let { fileSystem.addRootToWatch(it, false) }
        try {
            emitAll(commandsFlow.combine(includeChangesFlow) { commands, _ -> resolve(commands) })
        } finally {
            watchRequest?.let { fileSystem.removeWatchedRoot(it) }
        }
    }
}

/**
 * Returns the paths of all files and directories that may have changed due to [this], which includes all their children.
 */
private fun VFileEvent.affectedPaths(): List<String> = when (this) {
    is VFileMoveEvent -> listOf(oldPath, newPath)
    is VFilePropertyChangeEvent -> listOf(oldPath, newPath)
    else -> listOf(path)
}

/**
 * Finds all files [commands] refer to, dropping any that do not exist.
 */
private fun CompilationCommandsFile.resolve(commands: List<FileInfoDto>): CompilationCommandsState {
    // Most include paths are shared by many commands.
    val cache = HashMap<String, VirtualFile?>()
    fun find(path: String) = cache.getOrPut(path) {
        findFile(path).also {
            if (it == null) LOGGER.warn("failed to find virtual file for $path")
        }
    }

    return CompilationCommandsState(commands.mapNotNull { (val filepath, val includes) ->
        val virtualFile = find(filepath) ?: return@mapNotNull null
        virtualFile to IncludePaths(includes.split(';').filter { it.isNotEmpty() }.mapNotNull(::find))
    }.toMap())
}
