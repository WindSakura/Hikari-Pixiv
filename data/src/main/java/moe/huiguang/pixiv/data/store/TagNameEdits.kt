/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.data.store

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** User-approved names are independent of the provider's evictable translation cache. */
class TagNameEdits(private val store: KeyValueStore) {
    private val changes = MutableStateFlow(0L)
    val revision = changes.asStateFlow()

    private fun key(tag: String, target: String) = "$target|${tag.trim().lowercase()}"

    fun get(tag: String, target: String): String? = store.getString(key(tag, target))

    fun save(tag: String, target: String, value: String?) {
        require(tag.isNotBlank() && target.isNotBlank())
        val k = key(tag, target)
        if (value == null) {
            store.remove(k)
        } else {
            val clean = value.trim()
            require(clean.length in 1..MAX_LENGTH && clean.none { it.isISOControl() })
            store.putString(k, clean)
        }
        changes.update { it + 1 }
    }

    companion object {
        const val MAX_LENGTH = 120
    }
}
