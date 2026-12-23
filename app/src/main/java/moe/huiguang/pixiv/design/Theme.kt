/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.design

import android.os.SystemClock
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.theme.CouiPresets
import com.itos.coui.theme.CouiTheme

/**
 * 绘光的主题入口。
 *
 * 单点决定深浅模式与凝光轮廓光开关；强调色固定使用 COUI 原生蓝。
 * 除这里以外，界面不得再包 MaterialTheme 或自行构造色板。
 */
@Composable
fun HikariTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    contourGlow: Boolean = true,
    touchHaptics: Boolean = true,
    content: @Composable () -> Unit,
) {
    val scheme = if (darkTheme) CouiPresets.Dark else CouiPresets.Light
    val view = LocalView.current
    val platform = LocalHapticFeedback.current
    val enabled = rememberUpdatedState(touchHaptics)
    val feedback = remember(platform) {
        object : HapticFeedback {
            private var lastTickAt = -100L

            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                if (!enabled.value) return
                // COUI can tick a dragged segment and submit it in the same frame.
                if (hapticFeedbackType == HapticFeedbackType.TextHandleMove ||
                    hapticFeedbackType == HapticFeedbackType.SegmentTick
                ) {
                    val now = SystemClock.uptimeMillis()
                    if (now - lastTickAt < 32L) return
                    lastTickAt = now
                }
                platform.performHapticFeedback(hapticFeedbackType)
            }
        }
    }
    // Switch, overscroll and slider implementations may call the host View directly.
    DisposableEffect(view, touchHaptics) {
        val original = view.isHapticFeedbackEnabled
        view.isHapticFeedbackEnabled = original && touchHaptics
        onDispose { view.isHapticFeedbackEnabled = original }
    }
    CompositionLocalProvider(
        LocalHapticFeedback provides feedback,
        LocalCouiContourGlowEnabled provides contourGlow,
    ) {
        CouiTheme(
            darkTheme = darkTheme,
            colorScheme = scheme,
            content = content,
        )
    }
}
