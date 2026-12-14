package moe.huiguang.pixiv.ui.search

import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import moe.huiguang.pixiv.data.model.SearchMode
import moe.huiguang.pixiv.data.search.MultiTagQuery
import moe.huiguang.pixiv.data.search.SearchTagToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenizedSearchInputTest {
    @Test
    fun `scope changes and recreation preserve conditions and draft`() {
        val state = TokenizedSearchState(TokenizedSearchSnapshot.fromDraftAndTokens(
            listOf(SearchTagToken("A"), SearchTagToken("B"), SearchTagToken("C")), "draft",
        ))
        state.toggleExclusion(1)
        state.toggleExclusion(2)
        state.toggleExclusion(2)
        for (mode in listOf(SearchMode.EXACT, SearchMode.TITLE, SearchMode.ALL)) {
            state.cycleScope()
            assertEquals(mode, state.scope)
            assertEquals("A -B ~#C draft", state.snapshot.combinedQuery())
        }
        val saved = with(TokenizedSearchState.Saver) { SaverScope { true }.save(state) }!!
        val restored = TokenizedSearchState.Saver.restore(saved)!!
        assertEquals(SearchMode.ALL, restored.scope)
        assertEquals("~C", restored.tokens.last().label(restored.scope.tagScope))
        assertEquals("draft", restored.draftText)
        restored.cycleScope()
        assertEquals("~#C", restored.tokens.last().label(restored.scope.tagScope))
        restored.toggleExclusion(2)
        assertEquals("A -B C draft", restored.snapshot.combinedQuery())
    }

    @Test
    fun `space disarms pending delete without losing the any condition`() {
        val state = TokenizedSearchState(TokenizedSearchSnapshot.fromExistingQuery("A ~#B", SearchMode.TAG))
        state.handleFieldChange(TextFieldValue(""), true)
        assertEquals(1, state.armedDeleteIndex)
        state.handleFieldChange(TextFieldValue("$TOKEN_SENTINEL "), true)
        assertNull(state.armedDeleteIndex)
        assertEquals("A ~#B", state.snapshot.combinedQuery())
    }

    @Test
    fun `space in tag mode commits draft into a bubble and clears draft`() {
        var snap = TokenizedSearchSnapshot()
        snap = TokenizedSearchReducer.onFieldValueChange(snap, TextFieldValue("東方Project"), commitOnSpace = true)
        assertTrue(snap.tokens.isEmpty())
        assertEquals("東方Project", snap.draftText)

        snap = TokenizedSearchReducer.onFieldValueChange(snap, TextFieldValue("東方Project "), commitOnSpace = true)
        assertEquals(listOf(SearchTagToken("東方Project")), snap.tokens)
        assertEquals("", snap.draftText)
        assertEquals(TOKEN_SENTINEL.toString(), snap.fieldValue.text)
        assertEquals(TextRange(1), snap.fieldValue.selection)

        snap = TokenizedSearchReducer.onFieldValueChange(snap, TextFieldValue("${TOKEN_SENTINEL}博麗霊夢 "), commitOnSpace = true)
        assertEquals(listOf(SearchTagToken("東方Project"), SearchTagToken("博麗霊夢")), snap.tokens)
        assertEquals("", snap.draftText)
    }

    @Test
    fun `appendBubble replaces active draft and preserves earlier bubbles`() {
        var snap = TokenizedSearchSnapshot.fromDraftAndTokens(
            tokens = emptyList(),
            draft = "miku",
        )
        snap = TokenizedSearchReducer.appendBubble(snap, "初音ミク")
        assertEquals(listOf(SearchTagToken("初音ミク")), snap.tokens)
        assertEquals("", snap.draftText)

        snap = TokenizedSearchReducer.onFieldValueChange(snap, TextFieldValue("${TOKEN_SENTINEL}miz"), commitOnSpace = false)
        snap = TokenizedSearchReducer.appendBubble(snap, "水着")
        assertEquals(listOf(SearchTagToken("初音ミク"), SearchTagToken("水着")), snap.tokens)
        assertEquals("", snap.draftText)
        assertEquals("初音ミク 水着", snap.combinedQuery())
    }

    @Test
    fun `fromExistingQuery puts current tag into bubble with cursor at tail`() {
        val tagSnap = TokenizedSearchSnapshot.fromExistingQuery("大妖精", SearchMode.TAG)
        assertEquals(listOf(SearchTagToken("大妖精")), tagSnap.tokens)
        assertEquals("", tagSnap.draftText)
        assertEquals(TextRange(1), tagSnap.fieldValue.selection)

        val keywordSnap = TokenizedSearchSnapshot.fromExistingQuery("东方", SearchMode.KEYWORD)
        assertTrue(keywordSnap.tokens.isEmpty())
        assertEquals("东方", keywordSnap.draftText)
        assertEquals(TextRange(2), keywordSnap.fieldValue.selection)
    }

    @Test
    fun `backspace deletes draft chars first, then arms bubble before deleting it on second press`() {
        var snap = TokenizedSearchSnapshot.fromDraftAndTokens(
            tokens = listOf(SearchTagToken("東方Project"), SearchTagToken("博麗霊夢")),
            draft = "a",
        )
        // Normal draft backspace deletes 'a' without arming any bubble.
        snap = TokenizedSearchReducer.onFieldValueChange(
            snap,
            TextFieldValue(TOKEN_SENTINEL.toString(), TextRange(1)),
            commitOnSpace = true,
        )
        assertEquals("", snap.draftText)
        assertNull(snap.armedDeleteIndex)
        assertEquals(2, snap.tokens.size)

        // First backspace at bubble edge deletes sentinel -> arms last bubble (index 1).
        snap = TokenizedSearchReducer.onFieldValueChange(
            snap,
            TextFieldValue("", TextRange(0)),
            commitOnSpace = true,
        )
        assertEquals(1, snap.armedDeleteIndex)
        assertEquals(2, snap.tokens.size)
        assertEquals(TextRange(1), snap.fieldValue.selection)

        // Second backspace removes armed bubble and keeps cursor after previous bubble.
        snap = TokenizedSearchReducer.onFieldValueChange(
            snap,
            TextFieldValue("", TextRange(0)),
            commitOnSpace = true,
        )
        assertNull(snap.armedDeleteIndex)
        assertEquals(listOf(SearchTagToken("東方Project")), snap.tokens)
        assertEquals(TOKEN_SENTINEL.toString(), snap.fieldValue.text)
        assertEquals(TextRange(1), snap.fieldValue.selection)
    }

    @Test
    fun `ime composition overwriting sentinel preserves bubble without false delete arm`() {
        var snap = TokenizedSearchSnapshot.fromDraftAndTokens(
            tokens = listOf(SearchTagToken("ミク")),
            draft = "",
        )
        snap = TokenizedSearchReducer.onFieldValueChange(
            snap,
            TextFieldValue("girl", selection = TextRange(4), composition = TextRange(0, 4)),
            commitOnSpace = true,
        )
        assertNull(snap.armedDeleteIndex)
        assertEquals(listOf(SearchTagToken("ミク")), snap.tokens)
        assertEquals("girl", snap.draftText)
        assertEquals("${TOKEN_SENTINEL}girl", snap.fieldValue.text)
        assertEquals(TextRange(1, 5), snap.fieldValue.composition)
    }

    @Test
    fun `appendBubble normalizes whitespace to underscore for round-trip parsing`() {
        var snap = TokenizedSearchSnapshot()
        snap = TokenizedSearchReducer.appendBubble(snap, "Blue Archive")
        assertEquals(listOf(SearchTagToken("Blue_Archive")), snap.tokens)
        assertEquals("Blue_Archive", snap.combinedQuery())
        assertEquals(listOf(SearchTagToken("Blue_Archive")), MultiTagQuery.parseTokens(snap.combinedQuery()))
    }

    @Test
    fun `state saver preserves tokens exclusions draft and armed index`() {
        val original = TokenizedSearchState(
            TokenizedSearchSnapshot.fromDraftAndTokens(
                tokens = listOf(
                    SearchTagToken("東方Project"),
                    SearchTagToken("R-18", excluded = true),
                ),
                draft = "霊夢",
                armedDeleteIndex = 1,
            ),
        )
        val saved = with(TokenizedSearchState.Saver) { SaverScope { true }.save(original) }!!
        val restored = TokenizedSearchState.Saver.restore(saved)!!
        assertEquals(original.tokens, restored.tokens)
        assertEquals("霊夢", restored.draftText)
        assertEquals(1, restored.snapshot.armedDeleteIndex)
    }
}
