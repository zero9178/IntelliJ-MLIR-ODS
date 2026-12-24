package com.github.zero9178.mlirods.model

import com.github.zero9178.mlirods.MyBundle
import com.github.zero9178.mlirods.index.TableGenPreprocessorDirective
import com.github.zero9178.mlirods.index.TableGenPreprocessorDirective.*
import com.github.zero9178.mlirods.index.getPreprocessorDirectives
import com.github.zero9178.mlirods.language.isTableGenFile
import com.github.zero9178.mlirods.language.isTableGenFileName
import com.github.zero9178.mlirods.language.psi.TableGenFile
import com.github.zero9178.mlirods.rethrowIfControlFlow
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.*
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.ModificationTracker
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.events.*
import com.intellij.platform.ide.progress.withBackgroundProgress
import com.intellij.platform.util.progress.reportProgressScope
import com.intellij.psi.util.CachedValue
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.intellij.util.FileContentUtilCore
import com.intellij.util.concurrency.annotations.RequiresReadLock
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.annotations.TestOnly
import java.lang.ref.ReferenceQueue
import java.lang.ref.WeakReference
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.collections.AbstractSet

/**
 * Maintains the include graph of all TableGen files reachable from the compile commands and exposes, per file, the
 * active compilation context it derives from that graph: its include paths, the files it is included from and the files
 * included before it. It is the single source of truth for include resolution and cross-file scoping.
 *
 * The state the service keeps is nothing but the graph itself – files as nodes, resolved 'include' directives as edges
 * that can be walked in both directions. Everything a caller asks about is a traversal of that graph rather than
 * something stored in it: which root a file derives its context from is the search for the first root that reaches it,
 * and which files are visible to a file is the prefix of the root's expansion that ends with it. Nothing about a file's
 * position in the graph lives in the file's node, which is what keeps an update local – recomputing the edges of the
 * files that actually changed – and every query linear in the size of the graph at worst, with the result cached for as
 * long as the graph does not change.
 *
 * Every query only reads the current snapshot of the graph and never an index.
 */
@Service(Service.Level.PROJECT)
class TableGenIncludeGraphService(val project: Project, private val cs: CoroutineScope) : Disposable {

    companion object {
        private val LOGGER = logger<TableGenIncludeGraphService>()

        /**
         * Number of files whose edges are resolved in one read action and applied in one write action. Batching keeps
         * the number of write actions – and therefore the number of times the graph is observable in a partial state –
         * proportional to the number of files that changed rather than to the size of the graph, while still being
         * small enough not to block readers for long.
         */
        private const val BATCH_SIZE = 64

        /**
         * Upper bound on the number of rounds [update] performs before giving up. A cold start takes one round per
         * level of the include chains below the roots, hence the generous bound; reaching it means edges and contexts
         * keep invalidating each other, which the include paths being propagated unchanged down every include chain
         * makes impossible. The bound only exists so that a bug cannot turn into a livelock.
         */
        private const val MAX_ROUNDS = 1000
    }

    // -----------------------------------------------------------------------------------------------------------------
    // The graph
    // -----------------------------------------------------------------------------------------------------------------

    /**
     * Edge of the include graph, i.e. one 'include' directive of a file that resolved to another file.
     */
    internal data class IncludeEdge(
        /**
         * Index of the 'include' directive this edge was created from among all 'include' directives of the file.
         */
        val include: Int,
        /**
         * File the directive resolved to.
         */
        val node: FileNode,
    )

    /**
     * Node of the include graph, one per file that is part of it.
     *
     * Nodes are only ever mutated under a write action and only ever read under a read action, which is what makes the
     * plain collections below safe to use.
     */
    internal class FileNode(val file: VirtualFile) {

        /**
         * Files this file includes, one per 'include' directive that resolves, in lexical order. A file included more
         * than once yields one edge per directive: which of them pastes it in depends on the branches the preprocessor
         * takes, which is up to the expansion walking the edges.
         */
        var outgoing: List<IncludeEdge> = emptyList()
            private set

        /**
         * Target of each edge of [outgoing], keyed by [IncludeEdge.include].
         */
        var outgoingByInclude: Map<Int, FileNode> = emptyMap()
            private set

        /**
         * Files including this file, keyed and therefore ordered by their url, so that walking the graph backwards is
         * as deterministic as walking it forwards. A file appears once no matter how many of its edges target this one.
         */
        private val myIncoming = TreeMap<String, FileNode>()

        /**
         * Files including this file, in a deterministic order.
         */
        val incoming: Collection<FileNode>
            get() = myIncoming.values

        /**
         * Include paths [outgoing] was resolved against, or `null` if the edges were never computed. Both what a
         * directive resolves to and whether it resolves at all is a function of these, making them the criterion for
         * whether a node's edges have to be recomputed after its context changed.
         */
        var includePaths: List<VirtualFile>? = null
            private set

