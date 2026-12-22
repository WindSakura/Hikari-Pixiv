/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.nav

// Main-thread accounting only. No reference to a bitmap or its Activity survives a handoff.
internal class MotionBudget(heapBytes: Long) {
    private val capacity = (heapBytes / 32).coerceIn(4L shl 20, 8L shl 20)
    fun maxPixels(rgb565: Boolean = false) = (capacity * 3 / 4 / (if (rgb565) 2 else 4)).toInt()
    private val reservations = mutableSetOf<Reservation>()

    inner class Reservation(val bytes: Long) {
        private var expiresAt = Long.MAX_VALUE
        fun submitted(now: Long) { expiresAt = now + 1500L }
        fun expired(now: Long) = now >= expiresAt
        fun release() { reservations.remove(this) }
    }

    fun reserve(width: Int, height: Int, now: Long, rgb565: Boolean = false): Reservation? {
        val pixels = width.toLong() * height
        if (width <= 0 || height <= 0 || pixels > maxPixels(rgb565)) return null
        reservations.removeAll { it.expired(now) }
        val bytes = pixels * if (rgb565) 2 else 4
        if (bytes + reservations.sumOf { it.bytes } > capacity) return null
        return Reservation(bytes).also { reservations.add(it) }
    }
}
