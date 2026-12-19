package app.gallerycleanup.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gallerycleanup.core.MediaItem
import app.gallerycleanup.data.ProgressStore
import app.gallerycleanup.media.MediaSource
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the last finished review moved to the trash. */
data class Done(val count: Int, val bytes: Long)

data class ReviewState(
    val loading: Boolean = true,
    val items: List<MediaItem> = emptyList(),
    val marked: Set<String> = emptySet(),
    val lastDone: Done? = null,
)

data class TrashState(
    val loading: Boolean = true,
    val items: List<MediaItem> = emptyList(),
    val selected: Set<String> = emptySet(),
)

/** Files to move to the trash, or out of it, that Android must ask the owner about. */
data class SystemRequest(val id: Int, val uris: List<String>, val toTrash: Boolean)

/** What to tell the owner: files could not be changed, or the gallery could not be read. */
enum class Failure { CHANGE, READ }

class CleanupViewModel(
    private val source: MediaSource,
    private val store: ProgressStore,
    private val nowSec: () -> Long,
) : ViewModel() {
    private val _review = MutableStateFlow(ReviewState())
    val review: StateFlow<ReviewState> = _review.asStateFlow()

    private val _trash = MutableStateFlow(TrashState())
    val trash: StateFlow<TrashState> = _trash.asStateFlow()

    private val _request = MutableStateFlow<SystemRequest?>(null)
    val request: StateFlow<SystemRequest?> = _request.asStateFlow()

    private val _failures = Channel<Failure>(Channel.CONFLATED)
    val failures: ReceiveChannel<Failure> = _failures

    /** The batches still to send, and what to do once Android has confirmed all of them. */
    private class Work(val batches: List<List<String>>, val toTrash: Boolean, val onAllConfirmed: suspend () -> Unit)

    private var work: Work? = null
    private var lastRequestId = 0
    private var claimedRequestId = 0
    private var starting: Job? = null
    private var loadingReview: Job? = null
    private var loadingTrash: Job? = null

    fun refresh() {
        loadingReview?.cancel()
        loadingReview = launchReading {
            val found = source.addedSince(store.progress.queryFromSec)
            val items = store.progress.pending(found)
            _review.update { it.copy(loading = false, items = items, marked = it.marked.keepOnly(items)) }
        }
    }

    fun toggle(uri: String) = _review.update { it.copy(marked = it.marked.toggled(uri)) }

    fun toggleAll() = _review.update {
        it.copy(marked = if (it.marked.size == it.items.size) emptySet() else it.items.uris())
    }

    fun finishReview() = startWork {
        val shown = _review.value.items
        val marked = _review.value.marked
        // Another app may have deleted some of the marked files while the grid was open.
        val present = source.addedSince(store.progress.queryFromSec).uris()
        val toTrash = shown.filter { it.uri in marked && it.uri in present }
        Work(toTrash.batches(), toTrash = true) {
            // Android's OK means "the owner agreed"; a file can still fail to move. Counting it as
            // reviewed would keep it for good without ever offering it again.
            val left = source.addedSince(store.progress.queryFromSec).uris()
            if (toTrash.any { it.uri in left }) {
                _failures.trySend(Failure.CHANGE)
            } else {
                store.progress = store.progress.finish(shown, nowSec())
                _review.update {
                    it.copy(
                        items = emptyList(),
                        marked = emptySet(),
                        lastDone = Done(toTrash.size, toTrash.sumOf(MediaItem::sizeBytes)),
                    )
                }
            }
        }
    }

    fun refreshTrash() {
        loadingTrash?.cancel()
        loadingTrash = launchReading {
            val items = source.trashed()
            _trash.update { it.copy(loading = false, items = items, selected = it.selected.keepOnly(items)) }
        }
    }

    fun toggleTrash(uri: String) = _trash.update { it.copy(selected = it.selected.toggled(uri)) }

    fun restoreSelected() = startWork {
        val selected = _trash.value.selected
        Work(source.trashed().filter { it.uri in selected }.batches(), toTrash = false) {
            // "In the trash: 2 files" would no longer be true.
            _review.update { it.copy(lastDone = null) }
        }
    }

    /** True once per request, so a screen rebuilt after a rotation does not ask Android again. */
    fun claim(request: SystemRequest): Boolean {
        val isNew = request.id != claimedRequestId
        claimedRequestId = request.id
        return isNew
    }

    fun onRequestResult(ok: Boolean) {
        launchReading {
            val current = work
            when {
                current == null -> Unit // the app was restarted while the dialog was open
                ok -> next(Work(current.batches.drop(1), current.toTrash, current.onAllConfirmed))
                else -> stopWork()
            }
        }.invokeOnCompletion {
            refresh()
            refreshTrash()
        }
    }

    /** Android refused the request itself, without asking the owner. */
    fun onRequestFailed() {
        _failures.trySend(Failure.CHANGE)
        onRequestResult(false)
    }

    private fun startWork(prepare: suspend () -> Work) {
        if (work != null || starting?.isActive == true) return
        starting = launchReading {
            next(prepare())
            if (work == null) refresh()
        }
    }

    private suspend fun next(next: Work) {
        if (next.batches.isEmpty()) {
            try {
                next.onAllConfirmed()
            } finally {
                stopWork()
            }
        } else {
            work = next
            _request.value = SystemRequest(++lastRequestId, next.batches.first(), next.toTrash)
        }
    }

    private fun stopWork() {
        work = null
        _request.value = null
    }

    /** Runs [block]; if the gallery cannot be read, what is on the screen stays and the owner is told. */
    private fun launchReading(block: suspend () -> Unit): Job = viewModelScope.launch {
        try {
            block()
        } catch (e: IOException) {
            _failures.trySend(Failure.READ)
        }
    }

    private fun List<MediaItem>.uris() = mapTo(mutableSetOf(), MediaItem::uri)
    private fun List<MediaItem>.batches() = map(MediaItem::uri).chunked(MAX_FILES_PER_REQUEST)
    private fun Set<String>.toggled(uri: String) = if (uri in this) this - uri else this + uri
    private fun Set<String>.keepOnly(items: List<MediaItem>) = intersect(items.uris())

    private companion object {
        /** Android's limit for one trash request. */
        const val MAX_FILES_PER_REQUEST = 2_000
    }
}
