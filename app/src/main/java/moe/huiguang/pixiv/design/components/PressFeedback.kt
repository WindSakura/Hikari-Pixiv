/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.design.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.Role
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.theme.CouiTheme

/** For custom targets only. Keep COUI hover/focus and a single foreground press layer.
 * Apply after the existing clip/background and before inner padding. */
@Composable
internal fun Modifier.softClickable(
    enabled: Boolean = true,
    role: Role? = null,
    dark: Boolean = CouiTheme.isDark,
    shape: Shape = RectangleShape,
    onClickLabel: String? = null,
    haptic: HapticFeedbackType = HapticFeedbackType.VirtualKey,
    onClick: () -> Unit,
): Modifier {
    val source = remember { MutableInteractionSource() }
    return softPressFeedback(source, dark, enabled, shape)
        .clickable(source, indication = null, enabled = enabled, onClickLabel = onClickLabel, role = role, onClick = touchAction(haptic, onClick))
}

/** Also usable by selectable/toggleable rows without installing another click handler. */
@Composable
internal fun Modifier.softPressFeedback(
    source: MutableInteractionSource,
    dark: Boolean,
    enabled: Boolean,
    shape: Shape = RectangleShape,
): Modifier {
    val feedback = couiButtonFeedback(dark, source, enabled, pressFeedback = false)
    return if (enabled) feedback.indication(source, rememberCardPressIndication(shape, dark)) else feedback
}
