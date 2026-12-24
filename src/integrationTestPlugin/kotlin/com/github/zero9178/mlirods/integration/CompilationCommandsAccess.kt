package com.github.zero9178.mlirods.integration

import com.github.zero9178.mlirods.model.CompilationCommandsSettings
import com.github.zero9178.mlirods.model.FileCompilationCommandsSettings
import com.github.zero9178.mlirods.model.TableGenIncludeGraphService
import com.intellij.openapi.application.runReadActionBlocking
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import kotlin.io.path.Path

/**
 * Lets the integration tests choose where compilation commands are obtained from and observe their effect.
 */
// Only ever called by the tests, from outside the IDE.
@Suppress("unused")
@Service(Service.Level.PROJECT)
class CompilationCommandsAccess(private val project: Project) {

    /**
     * Has the compilation commands be read from the file at [path].
     */
    fun useFile(path: String) {
        project.service<FileCompilationCommandsSettings>().path = path
        project.service<CompilationCommandsSettings>().providerId = "file"
    }

    /**
     * Returns the include paths of the TableGen file at [path] separated by ';' or an empty string if the file does not
     * have a context.
     */
    fun getIncludePaths(path: String): String {
        val file = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(Path(path)) ?: return ""
        return runReadActionBlocking {
            project.service<TableGenIncludeGraphService>().getContextOf(file)?.includePaths.orEmpty()
                .joinToString(";") { it.path }
        }
    }
}
