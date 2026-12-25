package com.github.zero9178.mlirods.clion

import com.intellij.execution.*
import com.intellij.openapi.application.readAction
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.jetbrains.cidr.cpp.cmake.workspace.CMakeProfileInfo
import com.jetbrains.cidr.cpp.cmake.workspace.CMakeWorkspace
import com.jetbrains.cidr.cpp.cmake.workspace.CMakeWorkspaceListener
import com.jetbrains.cidr.cpp.execution.CMakeBuildProfileExecutionTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

private class CMakeExecutionTargetListener(private val project: Project) : ExecutionTargetListener {
    override fun activeTargetChanged(newTarget: ExecutionTarget) {
        val target = newTarget as? CMakeBuildProfileExecutionTarget ?: return

        project.service<CMakeActiveProfileService>().profileName = target.profileName
    }
}

/**
 * Service used to be able to get the current cmake build profile at any point in time.
 */
@Service(Service.Level.PROJECT)
class CMakeActiveProfileService(private val project: Project, private val cs: CoroutineScope) {

    private val myProfileNameFlow = MutableStateFlow("")

    /**
     * Emits whenever the profiles have to be read again.
     */
    private val myProfilesChanged = MutableSharedFlow<Unit>(1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    // Reads the profiles sequentially, as a read started earlier could otherwise replace the result of a later one.
    private val myProfileListFlow = myProfilesChanged.map {
        val workspace = project.service<CMakeWorkspace>()
        readAction {
            workspace.profileInfos.toList()
        }
    }.stateIn(cs, SharingStarted.Eagerly, emptyList())

    init {
        project.messageBus.connect(cs).subscribe(CMakeWorkspaceListener.TOPIC, object : CMakeWorkspaceListener {
            override fun reloadingFinished(canceled: Boolean) {
                myProfilesChanged.tryEmit(Unit)
            }
        })
        myProfilesChanged.tryEmit(Unit)

        initFromExecutionManager()
    }

    /**
     * Starts an asynchronous operation to initialize the profile from the currently active target.
     */
    private fun initFromExecutionManager() = cs.launch {
        val manager = project.service<ExecutionTargetManager>()
        val target = readAction {
            manager.activeTarget as? CMakeBuildProfileExecutionTarget
        } ?: return@launch

        // Do not replace the profile of a target that has become active in the meantime.
        myProfileNameFlow.compareAndSet("", target.profileName)
    }

    /**
     * Returns the name of the current cmake build profile.
     */
    var profileName: String
        internal set(value) {
            myProfileNameFlow.value = value
        }
        get() = myProfileNameFlow.value

    /**
     * A flow yielding new profile names whenever the active profile name has changed.
     */
    val profileNameFlow: StateFlow<String>
        get() = myProfileNameFlow

    /**
     * A flow yielding the active profile whenever the active profile has changed.
     */
    val profileFlow = profileNameFlow.combine(myProfileListFlow) { name, list ->
        list.find {
            it.profile.name == name
        }
    }
}
