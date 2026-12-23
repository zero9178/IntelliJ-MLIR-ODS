package com.github.zero9178.mlirods.model

import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.StoragePathMacros
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Persists which [TableGenCompilationCommandsProvider] the user has selected for a project. Where build directories are
 * located differs between users, which is why the selection is not part of the files of a project that are shared.
 */
@Service(Service.Level.PROJECT)
@State(name = "TableGenCompilationCommands", storages = [Storage(StoragePathMacros.WORKSPACE_FILE)])
class CompilationCommandsSettings : PersistentStateComponent<CompilationCommandsSettings.State> {

    // Note: Needs to be mutable to be deserializable.
    data class State(var providerId: String? = null)

    /**
     * Flow yielding [providerId] whenever it changes.
     */
    val providerIdFlow: StateFlow<String?>
        field = MutableStateFlow(null)

    /**
     * ID of the provider selected by the user or null if the provider should be chosen automatically.
     */
    var providerId: String?
        get() = providerIdFlow.value
        set(value) {
            providerIdFlow.value = value
        }

    override fun getState() = State(providerId)

    override fun loadState(state: State) {
        providerId = state.providerId
    }
}