        /**
         * Preprocessor directives of this file in lexical order, read along with [outgoing]. Empty for a file without a
         * context, which no preprocessor ever reaches.
         */
        var directives: List<TableGenPreprocessorDirective> = emptyList()
            private set

        /**
         * Macros [directives] test with an '#ifdef' or '#ifndef' directive, the only ones making a difference to how
         * the file is parsed.
         */
        var testedMacros: Set<String> = emptySet()
            private set

        /**
         * Replaces the outgoing edges of this node with [edges], resolved against [paths], and its directives with
         * [directives], and mirrors the change into the incoming edges of the nodes involved. Returns whether the edges
         * or the directives actually changed.
         */
        fun setOutgoing(
            edges: List<IncludeEdge>, paths: List<VirtualFile>, directives: List<TableGenPreprocessorDirective>
        ): Boolean {
            includePaths = paths
            val directivesChanged = this.directives != directives
            if (directivesChanged) {
                this.directives = directives
                testedMacros = directives.mapNotNullTo(HashSet()) {
                    when (it) {
                        is Ifdef -> it.name
                        is Ifndef -> it.name
                        else -> null
                    }
                }.ifEmpty { emptySet() }
            }
            if (outgoing == edges) return directivesChanged

            // 'FileNode' has identity equality, making this an identity set.
            val targets = edges.mapTo(mutableSetOf()) { it.node }
            outgoing.forEach {
                if (it.node !in targets) it.node.myIncoming.remove(file.url, this)
            }
            edges.forEach { it.node.myIncoming[file.url] = this }
            outgoing = edges
            outgoingByInclude = edges.associate { it.include to it.node }
            return true
        }
    }

    /**
     * A file the compile commands name, i.e. an entry point into the graph contributing the include paths every file
     * reachable from it resolves its includes against.
     */
    internal class Root(val node: FileNode, val includePaths: List<VirtualFile>)

    /**
     * The include paths a given [TableGenFile] resolves its 'include' directives against. They are those of the root
     * the file derives its context from and are a property of the file: unlike a [TableGenCompilationContext], they do
     * not vary with the root the file is looked at through.
     */
    class TableGenIncludeContext internal constructor(val includePaths: List<VirtualFile>)

    /**
     * Reference to a node that remembers the file it is mapped from, allowing [gcNodes] to drop exactly the entries
     * whose node has been collected via [myCollectedNodes].
     */
    private class NodeReference(
        node: FileNode, val file: VirtualFile, queue: ReferenceQueue<FileNode>
    ) : WeakReference<FileNode>(node, queue)

    private val myCollectedNodes = ReferenceQueue<FileNode>()

    // No need to use a read or write action for this BUT existence or non-existence of a node mustn't be an observable
    // leak outside this service either. Note that the nodes inside must still only be modified under a write action.
    private val myFileToNodeMapping = ConcurrentHashMap<VirtualFile, NodeReference>()

    /**
     * Roots in descending priority: a file reachable from several of them derives its context from the first one.
     * Only mutated under a write action.
     */
    private var myRoots: List<Root> = emptyList()

    /**
     * [myRoots] by the file each of them stands for, which is how a [TableGenCompilationContext] names its root. Only
     * mutated under a write action, together with [myRoots].
     */
    private var myRootsByFile: Map<VirtualFile, Root> = emptyMap()

    // -----------------------------------------------------------------------------------------------------------------
    // Everything derived from the graph
    // -----------------------------------------------------------------------------------------------------------------

    /**
     * The order in which a root pastes the files it includes into itself, i.e. its depth-first expansion, along with
     * the [TableGenPreprocessorInput] of every file pasted in.
     *
     * Both are the result of running the preprocessor over the expansion the way TableGen does, which is why they are
     * computed in the same traversal: an 'include' directive within a branch that is not taken pastes nothing in, so
     * the order depends on the macros defined along the way just as much as the inputs do. A file only reachable
     * through such directives is not part of the expansion at all.
     */
    internal class Expansion(root: FileNode) {

        /**
         * Files in the order the expansion reaches them, each appearing exactly once: a file already pasted in is not
         * pasted in a second time.
         */
        private val myOrder = mutableListOf<VirtualFile>()

        /**
         * Position of each file of [myOrder] within it.
         */
        private val myPositions = HashMap<VirtualFile, Int>()

        /**
         * For each position, the position just past the last file the file at that position pastes in, i.e. the end of
         * its subtree.
         */
        private val myEnds = mutableListOf<Int>()

        /**
         * For each position, the position of the file that pastes the file at that position in, or -1 for the root.
         */
        private val myParents = mutableListOf<Int>()

        /**
         * Input of each file of [myOrder] whose input is not [TableGenPreprocessorInput.EMPTY].
         */
        private val myInputs = HashMap<VirtualFile, TableGenPreprocessorInput>()

