package moe.huiguang.pixiv.ui.settings

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class PendingUnblocksTest {
    @Test
    fun recreationKeepsDraftAndExitOnlyUnblocksUncancelledTags() {
        val committed = mutableListOf<Set<String>>()
        val owner = ViewModelStore()
        fun open() = ViewModelProvider.create(owner, viewModelFactory {
            initializer { PendingUnblocks { committed.add(it) } }
        })[PendingUnblocks::class]
        val draft = open()
        draft.toggle("keep")
        draft.toggle("remove")
        assertSame(draft, open())
        open().toggle("keep")
        assertEquals(0, committed.size)
        owner.clear()
        assertEquals(listOf(setOf("remove")), committed)
    }
}
