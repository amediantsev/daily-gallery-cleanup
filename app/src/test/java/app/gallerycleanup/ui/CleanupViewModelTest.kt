package app.gallerycleanup.ui

import app.gallerycleanup.core.MediaItem
import app.gallerycleanup.core.ReviewProgress
import app.gallerycleanup.data.ProgressStore
import app.gallerycleanup.media.MediaSource
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CleanupViewModelTest {
    private class Gallery : MediaSource {
        var files = listOf<MediaItem>()
        var trash = listOf<MediaItem>()
        var unreadable = false
        override suspend fun addedSince(sec: Long): List<MediaItem> {
            if (unreadable) throw IOException("gallery is restarting")
            return files.filter { it.addedSec >= sec }
        }
        override suspend fun trashed() = trash

        /** What Android does when the owner confirms [request]. */
        fun confirm(request: SystemRequest) {
            val (from, to) = if (request.toTrash) files to trash else trash to files
            val moved = from.filter { it.uri in request.uris }
            if (request.toTrash) { files = from - moved.toSet(); trash = to + moved }
            else { trash = from - moved.toSet(); files = to + moved }
        }
    }

    private class Store(override var progress: ReviewProgress) : ProgressStore

    private val start = ReviewProgress(1_000, 1_000, emptyMap())
    private val gallery = Gallery()
    private val store = Store(start)

    private fun item(addedSec: Long, size: Long = 10) =
        MediaItem("uri:$addedSec", addedSec, size, isVideo = false, durationMs = null)

    private fun viewModel(vararg files: MediaItem): CleanupViewModel {
        gallery.files = files.toList()
        return CleanupViewModel(gallery, store, nowSec = { 50_000 }).also { it.refresh() }
    }

    private fun CleanupViewModel.confirm() {
        gallery.confirm(request.value!!)
        onRequestResult(true)
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun keepAllFinishesWithoutASystemRequest() {
        val vm = viewModel(item(2_000), item(3_000))
        vm.finishReview()
        assertNull(vm.request.value)
        assertEquals(3_000, store.progress.reviewedUpToSec)
        assertEquals(emptyList<MediaItem>(), vm.review.value.items)
        assertEquals(Done(0, 0), vm.review.value.lastDone)
    }

    @Test
    fun trashMovesProgressOnlyAfterConfirmation() {
        val vm = viewModel(item(2_000, size = 7), item(3_000))
        vm.toggle("uri:2000")
        vm.finishReview()
        assertEquals(listOf("uri:2000"), vm.request.value!!.uris)
        assertTrue(vm.request.value!!.toTrash)
        assertEquals(start, store.progress)
        vm.confirm()
        assertNull(vm.request.value)
        assertEquals(3_000, store.progress.reviewedUpToSec)
        assertEquals(Done(1, 7), vm.review.value.lastDone)
        assertEquals(emptyList<MediaItem>(), vm.review.value.items)
    }

    @Test
    fun declineChangesNothing() {
        val vm = viewModel(item(2_000), item(3_000))
        vm.toggle("uri:2000")
        vm.finishReview()
        vm.onRequestResult(false)
        assertNull(vm.request.value)
        assertEquals(start, store.progress)
        assertEquals(listOf(item(3_000), item(2_000)), vm.review.value.items)
        assertEquals(setOf("uri:2000"), vm.review.value.marked)
        assertNull(vm.review.value.lastDone)
    }

    @Test
    fun fileArrivingWhileDialogIsOpenIsOfferedNext() {
        val vm = viewModel(item(2_000))
        vm.toggle("uri:2000")
        vm.finishReview()
        gallery.files += item(2_500)
        vm.refresh() // the app comes back to the front
        vm.confirm()
        assertEquals(listOf(item(2_500)), vm.review.value.items)
    }

    @Test
    fun largeCleanupIsSplit() {
        val vm = viewModel(*Array(4_500) { item(2_000L + it) })
        vm.toggleAll()
        vm.finishReview()
        val sizes = mutableListOf<Int>()
        while (vm.request.value != null) {
            assertEquals(start, store.progress)
            sizes += vm.request.value!!.uris.size
            vm.confirm()
        }
        assertEquals(listOf(2_000, 2_000, 500), sizes)
        assertEquals(6_499, store.progress.reviewedUpToSec)
        assertEquals(Done(4_500, 45_000), vm.review.value.lastDone)
    }

    @Test
    fun secondBatchDeclined() {
        val vm = viewModel(*Array(2_100) { item(2_000L + it) })
        vm.toggleAll()
        vm.finishReview()
        vm.confirm()
        vm.onRequestResult(false)
        assertEquals(start, store.progress)
        assertEquals(100, vm.review.value.items.size)
        assertEquals(vm.review.value.items.map { it.uri }.toSet(), vm.review.value.marked)
    }

    @Test
    fun markedFileDeletedElsewhere() {
        val vm = viewModel(item(2_000), item(3_000))
        vm.toggleAll()
        gallery.files -= item(2_000)
        vm.finishReview()
        assertEquals(listOf("uri:3000"), vm.request.value!!.uris)
        vm.confirm()
        assertEquals(Done(1, 10), vm.review.value.lastDone)
    }

    @Test
    fun refreshKeepsMarksOfRemainingFiles() {
        val vm = viewModel(item(2_000), item(3_000))
        vm.toggleAll()
        gallery.files = listOf(item(3_000), item(4_000))
        vm.refresh()
        assertEquals(setOf("uri:3000"), vm.review.value.marked)
        assertFalse(vm.review.value.loading)
    }

    @Test
    fun toggleAllMarksThenClears() {
        val vm = viewModel(item(2_000), item(3_000))
        vm.toggle("uri:2000")
        vm.toggleAll()
        assertEquals(setOf("uri:2000", "uri:3000"), vm.review.value.marked)
        vm.toggleAll()
        assertEquals(emptySet<String>(), vm.review.value.marked)
    }

    @Test
    fun eachRequestIsLaunchedOnce() {
        val vm = viewModel(item(2_000))
        vm.toggleAll()
        vm.finishReview()
        val request = vm.request.value!!
        assertTrue(vm.claim(request))
        assertFalse("a rotated screen must not ask again", vm.claim(request))
    }

    @Test
    fun restoreSendsSelectedAndRefreshes() {
        gallery.trash = listOf(item(1_500), item(1_600))
        val vm = viewModel()
        vm.refreshTrash()
        vm.toggleTrash("uri:1500")
        vm.restoreSelected()
        assertEquals(listOf("uri:1500"), vm.request.value!!.uris)
        assertFalse(vm.request.value!!.toTrash)
        vm.confirm()
        assertNull(vm.request.value)
        assertEquals(listOf(item(1_600)), vm.trash.value.items)
        assertEquals(emptySet<String>(), vm.trash.value.selected)
    }

    @Test
    fun restoringClearsTheSummaryOfTheLastReview() {
        val vm = viewModel(item(2_000))
        vm.toggleAll()
        vm.finishReview()
        vm.confirm()
        assertEquals(Done(1, 10), vm.review.value.lastDone)
        vm.refreshTrash()
        vm.toggleTrash("uri:2000")
        vm.restoreSelected()
        vm.confirm()
        assertNull("the file is no longer in the trash", vm.review.value.lastDone)
    }

    @Test
    fun confirmedFileThatDidNotMoveKeepsTheReviewOpen() {
        val vm = viewModel(item(2_000), item(3_000), item(4_000))
        vm.toggle("uri:2000")
        vm.toggle("uri:3000")
        vm.finishReview()
        gallery.files -= item(2_000) // Android says OK although it could not move uri:3000
        vm.onRequestResult(true)
        assertEquals(start, store.progress)
        assertEquals(listOf(item(4_000), item(3_000)), vm.review.value.items)
        assertEquals(setOf("uri:3000"), vm.review.value.marked)
        assertNull(vm.review.value.lastDone)
        assertEquals(Failure.CHANGE, vm.failures.tryReceive().getOrNull())
    }

    @Test
    fun unreadableGalleryIsNotShownAsClean() {
        val vm = viewModel(item(2_000))
        vm.toggleAll()
        gallery.unreadable = true
        vm.refresh()
        assertEquals(listOf(item(2_000)), vm.review.value.items)
        assertEquals(setOf("uri:2000"), vm.review.value.marked)
        assertEquals(Failure.READ, vm.failures.tryReceive().getOrNull())
    }

    @Test
    fun unreadableGalleryDoesNotFinishTheReview() {
        val vm = viewModel(item(2_000))
        vm.toggleAll()
        gallery.unreadable = true
        vm.finishReview()
        assertNull(vm.request.value)
        assertEquals(start, store.progress)
        assertEquals(Failure.READ, vm.failures.tryReceive().getOrNull())
        gallery.unreadable = false
        vm.finishReview()
        assertEquals(listOf("uri:2000"), vm.request.value!!.uris)
    }
}
