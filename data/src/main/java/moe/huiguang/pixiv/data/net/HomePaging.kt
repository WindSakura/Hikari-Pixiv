package moe.huiguang.pixiv.data.net

import java.util.concurrent.ConcurrentHashMap

/** One live home snapshot. Missing means not started; empty means exhausted. Never persisted. */
class HomePaging {
    internal val paths = ConcurrentHashMap<String, String>()

    fun fork() = HomePaging().also { it.paths.putAll(paths) }

    fun commitRecommendations(stage: HomePaging) {
        paths.putAll(stage.paths.filterKeys { it.startsWith("home_rec_") })
    }
}