        init {
            class Conditional(val parentActive: Boolean, var taken: Boolean) {
                val active get() = parentActive && taken
            }

            class Frame(
                val node: FileNode,
                val position: Int,
                /**
                 * Key of the 'include' directive of the parent frame that pasted this file in within the parent's
                 * [TableGenPreprocessorInput.definesAfterInclude], -1 for the root.
                 */
                val activeInclude: Int,
                /**
                 * Macros tested by the file that are defined before its first token.
                 */
                val entryDefines: Set<String>,
            ) {
                val conditionals = mutableListOf<Conditional>()
                val afterInclude = HashMap<Int, Set<String>>()
                var next = 0

                /**
                 * Number of 'include' directives processed so far, and how many of them were active.
                 */
                var includes = 0
                var activeIncludes = 0

                val active get() = conditionals.lastOrNull()?.active ?: true
            }

            val defines = HashSet<String>()

            /**
             * Returns the macros among [defines] that [node] tests. Only these are recorded in the inputs, which keeps
             * the input of the many files not testing any macro at all [TableGenPreprocessorInput.EMPTY].
             */
            fun testedDefines(node: FileNode): Set<String> =
                if (node.testedMacros.isEmpty()) emptySet() else defines.filterTo(HashSet()) { it in node.testedMacros }

            // Iterative rather than recursive as include chains are arbitrarily long.
            val stack = mutableListOf<Frame>()

            fun enter(node: FileNode, parent: Int, activeInclude: Int) {
                val position = myOrder.size
                if (myPositions.putIfAbsent(node.file, position) != null) return

                myOrder.add(node.file)
                myEnds.add(position)
                myParents.add(parent)
                stack.add(Frame(node, position, activeInclude, testedDefines(node)))
            }

            enter(root, -1, -1)
            while (stack.isNotEmpty()) {
                val frame = stack.last()
                val directives = frame.node.directives
                if (frame.next >= directives.size) {
                    myEnds[frame.position] = myOrder.size
                    val input = TableGenPreprocessorInput(frame.entryDefines, frame.afterInclude)
                    if (input != TableGenPreprocessorInput.EMPTY) myInputs[frame.node.file] = input
                    stack.removeLast()

                    // Whatever the file defined is defined once the directive pasting it in has been processed.
                    stack.lastOrNull()?.let { parent ->
                        val defined = testedDefines(parent.node)
                        if (defined.isNotEmpty()) parent.afterInclude[frame.activeInclude] = defined
                    }
                    continue
                }

                val directive = directives[frame.next++]
                val conditionals = frame.conditionals
                when (directive) {
                    is Define -> if (frame.active) defines.add(directive.name)
                    is Ifdef -> conditionals.add(Conditional(frame.active, directive.name in defines))
                    is Ifndef -> conditionals.add(Conditional(frame.active, directive.name !in defines))
                    is Else -> conditionals.lastOrNull()?.let { it.taken = !it.taken }
                    is Endif -> conditionals.removeLastOrNull()
                    is Include -> {
                        val include = frame.includes++
                        if (!frame.active) continue

                        val activeInclude = frame.activeIncludes++
                        // A directive without an edge does not resolve and pastes nothing in. Neither does one
                        // including a file pasted in before, which therefore defines nothing new either.
                        val target = frame.node.outgoingByInclude[include] ?: continue
                        enter(target, frame.position, activeInclude)
                    }
                }
            }
        }

        /**
         * Returns the input of [file], or [TableGenPreprocessorInput.EMPTY] if the expansion does not paste it in.
         */
        fun inputOf(file: VirtualFile): TableGenPreprocessorInput = myInputs[file] ?: TableGenPreprocessorInput.EMPTY

        fun fileAt(position: Int): VirtualFile = myOrder[position]

        fun positionOf(file: VirtualFile): Int? = myPositions[file]

        /**
         * Returns the position just past the last file the file at [position] pastes in.
         */
        fun endOf(position: Int): Int = myEnds[position]

        /**
         * Returns the position of the file pasting the file at [position] in, or -1 if that file is the root.
         */
        fun parentOf(position: Int): Int = myParents[position]

        /**
         * Returns the files preceding [position], i.e. the files whose pasting has begun by the time the expansion
         * reaches it. The set is a view and costs nothing to create.
         */
        fun filesBefore(position: Int): Set<VirtualFile> = Prefix(myOrder, myPositions, position)
    }

    /**
     * Immutable view of the first [size] files of [order], which [positions] maps to their position within.
     *
     * Materializing the prefix would make every query proportional to the number of files visible to the queried one,
     * while [contains] – the only thing a search scope ever needs – is a lookup.
     */
    private class Prefix(
        private val order: List<VirtualFile>,
        private val positions: Map<VirtualFile, Int>,
        override val size: Int,
    ) : AbstractSet<VirtualFile>() {

        override fun contains(element: VirtualFile): Boolean = (positions[element] ?: return false) < size

        override fun iterator(): Iterator<VirtualFile> = order.subList(0, size).iterator()
    }

