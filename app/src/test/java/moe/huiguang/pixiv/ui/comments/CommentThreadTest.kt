package moe.huiguang.pixiv.ui.comments

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.model.CommentPage
import moe.huiguang.pixiv.data.model.CommentUser
import moe.huiguang.pixiv.data.model.PixivComment
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentThreadTest {
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val accounts = MutableStateFlow<String?>("1")
    private val root = PixivComment("10", "Original", "", CommentUser("2", "Artist"), hasReplies = true)
    private val newer = PixivComment("20", "Newer", "", CommentUser("3", "Reader"))

    @After fun finish() = scope.cancel()

    @Test fun `first comment entry requests focus once without waiting for a response`() {
        val page = CompletableDeferred<CommentPage>()
        val vm = CommentsViewModel(accounts, { _, _ -> page.await() }, scope, initialCompose = true)
        assertTrue(vm.uiState.value.focusComposer)
        vm.focusHandled()
        page.complete(CommentPage())
        vm.refresh()
        assertFalse(vm.uiState.value.focusComposer)
        assertNull(vm.uiState.value.replyTo)
    }

    @Test fun `retry resolves the preview reply only if the user has not cancelled it`() {
        for (cancel in listOf(false, true)) {
            var calls = 0
            val vm = CommentsViewModel(accounts, { _, _ ->
                if (++calls == 1) throw java.net.SocketTimeoutException()
                CommentPage(listOf(newer, root))
            }, scope, initialReplyId = "10")
            assertEquals("10", vm.uiState.value.pendingReplyId)
            vm.uiState.value.draft.setTextAndPlaceCursorAtEnd("Draft")
            vm.submit()
            assertEquals(R.string.comments_no_target, vm.uiState.value.notice?.label)
            if (cancel) vm.cancelReply()
            vm.retry(null)
            assertNull(vm.uiState.value.pendingReplyId)
            assertEquals(if (cancel) null else "10", vm.uiState.value.replyTo?.id)
            assertEquals(!cancel, vm.uiState.value.focusComposer)
        }
    }

    @Test fun `revisiting or collapsing a thread keeps its loaded pages until refresh`() {
        val firstPage = CompletableDeferred<CommentPage>()
        val reads = mutableListOf<Pair<String, String?>>()
        val vm = CommentsViewModel(accounts, { cursor, parent ->
            if (parent == null) CommentPage(listOf(root, newer))
            else {
                reads += parent to cursor
                if (cursor == null) firstPage.await() else CommentPage(listOf(newer.copy(id = "12")))
            }
        }, scope)
        vm.ensureReplies("20")
        vm.ensureReplies("10")
        vm.ensureReplies("10")
        firstPage.complete(CommentPage(listOf(newer.copy(id = "11")), "next"))
        assertTrue(vm.uiState.value.expanded.isEmpty())
        vm.toggleReplies("10")
        vm.more("10")
        vm.toggleReplies("10")
        vm.ensureReplies("10")
        assertEquals(listOf("10" to null, "10" to "next"), reads)
        assertTrue(vm.uiState.value.expanded.isEmpty())
        assertEquals(listOf("11", "12"), vm.uiState.value.list("10").items.map { it.id })
        vm.toggleReplies("10")
        assertTrue("10" in vm.uiState.value.expanded)
        vm.refresh()
        assertTrue(vm.uiState.value.replies.isEmpty())
        assertTrue(vm.uiState.value.expanded.isEmpty())
    }

    @Test fun `detail reply targets the selected author even when a newer post arrives`() {
        val vm = CommentsViewModel(accounts, { _, _ -> CommentPage(listOf(newer, root)) }, scope,
            initialReplyId = "10", initialCompose = true,
        )
        assertEquals(CommentTarget("10", "10", "Artist"), vm.uiState.value.replyTo)
        assertTrue(vm.uiState.value.focusComposer)
        vm.focusHandled()
        vm.refresh()
        assertFalse(vm.uiState.value.focusComposer)
        accounts.value = "4"
        assertNull(vm.uiState.value.replyTo)
        assertFalse(vm.uiState.value.focusComposer)
    }

    @Test fun `pending and missing preview targets cannot turn a reply into a top level post`() {
        val firstPage = CompletableDeferred<CommentPage>()
        val vm = CommentsViewModel(accounts, { _, _ -> firstPage.await() }, scope,
            initialReplyId = "10", initialCompose = true,
        )
        vm.uiState.value.draft.setTextAndPlaceCursorAtEnd("Draft")
        vm.submit()
        assertEquals(R.string.comments_no_target, vm.uiState.value.notice?.label)
        firstPage.complete(CommentPage(listOf(newer)))
        vm.dismissNotice()
        vm.submit()
        assertEquals(R.string.comments_no_target, vm.uiState.value.notice?.label)
        assertEquals("Draft", vm.uiState.value.draft.text.toString())
        assertFalse(vm.uiState.value.focusComposer)
    }
}
