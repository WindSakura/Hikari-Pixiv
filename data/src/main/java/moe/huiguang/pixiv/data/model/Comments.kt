package moe.huiguang.pixiv.data.model

const val COMMENT_TEXT_LIMIT = 140

/** The server supplies both the selectable sticker and the ID used for posting. */
data class CommentStamp(val id: Int, val url: String)

/** An official inline comment emoji token (e.g. `(normal)`) paired with its image URL. */
data class CommentEmoji(val slug: String, val url: String)

/** A Pixiv account shown beside a comment. */
data class CommentUser(
    val id: String,
    val name: String,
    val avatarUrl: String = "",
)

/** One work comment, including an optional reply target. */
data class PixivComment(
    val id: String,
    val text: String,
    val date: String,
    val user: CommentUser,
    val parentCommentId: String? = null,
    val parentUser: CommentUser? = null,
    val isOwn: Boolean = false,
    val hasReplies: Boolean = false,
    val stampUrl: String = "",
    val stampId: Int? = null,
)

/** Cursor page returned by the App API comment endpoints. */
data class CommentPage(
    val comments: List<PixivComment> = emptyList(),
    val nextCursor: String? = null,
    val total: Int? = null,
)

/** Result of a comment mutation. */
sealed interface CommentWriteResult {
    data class Success(val comment: PixivComment? = null) : CommentWriteResult
    data class RateLimited(val retryAfterSeconds: Long? = null) : CommentWriteResult
    data class Failure(val code: Int, val message: String = "") : CommentWriteResult
    /** The request may have been applied. Refresh before offering to send again. */
    data object Unknown : CommentWriteResult
}
