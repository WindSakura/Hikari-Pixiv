/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.design.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/** Run at the action owner, after the gesture is accepted, never on pointer down. */
@Composable
internal fun touchAction(
    type: HapticFeedbackType = HapticFeedbackType.VirtualKey,
    action: () -> Unit,
): () -> Unit {
    val feedback = LocalHapticFeedback.current
    return {
        feedback.performHapticFeedback(type)
        action()
    }
}

@Composable
internal fun <T> touchSelection(action: (T) -> Unit): (T) -> Unit {
    val feedback = LocalHapticFeedback.current
    return { value ->
        feedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
        action(value)
    }
}
