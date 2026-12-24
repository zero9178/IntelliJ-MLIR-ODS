package com.github.zero9178.mlirods.model

import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.extensions.ExtensionPointName
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import org.jetbrains.annotations.TestOnly

private val EP_NAME =
    ExtensionPointName.create<TableGenCompilationCommandsProvider>("com.github.zero9178.mlirods.compilationCommandsProvider")

@TestOnly
fun getCompilationCommandsEP() = EP_NAME

data class IncludePaths(val paths: List<VirtualFile>)

data class CompilationCommandsState(val map: Map<VirtualFile, IncludePaths> = emptyMap())

/**
 * Service used to provide the active compilation commands for TableGen files.
 */
@Service(Service.Level.PROJECT)
class CompilationCommands(private val project: Project, cs: CoroutineScope) {

    companion object {
        private val LOGGER = logger<CompilationCommands>()

        /**
         * Returns all providers in the order in which they are considered when choosing one automatically.
         */
        fun getProviders(): List<TableGenCompilationCommandsProvider> = EP_NAME.extensionList
    }

    private val myProviders = MutableStateFlow(getProviders())

    /**
     * Flow containing yielding the currently active compilation commands when changed.
     */
    val flow: Flow<CompilationCommandsState>
        field = MutableSharedFlow(1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    init {
        EP_NAME.addChangeListener(cs) {
            myProviders.value = getProviders()
        }
        cs.launch(start = CoroutineStart.UNDISPATCHED) {
            var switched = false
            activeProviderFlow().collectLatest { provider ->
                LOGGER.info("Active compilation commands provider: ${provider?.id}")
                // Do not keep using the commands of the previous provider until the new one yields any, which may be
                // never.
                if (switched) flow.emit(CompilationCommandsState())
                switched = true

                provider?.getCompilationCommandsFlow(project)?.catch {
                    LOGGER.error("Compilation commands provider '${provider.id}' failed", it)
                }?.collect {
                    flow.emit(it)
                }
            }
        }
    }

    /**
     * Returns the flow of the provider selected by the user or, if there is no such provider, of the first applicable
     * one. The latter includes the selected provider not being available, e.g. due to its plugin being disabled.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun activeProviderFlow(): Flow<TableGenCompilationCommandsProvider?> =
        myProviders.combine(project.service<CompilationCommandsSettings>().providerIdFlow) { providers, id ->
            providers to providers.find { it.id == id }
        }.flatMapLatest { (providers, selected) ->
            if (selected != null || providers.isEmpty()) return@flatMapLatest flowOf(selected)

            combine(providers.map { provider ->
                provider.isApplicableFlow(project).catch {
                    LOGGER.error("Compilation commands provider '${provider.id}' failed", it)
                    emit(false)
                }
            }) { applicable ->
                providers.filterIndexed { index, _ -> applicable[index] }.firstOrNull()
            }
        }.distinctUntilChanged()
}
