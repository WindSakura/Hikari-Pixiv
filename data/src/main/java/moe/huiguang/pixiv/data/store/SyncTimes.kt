/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.data.store

import org.json.JSONObject

internal fun JSONObject?.syncTime(key: String): Long =
    this?.optLong(key, 0L)?.takeIf { it in 1 until Long.MAX_VALUE } ?: 0L

/** Accessed under SettingsStore's lock. Only changed keys need a clock. */
internal class SyncTimes(private val store: KeyValueStore, private val key: String) {
    private var times = store.getString(key)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()

    operator fun get(field: String) = times.syncTime(field)
    operator fun set(field: String, at: Long) {
        if (at > 0) times.put(field, at) else times.remove(field)
    }

    fun snapshot() = JSONObject(times.toString())
    fun save() = store.putString(key, times.toString())
    fun touch(field: String) = touchAll(listOf(field))
    fun touchAll(fields: List<String>) {
        val now = System.currentTimeMillis()
        for (field in fields) this[field] = maxOf(now, this[field] + 1)
        save()
    }

    // A timestamp without membership represents a deletion. At equal times deletion wins.
    fun mergeMembership(local: List<String>, remote: Set<String>, incoming: JSONObject?, merge: Boolean): List<String> {
        val result = if (merge) local.toMutableSet() else linkedSetOf()
        if (!merge) times = JSONObject()
        val records = remote + incoming?.keys()?.asSequence().orEmpty()
        for (tag in records) {
            val stamp = incoming.syncTime(tag)
            val current = this[tag]
            val deleted = tag !in remote
            if (deleted && stamp == 0L) continue
            if (!merge || stamp > current || (stamp == current && (deleted || current == 0L))) {
                this[tag] = stamp
                if (deleted) result.remove(tag) else result.add(tag)
            }
        }
        save()
        return result.toList()
    }
}
