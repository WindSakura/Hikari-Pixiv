package moe.huiguang.pixiv.ui.comments

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import moe.huiguang.pixiv.data.model.CommentPage
import moe.huiguang.pixiv.data.model.CommentUser
import moe.huiguang.pixiv.data.model.PixivComment
import moe.huiguang.pixiv.data.net.PixivException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentsViewModelTest {
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val accounts = MutableStateFlow<String?>("1")
    private fun row(id: String) = PixivComment(id, "Hello", "", CommentUser("2", "Artist"))

    @After fun finish() = scope.cancel()

    @Test fun `guest does not fetch and sign in can return an empty list`() {
        accounts.value = null
        var calls = 0
        val vm = CommentsViewModel(accounts, { _, _ -> calls++; CommentPage(total = 0) }, scope)
        assertTrue(vm.uiState.value.loginRequired)
        assertEquals(0, calls)
        accounts.value = "1"
        assertEquals(1, calls)
        assertFalse(vm.uiState.value.loginRequired)
        assertEquals(0, vm.uiState.value.main.total)
        assertNull(vm.uiState.value.main.error)
    }

    @Test fun `failed next page waits for manual retry and merges by id`() {
        val cursors = mutableListOf<String?>()
        val vm = CommentsViewModel(accounts, { cursor, _ ->
            cursors += cursor
            when (cursors.size) {
                1 -> CommentPage(listOf(row("10")), "second", 2)
                2 -> throw PixivException("rate limited", 429)
                else -> CommentPage(listOf(row("10"), row("11")))
            }
        }, scope)
        vm.more()
        vm.more()
        assertEquals("429", vm.uiState.value.main.error)
        assertEquals(listOf(row("10")), vm.uiState.value.main.items)
        vm.retry(null)
        assertEquals(listOf(null, "second", "second"), cursors)
        assertEquals(listOf(row("10"), row("11")), vm.uiState.value.main.items)
        assertEquals(2, vm.uiState.value.main.total)
        assertNull(vm.uiState.value.main.next)
    }

    @Test fun `independent reply cursors and stale account jobs cannot replace new pages`() {
        val late = CompletableDeferred<CommentPage>()
        val vm = CommentsViewModel(accounts, { cursor, parent ->
            when {
                accounts.value == "2" -> CommentPage(listOf(row("99")))
                parent == null -> CommentPage(listOf(row("10"), row("20")), "next")
                parent == "20" -> late.await()
                cursor == null -> CommentPage(listOf(row("11")), "r2")
                else -> CommentPage(listOf(row("12")))
            }
        }, scope)
        vm.toggleReplies("10")
        vm.toggleReplies("20")
        vm.more("10")
        assertEquals(2, vm.uiState.value.list("10").items.size)
        assertEquals("next", vm.uiState.value.main.next)
        accounts.value = "2"
        late.complete(CommentPage(listOf(row("21"))))
        assertTrue(vm.uiState.value.replies.isEmpty())
        assertEquals(listOf(row("99")), vm.uiState.value.main.items)
    }

    @Test fun `refresh failure retains visible rows and retries from the first page`() {
        var attempts = 0
        val vm = CommentsViewModel(accounts, { cursor, _ ->
            assertNull(cursor)
            if (++attempts == 2) throw java.net.SocketTimeoutException()
            CommentPage(listOf(row(attempts.toString())), "more")
        }, scope)
        vm.refresh()
        assertEquals("timeout", vm.uiState.value.main.error)
        assertEquals("1", vm.uiState.value.main.items.single().id)
        vm.retry(null)
        assertEquals("3", vm.uiState.value.main.items.single().id)
    }

    @Test fun `nested replies render oldest first across pages and keep newly posted reply at bottom`() {
        val newest = PixivComment("30", "newest", "2026-03-01T12:00:00+09:00", CommentUser("2", "A"), parentCommentId = "10")
        val middle = PixivComment("20", "middle", "2026-03-01T11:00:00+09:00", CommentUser("2", "B"), parentCommentId = "10")
        val oldest = PixivComment("11", "oldest", "2026-03-01T10:00:00+09:00", CommentUser("2", "C"), parentCommentId = "10")
        val posted = PixivComment("40", "posted", "2026-03-01T13:00:00+09:00", CommentUser("1", "Me"), parentCommentId = "10")
        val vm = CommentsViewModel(
            accounts = accounts,
            fetch = { cursor, parent ->
                when {
                    parent == null -> CommentPage(listOf(row("10")))
                    cursor == null -> CommentPage(listOf(newest, middle), nextCursor = "r2")
                    else -> CommentPage(listOf(oldest))
                }
            },
            scopeOverride = scope,
            post = { _, _, _, _ -> moe.huiguang.pixiv.data.model.CommentWriteResult.Success(posted) },
        )
        vm.toggleReplies("10")
        assertEquals(listOf("20", "30"), vm.uiState.value.list("10").items.map { it.id })
        vm.more("10")
        assertEquals(listOf("11", "20", "30"), vm.uiState.value.list("10").items.map { it.id })

        vm.reply(rootId = "10", id = "10")
        vm.uiState.value.draft.edit { replace(0, length, "hi") }
        vm.submit()
        assertEquals(listOf("11", "20", "30", "40"), vm.uiState.value.list("10").items.map { it.id })
    }

    @Test fun `disabled comments from init suppress compose and block replies while allowing read`() {
        val vm = CommentsViewModel(
            accounts = accounts,
            fetch = { _, _ -> CommentPage(listOf(row("10")), commentsDisabled = true) },
            scopeOverride = scope,
            initialReplyId = "10",
            initialCompose = true,
            initialCommentsDisabled = true,
        )
        assertTrue(vm.uiState.value.commentsDisabled)
        assertFalse(vm.uiState.value.canWrite)
        assertFalse(vm.uiState.value.focusComposer)
        assertNull(vm.uiState.value.replyTo)
        assertEquals(listOf("10"), vm.uiState.value.main.items.map { it.id })
        vm.reply(rootId = "10", id = "10")
        assertNull(vm.uiState.value.replyTo)
    }

    @Test fun `disabled result on page load or write disables composer and clears reply target`() {
        var pageDisabled = false
        val vm = CommentsViewModel(
            accounts = accounts,
            fetch = { _, _ -> CommentPage(listOf(row("10")), commentsDisabled = pageDisabled) },
            scopeOverride = scope,
            post = { _, _, _, _ -> moe.huiguang.pixiv.data.model.CommentWriteResult.Disabled },
        )
        assertTrue(vm.uiState.value.canWrite)
        vm.reply(rootId = "10", id = "10")
        vm.uiState.value.draft.edit { replace(0, length, "hello") }
        vm.submit()
        assertTrue(vm.uiState.value.commentsDisabled)
        assertFalse(vm.uiState.value.canWrite)
        assertNull(vm.uiState.value.replyTo)
        assertEquals(moe.huiguang.pixiv.R.string.comments_disabled, vm.uiState.value.notice?.label)

        pageDisabled = true
        val vmFromPage = CommentsViewModel(
            accounts = accounts,
            fetch = { _, _ -> CommentPage(listOf(row("10")), commentsDisabled = pageDisabled) },
            scopeOverride = scope,
        )
        assertTrue(vmFromPage.uiState.value.commentsDisabled)
        assertFalse(vmFromPage.uiState.value.canWrite)
    }

    @Test fun `total count includes replies via initialTotalComments fetchTotalCount and root deletion`() {
        val rootWithReplies = row("1").copy(hasReplies = true)
        val rootPlain = row("2")
        var detailCalls = 0
        val vm = CommentsViewModel(
            accounts = accounts,
            fetch = { _, parent ->
                if (parent == null) {
                    CommentPage(listOf(rootWithReplies, rootPlain), total = 2)
                } else {
                    CommentPage(
                        listOf(
                            row("101").copy(parentCommentId = "1"),
                            row("102").copy(parentCommentId = "1"),
                        ),
                    )
                }
            },
            scopeOverride = scope,
            initialTotalComments = 4,
            fetchTotalCount = { detailCalls++; 4 },
            delete = { _, _ -> moe.huiguang.pixiv.data.model.CommentWriteResult.Success() },
        )
        // Server reported root-only 2 (< 3 implied), so initialTotalComments = 4 wins with 0 extra fetches.
        assertEquals(4, vm.uiState.value.displayTotal)
        assertEquals(0, detailCalls)

        // Expanding replies confirms 2 roots + 2 replies = 4; even if server had given 3, displayTotal lifts to 4.
        vm.toggleReplies("1")
        assertEquals(4, vm.uiState.value.displayTotal)

        // Deleting root "1" subtracts root + 2 loaded replies (= 3).
        val ownRoot = row("1").copy(hasReplies = true, isOwn = true, user = CommentUser("1", "Me"))
        val vmDelete = CommentsViewModel(
            accounts = accounts,
            fetch = { _, parent ->
                if (parent == null) {
                    CommentPage(listOf(ownRoot, rootPlain), total = 4)
                } else {
                    CommentPage(
                        listOf(
                            row("101").copy(parentCommentId = "1"),
                            row("102").copy(parentCommentId = "1"),
                        ),
                    )
                }
            },
            scopeOverride = scope,
            delete = { _, _ -> moe.huiguang.pixiv.data.model.CommentWriteResult.Success() },
        )
        vmDelete.toggleReplies("1")
        vmDelete.requestDelete(rootId = "1", id = "1")
        vmDelete.confirm()
        assertEquals(1, vmDelete.uiState.value.displayTotal)
    }
}
