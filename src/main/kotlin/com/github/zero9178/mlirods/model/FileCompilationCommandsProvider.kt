package com.github.zero9178.mlirods.model

import com.github.zero9178.mlirods.MyBundle
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.StoragePathMacros
import com.intellij.openapi.components.service
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.options.BoundConfigurable
import com.intellij.openapi.options.UnnamedConfigurable
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.io.FileUtil
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.bindText
import com.intellij.ui.dsl.builder.panel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import java.io.File

/**
 * Persists the file used by [FileCompilationCommandsProvider].
 */
@Service(Service.Level.PROJECT)
@State(name = "TableGenCompilationCommandsFile", storages = [Storage(StoragePathMacros.WORKSPACE_FILE)])
class FileCompilationCommandsSettings : PersistentStateComponent<FileCompilationCommandsSettings.State> {

    // Note: Needs to be mutable to be deserializable.
    data class State(var path: String = "")

    /**
     * Flow yielding [path] whenever it changes.
     */
    val pathFlow: StateFlow<String>
        field = MutableStateFlow("")

    /**
     * Path of the file using '/' as separator or an empty string if there is none. A relative path is relative to the
     * directory of the project.
     */
    var path: String
        get() = pathFlow.value
        set(value) {
            pathFlow.value = FileUtil.toSystemIndependentName(value.trim())
        }

    override fun getState() = State(path)

    override fun loadState(state: State) {
        path = state.path
    }
}

/**
 * Provides the compilation commands of a file chosen by the user. It does not depend on any build system and is
 * therefore available in every IDE.
 */
internal class FileCompilationCommandsProvider : TableGenCompilationCommandsProvider {

    override val id: String
        get() = "file"

    override val displayName: String
        get() = MyBundle.message("tableGen.compilationCommands.file")

    override fun getCompilationCommandsFlow(project: Project): Flow<CompilationCommandsState> =
        project.service<FileCompilationCommandsSettings>().pathFlow.map { path ->
            if (path.isEmpty()) return@map null

            val file = File(path)
            CompilationCommandsFile(if (file.isAbsolute) file else File(project.basePath, path))
        }.readCompilationCommands(project)

    override fun createConfigurable(project: Project): UnnamedConfigurable = Configurable(project)

    private class Configurable(private val project: Project) :
        BoundConfigurable(MyBundle.message("tableGen.compilationCommands.file")) {

        override fun createPanel() = panel {
            val settings = project.service<FileCompilationCommandsSettings>()
            row(MyBundle.message("tableGen.compilationCommands.file.path")) {
                textFieldWithBrowseButton(FileChooserDescriptorFactory.singleFile(), project)
                    .align(AlignX.FILL)
                    .bindText({ FileUtil.toSystemDependentName(settings.path) }, { settings.path = it })
                    .comment(MyBundle.message("tableGen.compilationCommands.file.comment", COMPILE_COMMANDS_FILE_NAME))
            }
        }
    }
}
