package moe.huiguang.pixiv.ui.comments

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import moe.huiguang.pixiv.data.model.CommentPage
import moe.huiguang.pixiv.data.model.CommentUser
import moe.huiguang.pixiv.data.model.CommentWriteResult
import moe.huiguang.pixiv.data.model.PixivComment
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentWriteTest {
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val accounts = MutableStateFlow<String?>("1")
    private val root = PixivComment("10", "Hello", "", CommentUser("2", "Artist"), hasReplies = true)
    private val mine = PixivComment("20", "Hi", "", CommentUser("1", "Reader"), isOwn = true)

    @After fun finish() = scope.cancel()

    private fun CommentsViewModel.type(text: String) = uiState.value.draft.setTextAndPlaceCursorAtEnd(text)
    private val CommentsViewModel.text get() = uiState.value.draft.text.toString()

    @Test fun `double tap posts once and a returned row is visible without reloading`() {
        val response = CompletableDeferred<CommentWriteResult>()
        val sent = mutableListOf<Triple<String, String?, String>>()
        var reads = 0
        val vm = CommentsViewModel(accounts, { _, _ -> reads++; CommentPage(listOf(root)) }, scope,
            post = { text, parent, account, stampId ->
                assertNull(stampId)
                sent += Triple(text, parent, account)
                response.await()
            },
        )
        vm.type("Hi")
        vm.submit()
        vm.submit()
        assertTrue(vm.uiState.value.busy)
        assertEquals(listOf(Triple("Hi", null, "1")), sent)
        response.complete(CommentWriteResult.Success(mine))
        assertFalse(vm.uiState.value.busy)
        assertEquals("", vm.text)
        assertEquals(1, reads)
        assertEquals(listOf("10", "20"), vm.uiState.value.main.items.map { it.id }.sorted())
    }

    @Test fun `success without a row reloads the server list and clears the draft`() {
        var reads = 0
        val vm = CommentsViewModel(accounts, { _, _ ->
            if (++reads == 1) CommentPage() else CommentPage(listOf(mine))
        }, scope, post = { _, _, _, _ -> CommentWriteResult.Success() })
        vm.type("Hi")
        vm.submit()
        assertEquals(2, reads)
        assertEquals(listOf(mine), vm.uiState.value.main.items)
        assertEquals("", vm.text)
    }

    @Test fun `a slow page cannot replace a confirmed comment and the cursor still works`() {
        var pages = 0
        val stalePage = CompletableDeferred<CommentPage>()
        val vm = CommentsViewModel(accounts, { cursor, _ ->
            when {
                cursor == null -> CommentPage(listOf(root), "next", 2)
                ++pages == 1 -> stalePage.await()
                else -> CommentPage(listOf(root, root.copy(id = "12")), total = 3)
            }
        }, scope, post = { _, _, _, _ -> CommentWriteResult.Success(mine) })
        vm.more()
        vm.type("Hi")
        vm.submit()
        stalePage.complete(CommentPage(listOf(root), total = 2))
        assertEquals(3, vm.uiState.value.main.total)
        assertFalse(vm.uiState.value.main.loading)
        vm.more()
        assertEquals(listOf("20", "10", "12"), vm.uiState.value.main.items.map { it.id })
    }

    @Test fun `reply into a folded thread retains both the new row and earlier replies`() {
        val earlier = root.copy(id = "11", parentCommentId = "10", hasReplies = false)
        val reply = mine.copy(parentCommentId = "11")
        val vm = CommentsViewModel(accounts, { _, parent ->
            // The read replica has not indexed the reply yet.
            CommentPage(listOf(if (parent == null) root else earlier))
        }, scope, post = { _, parent, _, _ ->
            assertEquals("11", parent)
            CommentWriteResult.Success(reply)
        })
        vm.toggleReplies("10")
        vm.reply("10", "11")
        vm.toggleReplies("10")
        vm.type("Hi")
        vm.submit()
        assertEquals(listOf(earlier, reply), vm.uiState.value.list("10").items)
        assertNull(vm.uiState.value.replyTo)
        assertEquals("", vm.text)
    }

    @Test fun `switching accounts cancels the pending post and discards its draft and reply target`() {
        val response = CompletableDeferred<CommentWriteResult>()
        var interrupted = false
        val vm = CommentsViewModel(accounts, { _, _ ->
            if (accounts.value == "1") CommentPage(listOf(root)) else CommentPage()
        }, scope, post = { _, _, _, _ ->
            try { response.await() } finally { interrupted = true }
        })
        vm.reply("10", "10")
        vm.type("Hi")
        vm.submit()
        assertTrue(vm.uiState.value.busy)
        accounts.value = "3"
        assertTrue(interrupted)
        response.complete(CommentWriteResult.Success(mine))
        assertEquals("3", vm.uiState.value.account)
        assertEquals("", vm.text)
        assertFalse(vm.uiState.value.busy)
        assertNull(vm.uiState.value.replyTo)
        assertTrue(vm.uiState.value.main.items.isEmpty())
    }

    @Test fun `forbidden and rate limited replies retain the draft and target`() {
        var calls = 0
        val vm = CommentsViewModel(accounts, { _, _ -> CommentPage(listOf(root)) }, scope,
            post = { _, _, _, _ ->
                if (++calls == 1) CommentWriteResult.Failure(403) else CommentWriteResult.RateLimited(30)
            },
        )
        vm.reply("10", "10")
        vm.type("Hi")
        repeat(2) {
            vm.submit()
            assertFalse(vm.uiState.value.busy)
            assertEquals("Hi", vm.text)
            assertEquals("10", vm.uiState.value.replyTo?.id)
        }
        assertEquals(2, calls)
        assertEquals(30L, vm.uiState.value.notice?.seconds)
    }

    @Test fun `reply addresses the nested author and cancel restores top level posting`() {
        val parents = mutableListOf<String?>()
        val child = root.copy(id = "11", parentCommentId = "10", hasReplies = false)
        val vm = CommentsViewModel(accounts, { _, parent ->
            CommentPage(listOf(if (parent == null) root else child))
        }, scope, post = { _, parent, _, _ ->
            parents += parent
            CommentWriteResult.Failure(403)
        })
        vm.toggleReplies("10")
        vm.reply("10", "11")
        vm.type("Hi")
        vm.submit()
        vm.cancelReply()
        assertNull(vm.uiState.value.replyTo)
        assertEquals("Hi", vm.text)
        vm.submit()
        assertEquals(listOf("11", null), parents)
    }

    @Test fun `signing back into the same account refreshes without resending the rejected draft`() {
        var reads = 0
        var posts = 0
        val vm = CommentsViewModel(accounts, { _, _ -> reads++; CommentPage(listOf(root)) }, scope,
            post = { _, _, _, _ -> posts++; CommentWriteResult.Failure(401) },
        )
        vm.type("Hi")
        vm.submit()
        assertTrue(vm.uiState.value.loginRequired)
        vm.resumeAfterLogin()
        vm.resumeAfterLogin()
        assertFalse(vm.uiState.value.loginRequired)
        assertEquals(2, reads)
        assertEquals(1, posts)
        assertEquals("Hi", vm.text)
    }

    @Test fun `deletion requires ownership and a separate confirmation`() {
        val removed = mutableListOf<Pair<String, String>>()
        val vm = CommentsViewModel(accounts, { _, _ ->
            CommentPage(if (removed.isEmpty()) listOf(root, mine) else listOf(root))
        }, scope, delete = { id, account ->
            removed += id to account
            CommentWriteResult.Success()
        })
        vm.requestDelete("10", "10")
        assertNull(vm.uiState.value.confirmation)
        vm.requestDelete("20", "20")
        assertNotNull(vm.uiState.value.confirmation)
        vm.dismissConfirmation()
        assertNull(vm.uiState.value.confirmation)
        vm.requestDelete("20", "20")
        assertTrue(removed.isEmpty())
        vm.confirm()
        assertEquals(listOf("20" to "1"), removed)
        assertEquals(listOf(root), vm.uiState.value.main.items)
        assertNull(vm.uiState.value.confirmation)
    }

    @Test fun `unknown send refreshes without reposting and resending the draft requires confirmation`() {
        var reads = 0
        val sent = mutableListOf<String>()
        val vm = CommentsViewModel(accounts, { _, _ -> reads++; CommentPage(listOf(root)) }, scope,
            post = { text, _, _, _ ->
                sent += text
                if (sent.size == 1) CommentWriteResult.Unknown else CommentWriteResult.Success(mine)
            },
        )
        vm.type("Hi")
        vm.submit()
        assertEquals(2, reads)
        assertEquals(listOf("Hi"), sent)
        assertEquals("Hi", vm.text)
        assertFalse(vm.uiState.value.busy)
        vm.submit()
        assertNotNull(vm.uiState.value.confirmation)
        vm.dismissConfirmation()
        assertEquals("Hi", vm.text)
        vm.submit()
        assertNotNull(vm.uiState.value.confirmation)
        assertEquals(listOf("Hi"), sent)
        vm.confirm()
        assertEquals(listOf("Hi", "Hi"), sent)
        assertEquals("", vm.text)
    }

    @Test fun `unknown delete checks the server once without repeating the deletion or losing the draft`() {
        var reads = 0
        var deletes = 0
        val vm = CommentsViewModel(accounts, { _, _ ->
            if (++reads == 1) CommentPage(listOf(mine)) else CommentPage()
        }, scope, delete = { _, _ -> deletes++; CommentWriteResult.Unknown })
        vm.type("Another comment")
        vm.requestDelete("20", "20")
        vm.confirm()
        assertEquals(1, deletes)
        assertEquals(2, reads)
        assertTrue(vm.uiState.value.main.items.isEmpty())
        assertFalse(vm.uiState.value.busy)
        assertEquals("Another comment", vm.text)
    }

    @Test fun `deleting a reply target never silently converts a draft to a public top level post`() {
        val sent = mutableListOf<String?>()
        val vm = CommentsViewModel(accounts, { _, parent ->
            CommentPage(listOf(if (parent == null) root else mine.copy(parentCommentId = "10")))
        }, scope, post = { _, parent, _, _ ->
            sent += parent
            CommentWriteResult.Success(mine)
        }, delete = { _, _ -> CommentWriteResult.Success() })
        vm.toggleReplies("10")
        vm.reply("10", "20")
        vm.type("A reply")
        vm.requestDelete("10", "20")
        vm.confirm()
        vm.submit()
        assertTrue(sent.isEmpty())
        assertEquals("A reply", vm.text)
        vm.cancelReply()
        vm.submit()
        assertEquals(listOf<String?>(null), sent)
    }

    @Test fun `sending a different message does not remove an earlier duplicate warning`() {
        val sent = mutableListOf<String>()
        val vm = CommentsViewModel(accounts, { _, _ -> CommentPage(listOf(root)) }, scope, post = { text, _, _, _ ->
            sent += text
            if (text == "first") CommentWriteResult.Unknown else CommentWriteResult.Success(mine)
        })
        for (text in listOf("first", "Hi", "first")) {
            vm.type(text)
            vm.submit()
        }
        assertEquals(listOf("first", "Hi"), sent)
        assertNotNull(vm.uiState.value.confirmation)
    }

    @Test fun `refresh that already contains the new post must not increment the count twice`() {
        val refresh = CompletableDeferred<CommentPage>()
        val response = CompletableDeferred<CommentWriteResult>()
        var calls = 0
        val vm = CommentsViewModel(accounts, { _, _ ->
            if (++calls == 1) CommentPage(listOf(root), total = 1) else refresh.await()
        }, scope, post = { _, _, _, _ -> response.await() })
        vm.refresh()
        vm.type("Hi")
        vm.submit()
        refresh.complete(CommentPage(listOf(mine, root), total = 2))
        response.complete(CommentWriteResult.Success(mine))
        assertEquals(2, vm.uiState.value.main.total)
        assertEquals(listOf(mine, root), vm.uiState.value.main.items)
    }
}