    // Both caches below are dropped as soon as the graph changes and are computed – and read – under a read action, so
    // the graph they describe cannot change underneath them. That also makes them consistent with each other without
    // having to be cached together: a reader validating both against the same modification count within one read action
    // cannot see one of them describe a newer graph than the other.

    private val myLabelingCache: CachedValue<Map<VirtualFile, Root>> =
        CachedValuesManager.getManager(project).createCachedValue {
            CachedValueProvider.Result.create(computeLabeling(myRoots), graphChangedModificationTracker)
        }

    /**
     * Maps every file that has a context to the root it derives that context from, i.e. to the first root that reaches
     * it.
     */
    private val labeling: Map<VirtualFile, Root>
        @RequiresReadLock get() = myLabelingCache.value

    /**
     * Labels every file with the first root of [roots] that reaches it.
     *
     * The whole map is computed in a single traversal: expanding the roots in priority order while never entering a
     * file twice labels every file with the first root that got to it, in one pass over the graph for all files at
     * once. Searching backwards from a single file instead would have to enumerate all of that file's ancestors to find
     * the best root among them – and do so again for the next file.
     */
    @RequiresReadLock
    private fun computeLabeling(roots: List<Root>): Map<VirtualFile, Root> {
        val result = HashMap<VirtualFile, Root>()
        val stack = mutableListOf<FileNode>()
        roots.forEach { root ->
            stack.add(root.node)
            while (stack.isNotEmpty()) {
                val node = stack.removeLast()
                if (result.putIfAbsent(node.file, root) != null) continue

                // Reversed so that the traversal descends into the includes in lexical order.
                node.outgoing.asReversed().forEach { stack.add(it.node) }
            }
        }
        return result
    }

    /**
     * The expansions computed so far. Unlike the labeling, which covers every file at once, there is one expansion per
     * root – i.e. per compile command – so they are memoized individually as only the roots someone actually asks about
     * are worth expanding.
     */
    private val myExpansionCache: CachedValue<ConcurrentHashMap<Root, Expansion>> =
        CachedValuesManager.getManager(project).createCachedValue {
            CachedValueProvider.Result.create(ConcurrentHashMap<Root, Expansion>(), graphChangedModificationTracker)
        }

    @RequiresReadLock
    private fun expansionOf(root: Root): Expansion =
        myExpansionCache.value.computeIfAbsent(root) { Expansion(it.node) }

    /**
     * Returns what the preprocessor of [vf] needs to know about the text surrounding it in its context, i.e. in the
     * expansion of the root it derives its context from. A file without a context has nothing surrounding it.
     */
    @RequiresReadLock
    fun preprocessorInputOf(vf: VirtualFile): TableGenPreprocessorInput {
        val root = labeling[vf] ?: return TableGenPreprocessorInput.EMPTY
        return expansionOf(root).inputOf(vf)
    }

    /**
     * Returns the expansion of the root [rootFile] stands for, or `null` if [rootFile] is not a root (anymore).
     */
    @RequiresReadLock
    internal fun expansionOf(rootFile: VirtualFile): Expansion? = myRootsByFile[rootFile]?.let { expansionOf(it) }

    // -----------------------------------------------------------------------------------------------------------------
    // Queries
    // -----------------------------------------------------------------------------------------------------------------

    /**
     * Returns the include context of [vf] – the include paths of the highest-priority compile-command root that
     * reaches [vf] – or `null` if [vf] is not reachable from any file with compile commands.
     */
    @RequiresReadLock
    fun getContextOf(vf: VirtualFile): TableGenIncludeContext? =
        labeling[vf]?.let { TableGenIncludeContext(it.includePaths) }

    /**
     * Returns the set of files that currently have an active context, i.e. the compile-command roots and every file
     * transitively included from one of them.
     */
    @RequiresReadLock
    fun getFilesWithContext(): Set<VirtualFile> = labeling.keys

    /**
     * Returns the context [vf] is resolved in by default: the expansion of the highest-priority compile-command root
     * that reaches [vf], or a context in which [vf] sees nothing but itself if no root reaches it. This is the one
     * place that decides which of the roots pasting a file in the file is looked at through; every lookup takes the
     * result as a parameter from there on, see [TableGenCompilationContext].
     */
    @RequiresReadLock
    fun compilationContextOf(vf: VirtualFile?): TableGenCompilationContext {
        val root = vf?.let { labeling[it] } ?: return TableGenCompilationContext.SelfOnly(project, vf)
        return TableGenCompilationContext.Rooted(project, root.node.file)
    }

