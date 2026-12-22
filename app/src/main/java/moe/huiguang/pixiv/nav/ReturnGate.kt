/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.nav

internal class ReturnGate(
    private val schedule: (Runnable, Long) -> Unit,
    private val remove: (Runnable) -> Unit,
    private val interrupt: (Long) -> Boolean,
    private val nextFrame: (() -> Unit) -> Unit,
) {
    private var active: Long? = null
    private var selection: (() -> Unit)? = null
    private var deadline: Runnable? = null

    fun begin(key: Long) {
        deadline?.let(remove)
        active = key
        selection = null
        deadline = Runnable { end(key) }.also { schedule(it, 1000L) }
    }

    fun select(action: () -> Unit) {
        val key = active ?: return action()
        val first = selection == null
        selection = action
        if (!first) return
        // Keep the passive expiry too: a late tap must not extend the remaining wait.
        deadline?.let { schedule(it, 120L) }
        if (interrupt(key)) nextFrame { end(key) }
    }

    fun end(key: Long) {
        if (active != key) return
        active = null
        deadline?.let(remove)
        deadline = null
        val action = selection
        selection = null
        action?.invoke()
    }
}
