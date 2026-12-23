package com.github.zero9178.mlirods.model

import com.intellij.openapi.options.UnnamedConfigurable
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.NlsContexts
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Interface used to provide compilation commands of TableGen files.
 *
 * Exactly one provider is active in a project at any point in time: the one selected by the user or, if the user has
 * not selected any, the first one applicable to the project.
 */
interface TableGenCompilationCommandsProvider {
    /**
     * Uniquely identifies the provider. The selection of the user is persisted using the ID, which must therefore never
     * change.
     */
    val id: String

    /**
     * Name of the provider shown to the user.
     */
    val displayName: @NlsContexts.Label String

    /**
     * Returns a flow yielding whether the provider is suitable for [project], e.g. due to the project using the build
     * system the provider obtains the commands from. The current state must be emitted immediately and a new item
     * whenever it changes.
     *
     * This is only used to choose a provider automatically. The user is free to select a provider that is not
     * applicable.
     */
    fun isApplicableFlow(project: Project): Flow<Boolean> = flowOf(true)

    /**
     * Returns a flow that should yield compilation commands for TableGen files.
     * Each time the active compilation commands changes a new item should be emitted.
     */
    fun getCompilationCommandsFlow(project: Project): Flow<CompilationCommandsState>

    /**
     * Returns the user interface for the settings specific to this provider or null if it does not have any. It is shown
     * below the selection of the provider while this provider is selected.
     */
    fun createConfigurable(project: Project): UnnamedConfigurable? = null
}
