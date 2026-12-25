package com.github.zero9178.mlirods

import com.github.zero9178.mlirods.model.*
import com.intellij.openapi.application.impl.TestOnlyThreading
import com.intellij.openapi.application.runReadActionBlocking
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.IndexingTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.UsefulTestCase
import com.intellij.util.ui.EDT
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.seconds

/**
 * Timeout applied to every wait for the include graph to settle. Generous, as it also covers the file indexing a graph
 * update triggers.
 */
private val TIMEOUT = 60.seconds

/**
 * Runs [action] off the EDT and waits until it completes, e.g. until the include graph has settled. Any read action
 * awaited from a test must be run this way.
 *
 * Tests run on the EDT with the write-intent lock held, while the graph applies its changes in background write
 * actions. Holding on to that lock would deadlock the graph update we are waiting for, as well as any read action
 * yielding to it, and so would blocking the EDT: committing to the workspace model – which reacting to a graph change
 * does – needs events to be dispatched.
 */
internal fun awaitOffEdt(action: suspend CoroutineScope.() -> Unit) =
    TestOnlyThreading.releaseTheAcquiredWriteIntentLockThenExecuteActionAndTakeWriteIntentLockBack {
        val scope = CoroutineScope(Dispatchers.Default)
        try {
            val job = scope.async { action() }
            if (EDT.isCurrentThreadEdt()) {
                PlatformTestUtil.waitWithEventsDispatching(
                    "Timed out waiting for an action running off the EDT",
                    { job.isCompleted },
                    TIMEOUT.inWholeSeconds.toInt(),
                )
            }
            // Rethrows whatever the action failed with, and covers the non-EDT case.
            runBlocking {
                withTimeout(TIMEOUT) {
                    job.await()
                }
            }
        } finally {
            scope.cancel()
        }
    }

/**
 * Waits until every graph update triggered so far has been applied.
 *
 * Updates are accounted for in [TableGenIncludeGraphService.updatesInFlight] the moment they are triggered, so this is
 * guaranteed to wait for e.g. the update caused by a preceding file modification.
 */
fun awaitIncludeGraph(project: Project) {
    val graphService = project.service<TableGenIncludeGraphService>()
    awaitOffEdt {
        graphService.updatesInFlight.first { it == 0 }
    }
    IndexingTestUtil.waitUntilIndexesAreReady(project)
}

/**
 * Testing utility which installs the include paths given by [map] into [project].
 * Include-file-related functionality is guaranteed to work for any files given as keys of the map.
 */
fun UsefulTestCase.installCompileCommands(
    project: Project, map: Map<VirtualFile, IncludePaths>
) {
    assert(map.isNotEmpty())
    compileCommandsUpdater(project)(map)
}

/**
 * Installs a single mutable compile-commands provider into [project] and returns a function that applies a new
 * [CompilationCommandsState] and waits for it, and any other update in flight, to finish being applied.
 *
 * Unlike [installCompileCommands], this masks the extension point only once and can therefore be used to apply several
 * states in sequence (the platform forbids re-masking an extension point). Applying the same state again is a valid way
 * of waiting for the graph to have caught up with changes made to files in the meantime.
 */
fun UsefulTestCase.compileCommandsUpdater(project: Project): (Map<VirtualFile, IncludePaths>) -> Unit {
    // The provider only becomes active asynchronously, so keep the latest state for when it does.
    val flow = MutableSharedFlow<CompilationCommandsState>(replay = 1)
    ExtensionTestUtil.maskExtensions(
        getCompilationCommandsEP(),
        listOf(object : TableGenCompilationCommandsProvider {
            override val id = "test"
            override val displayName = "Test"
            override fun getCompilationCommandsFlow(project: Project): Flow<CompilationCommandsState> = flow
        }),
        testRootDisposable,
        fireEvents = true
    )

    // Instantiate the graph service up front so it subscribes to the compile-commands flow before we push a new state,
    // and so it processes it and reports completion. Include resolution and context now flow through the include graph.
    val graphService = project.service<TableGenIncludeGraphService>()

    return { map ->
        val state = CompilationCommandsState(map)
        awaitOffEdt {
            // Subscribe before emitting, as the graph only reports a state once it has been applied.
            val graphJob = launch(start = CoroutineStart.UNDISPATCHED) {
                graphService.finishedCompileCommands.first { it == state }
            }
            flow.emit(state)
            graphJob.join()
        }
        // The new state having been applied does not imply updates triggered by something else (e.g. a file having been
        // modified) have been as well.
        awaitIncludeGraph(project)
    }
}

/**
 * Returns what [action] computes within a read action, computed on a thread whose stack is too small for following a
 * long chain of references to be a call per reference: the depth of the stack must only depend on the syntax tree.
 */
fun <T : Any> computeOnSmallStack(action: () -> T): T {
    var result: T? = null
    var failure: Throwable? = null
    val thread = Thread(null, {
        try {
            result = runReadActionBlocking(action)
        } catch (t: Throwable) {
            failure = t
        }
    }, "small stack", 512 * 1024)
    // The read action yields to pending write actions, which cannot proceed while the EDT is blocked.
    awaitOffEdt {
        thread.start()
        runInterruptible(Dispatchers.IO) { thread.join() }
    }
    failure?.let { throw it }
    return checkNotNull(result) { "computation did not finish" }
}
