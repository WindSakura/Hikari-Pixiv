package moe.huiguang.pixiv.ui.comments

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.model.CommentEmoji
import moe.huiguang.pixiv.data.model.CommentPage
import moe.huiguang.pixiv.data.model.CommentStamp
import moe.huiguang.pixiv.data.model.CommentUser
import moe.huiguang.pixiv.data.model.CommentWriteResult
import moe.huiguang.pixiv.data.model.PixivComment
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentStampTest {
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val accounts = MutableStateFlow<String?>("1")
    private val root = PixivComment("10", "Hello", "", CommentUser("2", "Artist"), hasReplies = true)
    private val child = PixivComment("11", "Hi", "", CommentUser("1", "Reader"), parentCommentId = "10", isOwn = true)
    private val stamp = CommentStamp(7, "https://i.pximg.net/7.png")
    private val other = CommentStamp(8, "https://i.pximg.net/8.png")
    private data class Post(val text: String, val parent: String?, val account: String, val stampId: Int?)
    private val sent = mutableListOf<Post>()

    @After fun finish() = scope.cancel()

    private fun model(result: suspend () -> CommentWriteResult = { CommentWriteResult.Success() }) =
        CommentsViewModel(
            accounts, { _, parent -> CommentPage(listOf(if (parent == null) root else child)) }, scope,
            post = { text, parent, account, stampId ->
                sent += Post(text, parent, account, stampId)
                result()
            },
            delete = { _, _ -> CommentWriteResult.Success() },
        )

    @Test fun `catalog failure allows a retry and reopening reuses the loaded stamps`() {
        var loads = 0
        val vm = CommentsViewModel(accounts, { _, _ -> CommentPage() }, scope, fetchStamps = {
            if (++loads == 1) throw java.net.SocketTimeoutException()
            listOf(stamp, other)
        })
        vm.loadStamps()
        assertTrue(vm.uiState.value.stampsFailed)
        vm.loadStamps()
        vm.loadStamps()
        assertFalse(vm.uiState.value.stampsFailed)
        assertEquals(listOf(stamp, other), vm.uiState.value.stamps)
        assertEquals(2, loads)
    }

    @Test fun `reopening the picker during a request does not duplicate it or leak results across accounts`() {
        val pending = CompletableDeferred<List<CommentStamp>>()
        var loads = 0
        val vm = CommentsViewModel(accounts, { _, _ -> CommentPage() }, scope, fetchStamps = {
            if (++loads == 1) pending.await() else listOf(other)
        })
        vm.loadStamps()
        vm.loadStamps()
        assertEquals(1, loads)
        accounts.value = "3"
        vm.loadStamps()
        pending.complete(listOf(stamp))
        assertEquals(listOf(other), vm.uiState.value.stamps)
    }

    @Test fun `selecting and clearing a stamp does not send and a stamp alone needs explicit submission`() {
        val vm = model()
        vm.selectStamp(stamp)
        assertEquals(stamp, vm.uiState.value.stamp)
        vm.selectStamp(null)
        vm.submit()
        vm.selectStamp(other)
        assertTrue(sent.isEmpty())
        vm.submit()
        vm.submit()
        assertEquals(listOf(Post("", null, "1", 8)), sent)
        assertNull(vm.uiState.value.stamp)
    }

    @Test fun `rejected mixed reply retains its text stamp and nested destination until success`() {
        val vm = model { if (sent.size == 1) CommentWriteResult.Failure(403) else CommentWriteResult.Success() }
        vm.ensureReplies("10")
        vm.reply("10", "11")
        vm.uiState.value.draft.setTextAndPlaceCursorAtEnd("Hi 😊")
        vm.selectStamp(stamp)
        vm.submit()
        assertEquals("Hi 😊", vm.uiState.value.draft.text.toString())
        assertEquals(stamp, vm.uiState.value.stamp)
        assertEquals("11", vm.uiState.value.replyTo?.id)
        vm.submit()
        assertEquals(List(2) { Post("Hi 😊", "11", "1", 7) }, sent)
        assertTrue(vm.uiState.value.draft.text.isEmpty())
        assertNull(vm.uiState.value.stamp)
        assertNull(vm.uiState.value.replyTo)
    }

    @Test fun `uncertain sends require confirmation only for the same stamp`() {
        val vm = model { if (sent.size == 1) CommentWriteResult.Unknown else CommentWriteResult.Success() }
        vm.selectStamp(stamp)
        vm.submit()
        assertEquals(stamp, vm.uiState.value.stamp)
        vm.selectStamp(other)
        vm.submit()
        vm.selectStamp(stamp)
        vm.submit()
        assertEquals(listOf(7, 8), sent.map { it.stampId })
        assertTrue(vm.uiState.value.confirmation is CommentConfirmation.Resend)
        vm.confirm()
        assertEquals(listOf(7, 8, 7), sent.map { it.stampId })
        assertNull(vm.uiState.value.stamp)
    }

    @Test fun `switching accounts cancels the stamp post and discards the selection`() {
        val response = CompletableDeferred<CommentWriteResult>()
        var stopped = false
        val vm = model { try { response.await() } finally { stopped = true } }
        vm.selectStamp(stamp)
        vm.submit()
        vm.submit()
        assertTrue(vm.uiState.value.busy)
        accounts.value = "3"
        assertTrue(stopped)
        response.complete(CommentWriteResult.Success())
        vm.submit()
        assertFalse(vm.uiState.value.busy)
        assertNull(vm.uiState.value.stamp)
        assertEquals(listOf(Post("", null, "1", 7)), sent)
    }

    @Test fun `attached stamp does not bypass the Unicode code point limit`() {
        val vm = model()
        val allowed = "😊".repeat(140)
        vm.selectStamp(stamp)
        vm.uiState.value.draft.setTextAndPlaceCursorAtEnd(allowed + "!")
        vm.submit()
        assertTrue(sent.isEmpty())
        assertEquals(stamp, vm.uiState.value.stamp)
        vm.uiState.value.draft.setTextAndPlaceCursorAtEnd(allowed)
        vm.submit()
        assertEquals(listOf(Post(allowed, null, "1", 7)), sent)
    }

    @Test fun `deleting the reply target cannot convert a stamp into a top level post`() {
        val vm = model()
        vm.ensureReplies("10")
        vm.reply("10", "11")
        vm.selectStamp(stamp)
        vm.requestDelete("10", "11")
        vm.confirm()
        vm.submit()
        assertTrue(sent.isEmpty())
        assertEquals(R.string.comments_no_target, vm.uiState.value.notice?.label)
        assertEquals(stamp, vm.uiState.value.stamp)
        vm.cancelReply()
        vm.submit()
        assertEquals(listOf(Post("", null, "1", 7)), sent)
    }

    @Test fun `official emoji catalog retries after failure and isolates stale account loads`() {
        val emojiA = CommentEmoji("(normal)", "https://s.pximg.net/common/images/emoji/101.png")
        val emojiB = CommentEmoji("(surprise)", "https://s.pximg.net/common/images/emoji/102.png")
        val pending = CompletableDeferred<List<CommentEmoji>>()
        var loads = 0
        val vm = CommentsViewModel(accounts, { _, _ -> CommentPage() }, scope, fetchEmojis = {
            when (++loads) {
                1 -> throw java.net.SocketTimeoutException()
                2 -> pending.await()
                else -> listOf(emojiB)
            }
        })
        assertTrue(vm.uiState.value.emojisFailed)
        vm.loadEmojis()
        assertFalse(vm.uiState.value.emojisFailed)
        accounts.value = "3"
        pending.complete(listOf(emojiA))
        assertEquals(listOf(emojiB), vm.uiState.value.emojis)
        assertEquals(mapOf("(surprise)" to "https://s.pximg.net/common/images/emoji/102.png"), vm.uiState.value.emojiMap)
        vm.loadEmojis()
        assertEquals(3, loads)
    }
}