    /**
     * Returns the files that include [vf] in their active context, in a deterministic order.
     */
    @RequiresReadLock
    fun getIncludersOf(vf: VirtualFile): List<VirtualFile> =
        getNodeFor(vf)?.incoming?.map { it.file }.orEmpty()

    // -----------------------------------------------------------------------------------------------------------------
    // Change notification
    // -----------------------------------------------------------------------------------------------------------------

    /**
     * Modification tracker which gets incremented each time the graph changes, i.e. each time an edge appears,
     * disappears or moves and each time the roots change. Anything derived from the graph – which file has which
     * context, which files an 'include' directive may resolve to – is therefore invalidated by it.
     */
    val graphChangedModificationTracker: ModificationTracker = ModificationTracker { graphGeneration.value }

    /**
     * Generation counter bumped in lockstep with [graphChangedModificationTracker].
     * Consumers can collect this [StateFlow] to react to graph changes.
     */
    val graphGeneration: Flow<Long>
        field = MutableStateFlow(0L)

    /**
     * [SharedFlow] that receives the compilation commands state any time that state has finished being applied to the
     * graph. Used by tests to await the graph having settled after a compile-commands change. Emitting the very same
     * state twice therefore also yields twice.
     */
    @TestOnly
    val finishedCompileCommands: SharedFlow<CompilationCommandsState>
        field = MutableSharedFlow(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /**
     * Number of graph updates that have been triggered but have not finished being applied yet.
     *
     * The count is incremented synchronously by whatever triggers the update (a PSI change, new files being indexed),
     * i.e. before the coroutine performing it is even dispatched. Something that caused an update – e.g. a test writing
     * to a file – can therefore await this reaching zero afterwards to know the graph has caught up with it.
     */
    @TestOnly
    val updatesInFlight: StateFlow<Int>
        field = MutableStateFlow(0)

    override fun dispose() {

    }

    // -----------------------------------------------------------------------------------------------------------------
    // Updating the graph
    // -----------------------------------------------------------------------------------------------------------------

    // Lock that holds up the invariant that there might only be one graph modification operation occurring at once.
    // This lock only needs to be held by any writing operations, not any reading operations as it merely ensures that
    // any inflight coroutines are not conflicting and therefore there are no lost-updates.
    //
    // Read operations (that must be executed under a read lock) are allowed to observe partial states. Anything they
    // cache must depend on 'graphChangedModificationTracker' so that a computation performed on a partial state is
    // dropped again once a consistent state has been established.
    private val mySingleUpdateLock = Mutex()

    /**
     * Files whose edges have to be recomputed regardless of whether their context changed, and whether that is the case
     * for every file of the graph. Guarded by the monitor of [myPendingFiles].
     */
    private val myPendingFiles = mutableSetOf<VirtualFile>()
    private var myPendingAllFiles = false

    /**
     * Launches [action] as a graph update, serialized with all other graph updates via [mySingleUpdateLock] and
     * accounted for in [updatesInFlight].
     */
    private fun launchUpdate(action: suspend CoroutineScope.() -> Unit) {
        updatesInFlight.update { it + 1 }
        cs.launch {
            mySingleUpdateLock.withLock {
                action()
            }
        }.invokeOnCompletion {
            updatesInFlight.update { it - 1 }
        }
    }

    /**
     * Schedules the edges of the nodes of [files], if any, to be recomputed.
     *
     * Every file is only ever recomputed once per update: whatever accumulates here while an update is in flight is
     * drained by the next one in a single batch. Triggers whose files were already taken care of that way therefore
     * find nothing left to do, which keeps a bulk change – e.g. a version control operation touching every file of the
     * project – to a single pass over the affected nodes instead of one pass, and one write action, per file.
     */
    private fun scheduleUpdateOf(files: Collection<VirtualFile>) {
        if (files.isEmpty()) return

        synchronized(myPendingFiles) {
            myPendingFiles.addAll(files)
        }
        launchUpdate { update() }
    }

    /**
     * Schedules whatever [events] changed about the file tree to be caught up with.
     */
    private fun scheduleUpdateAfter(events: List<VFileEvent>) = launchUpdate {
        val (changed, structureChanged) = readAction {
            val changed = mutableSetOf<VirtualFile>()
            var structureChanged = false
            events.forEach { event ->
                if (event is VFileContentChangeEvent) {
                    if (event.file.isTableGenFile) changed.add(event.file)
                } else if (changesIncludeResolution(event)) structureChanged = true
            }
            changed to structureChanged
        }
        if (!structureChanged && changed.isEmpty()) return@launchUpdate

        synchronized(myPendingFiles) {
            // A file appearing, disappearing or being renamed may change what the includes of *any* file resolve to,
            // not just those of the file the event is about, hence the whole graph is recomputed rather than a file.
            if (structureChanged) myPendingAllFiles = true else myPendingFiles.addAll(changed)
        }
        update()
    }

    /**
     * Whether [event], which has already been applied, may change what an 'include' directive resolves to, i.e. whether
     * it makes a TableGen file appear at or disappear from a path.
     *
     * Directories count just as much as TableGen files do: they carry whatever files they contain with them, and an
     * include path only resolves anything at all once the directory it names exists.
     */
    @RequiresReadLock
    private fun changesIncludeResolution(event: VFileEvent): Boolean = when (event) {
        is VFileContentChangeEvent -> false
        // Both put a file in place that exists by now, so it can be asked for its type. The name it was created under
        // is not necessarily the name it ended up with, which is why the file is asked rather than the event.
        is VFileCreateEvent -> event.isDirectory || event.file?.isTableGenFile == true
        is VFileCopyEvent -> event.file.isDirectory || event.findCreatedFile()?.isTableGenFile == true
        // A rename makes the file disappear under its old name and appear under its new one. The file carries its new
        // name by now, leaving the old one to be judged by itself. A "rename" to the same name is how a reparse is
        // requested, see 'FileContentUtilCore.reparseFiles', and changes nothing about the file.
        is VFilePropertyChangeEvent -> event.propertyName == VirtualFile.PROP_NAME &&
                event.oldValue != event.newValue && (event.file.isDirectory || event.file.isTableGenFile ||
                (event.oldValue as String).isTableGenFileName)
        // Deletions and moves. A moved file still exists, a deleted one does not and is only recognizable by the graph
        // having held it.
        else -> event.file?.let {
            it.isDirectory || if (it.isValid) it.isTableGenFile else myFileToNodeMapping.containsKey(it)
        } == true
    }

    /**
     * Brings the graph back in sync with the files it is built from.
     *
     * Resolving the includes of a file needs the include paths of the file's context, which are a property of the graph
     * those includes are part of: a file only resolves anything once it is reachable from a root, and the files it then
     * includes become reachable in turn. The update therefore alternates between deriving every file's context from the
     * graph – a single traversal, see [computeLabeling] – and recomputing the edges of the files whose current edges
     * were resolved against different include paths than their context now provides, until nothing is left to do.
     *
     * A file that merely changed its contents settles in a single round; a root being added takes one round per level
     * of the include chains below it, as each round discovers the files the previous one made reachable.
     *
     * Unless [force] is set, an update whose files another update already drained returns immediately, so that a burst
     * of triggers costs a single pass.
     */
    private suspend fun update(force: Boolean = false) {
        val (pendingFiles, pendingAllFiles) = synchronized(myPendingFiles) {
            val result = myPendingFiles.toSet() to myPendingAllFiles
            myPendingFiles.clear()
            myPendingAllFiles = false
            result
        }
        if (!force && !pendingAllFiles && pendingFiles.isEmpty()) return

        // Files to recompute even if their context did not change. 'null' stands for every file.
        var forced: Set<VirtualFile>? = if (pendingAllFiles) null else pendingFiles

        var round = 0
        while (true) {
            val stale = readAction { collectStaleNodes(forced) }
            if (stale.isEmpty()) break

            if (++round > MAX_ROUNDS) {
                LOGGER.error("Include graph did not settle after $MAX_ROUNDS rounds")
                break
            }
            // Whatever changed on disk has been taken into account by the first round; every further round only exists
            // to catch up with the contexts the previous one changed.
            forced = emptySet()

            applyEdges(stale)
        }

        reparseFilesWithChangedInput()
        gcNodes()
    }

    /**
     * The [TableGenPreprocessorInput] of every file as of the last time it was made to be parsed with it, for every file
     * whose input is not [TableGenPreprocessorInput.EMPTY]. Only accessed while holding [mySingleUpdateLock].
     */
    private val myAppliedInputs = HashMap<VirtualFile, TableGenPreprocessorInput>()

    /**
     * Value of [graphChangedModificationTracker] [myAppliedInputs] was last brought up to date with. The inputs are a
     * function of the graph alone, so they cannot have changed as long as it has not. Only accessed while holding
     * [mySingleUpdateLock].
     */
    private var myAppliedInputsGeneration = -1L

    /**
     * Makes every file whose [TableGenPreprocessorInput] changed since it was last parsed be parsed again, and its
     * stubs be indexed again: the outcome of its preprocessor and therefore its syntax tree depends on the input.
     */
    private suspend fun reparseFilesWithChangedInput() {
        val (generation, changed) = readAction {
            val generation = graphChangedModificationTracker.modificationCount
            if (generation == myAppliedInputsGeneration) return@readAction generation to emptyList()

            generation to (getFilesWithContext() + myAppliedInputs.keys).mapNotNull { file ->
                val input = preprocessorInputOf(file)
                if (input == (myAppliedInputs[file] ?: TableGenPreprocessorInput.EMPTY)) null else file to input
            }
        }
        myAppliedInputsGeneration = generation
        if (changed.isEmpty()) return

        changed.forEach { (file, input) ->
            if (input == TableGenPreprocessorInput.EMPTY) myAppliedInputs.remove(file)
            else myAppliedInputs[file] = input
        }
        // 'reparseFiles' takes the write lock itself, but by blocking the calling thread until it gets it. Taking it
        // here first suspends instead, leaving the inner write action nothing to wait for.
        backgroundWriteAction {
            FileContentUtilCore.reparseFiles(changed.map { it.first }.filter { it.isValid })
        }
    }

    /**
     * Returns every node whose edges disagree with its context, paired with the include paths that context provides.
     * Nodes in [forced] – `null` meaning every node – are returned even if they agree.
     */
    @RequiresReadLock
    private fun collectStaleNodes(forced: Set<VirtualFile>?): List<Pair<FileNode, List<VirtualFile>>> {
        val labeling = this.labeling
        return myFileToNodeMapping.values.mapNotNull { reference ->
            val node = reference.get() ?: return@mapNotNull null

            // A file without a context resolves no includes at all, which is precisely what an empty list of include
            // paths yields, so it needs no special casing. Note that clearing the edges of such a file also matters for
            // the files it used to include: as long as it holds edges to them it keeps them alive.
            val paths = labeling[node.file]?.includePaths.orEmpty()
            if (node.includePaths == paths && !(forced == null || node.file in forced)) return@mapNotNull null

            node to paths
        }
    }

    /**
     * Recomputes and applies the outgoing edges of every node of [stale].
     *
     * Resolving the includes of a file is by far the most expensive part of an update – it reads the file's directives
     * off the preprocessor index and looks each 'include' up in the include paths – so it is done for a whole batch of
     * files at once, in parallel and outside of any write action; only the resulting edges are then applied to the graph
     * in a single write action per batch.
     */
    private suspend fun applyEdges(stale: List<Pair<FileNode, List<VirtualFile>>>) {
        val batches = stale.chunked(BATCH_SIZE)
        reportProgressScope(batches.size) { reporter ->
            batches.map { batch ->
                launch {
                    reporter.itemStep(
                        MyBundle.message("tableGen.progress.updatingContext", batch.first().first.file.name)
                    ) {
                        // Resolving does not look at the graph, only at the file and its include paths, so a graph
                        // change in between this and the write action below cannot invalidate the result. A change to
                        // the include paths themselves is caught by the next round, which finds the node stale again.
                        val resolved = readAction {
                            batch.mapNotNull { (node, paths) ->
                                try {
                                    val directives =
                                        if (paths.isEmpty() || !node.file.isValid || project.isDisposed) emptyList()
                                        else getPreprocessorDirectives(project, node.file)
                                    ResolvedNode(node, paths, resolveIncludes(directives, paths), directives)
                                } catch (e: Throwable) {
                                    // Rethrow cancellations.
                                    rethrowIfControlFlow(e)

                                    LOGGER.error(
                                        "Exception while resolving includes for (${node.file.name}, ${paths.map { it.name }})",
                                        e
                                    )
                                    // Swallow exception to keep on running.
                                    null
                                }
                            }
                        }

                        backgroundWriteAction {
                            var changed = false
                            resolved.forEach { (node, paths, includes, directives) ->
                                val edges = includes.map { (include, file) -> IncludeEdge(include, getOrCreate(file)) }
                                if (node.setOutgoing(edges, paths, directives)) changed = true
                            }
                            if (changed) graphGeneration.update { it + 1 }
                        }
                    }
                }
            }
        }
    }

    private data class ResolvedNode(
        val node: FileNode,
        val paths: List<VirtualFile>,
        val includes: List<Pair<Int, VirtualFile>>,
        val directives: List<TableGenPreprocessorDirective>,
    )

    /**
     * Resolves the 'include' directives among [directives] against [includePaths], dropping the ones that resolve to
     * nothing. Each directive is identified by its index among the 'include' directives, see [IncludeEdge.include].
     */
    @RequiresReadLock
    private fun resolveIncludes(
        directives: List<TableGenPreprocessorDirective>, includePaths: List<VirtualFile>
    ): List<Pair<Int, VirtualFile>> {
        return directives.filterIsInstance<Include>().withIndex().mapNotNull { (index, entry) ->
            val included = includePaths.firstNotNullOfOrNull { path ->
                if (!path.isValid) return@firstNotNullOfOrNull null

                // An 'include' names a TableGen file. Anything else the suffix may name – a directory, which the empty
                // suffix always names, or a file of some other type – is not a match, so the search carries on with the
                // later include paths rather than ending here.
                path.findFileByRelativePath(entry.suffix)?.takeIf { it.isTableGenFile }
            } ?: return@mapNotNull null

            index to included
        }
    }

    /**
     * Drops the mapping of every node that has been garbage collected.
     *
     * Only nodes that have actually been collected end up in [myCollectedNodes], making this proportional to the number
     * of dead nodes rather than to the size of the graph. In particular, the common case of nothing having been
     * collected does not take a write action at all.
     */
    private suspend fun gcNodes() {
        val collected = generateSequence { myCollectedNodes.poll() }.filterIsInstance<NodeReference>().toList()
        if (collected.isEmpty()) return

        backgroundWriteAction {
            // Removal is conditional on the reference still being the mapped one so that a node recreated for the same
            // file in the meantime survives.
            collected.forEach { myFileToNodeMapping.remove(it.file, it) }
        }
    }

    private fun getOrCreate(vf: VirtualFile): FileNode {
        var node: FileNode? = null
        // 'compute' rather than 'computeIfAbsent' as the mapping may still hold a reference whose node has been
        // collected but which 'gcNodes' has not gotten around to removing yet.
        myFileToNodeMapping.compute(vf) { file, reference ->
            node = reference?.get()
            if (node != null) return@compute reference

            val created = FileNode(file)
            node = created
            NodeReference(created, file, myCollectedNodes)
        }
        // Kotlin doesn't know that the compute method is a crossinline lambda and therefore can't prove that node will
        // never be null due to concurrent access.
        return checkNotNull(node) { "'compute' did not run its remapping function for ${vf.url}" }
    }

    @RequiresReadLock
    private fun getNodeFor(vf: VirtualFile): FileNode? {
        if (!vf.isTableGenFile) return null

        return myFileToNodeMapping[vf]?.get()
    }

    init {
        // Refresh the edges of a file if its contents change.
        //
        // Note that this deliberately listens for document and VFS changes rather than for Psi changes: a file's
        // include directives are read off its document or off the preprocessor index, neither of which requires the
        // file's Psi to be loaded. Psi change events are only ever fired for files whose Psi someone has parsed, so
        // listening for those would miss every file the user has not opened.
        EditorFactory.getInstance().eventMulticaster.addDocumentListener(object : DocumentListener {
            override fun documentChanged(event: DocumentEvent) {
                val vf = FileDocumentManager.getInstance().getFile(event.document) ?: return
                if (!vf.isTableGenFile) return

                scheduleUpdateOf(listOf(vf))
            }
        }, this)

        // Documents only cover files that are being edited. Files changing on disk – e.g. by being saved or by a
        // version control operation – have to be picked up as well, as does the file tree itself changing shape.
        //
        // The graph only has to catch up with these eventually, which is why this listens for changes that have already
        // been applied rather than preparing for ones that are about to be.
        ApplicationManager.getApplication().messageBus.connect(this)
            .subscribe(VirtualFileManager.VFS_CHANGES, object : BulkFileListener {
                override fun after(events: List<VFileEvent>) = scheduleUpdateAfter(events)
            })

        cs.launch(start = CoroutineStart.UNDISPATCHED) {
            project.service<CompilationCommands>().flow.collect { state ->
                updatesInFlight.update { it + 1 }
                try {
                    // Starting undispatched guarantees being subscribed once the constructor returns, but also means
                    // that commands that already exist get here on the thread creating the service. That thread may hold
                    // a read lock, within which 'readAndBackgroundWriteAction' must not be called and throws. Continue
                    // on a thread of the dispatcher instead, which never holds one.
                    yield()

                    mySingleUpdateLock.withLock {
                        withBackgroundProgress(project, MyBundle.message("tableGen.progress.updatingContexts")) {
                            val startTime = System.nanoTime()

                            readAndBackgroundWriteAction {
                                // A command naming something that is not TableGen source cannot be a root: the graph
                                // would have nothing to read the includes of. Answering that may read the file, which
                                // is why it happens under a read lock rather than inside the write action.
                                val roots = state.map.filterKeys { it.isTableGenFile }

                                writeAction {
                                    // The order of the compile commands is the priority of the roots they yield.
                                    myRoots = roots.map { (file, paths) -> Root(getOrCreate(file), paths.paths) }
                                    myRootsByFile = myRoots.associateBy { it.node.file }
                                    graphGeneration.update { it + 1 }
                                }
                            }
                            // Every file's context may have changed, so the graph has to be walked even if nothing was
                            // scheduled for recomputation.
                            update(force = true)

                            LOGGER.info(
                                "Updating contexts after compile commands change took " +
                                        "${(System.nanoTime() - startTime) / 1.0e9} seconds for " +
                                        "${state.map.size} compile command(s)"
                            )
                        }
                        finishedCompileCommands.emit(state)
                    }
                } catch (e: Throwable) {
                    // Rethrow cancellations.
                    rethrowIfControlFlow(e)

                    LOGGER.error("exception thrown during compilation command update", e)
                } finally {
                    updatesInFlight.update { it - 1 }
                }
            }
        }
    }
}
