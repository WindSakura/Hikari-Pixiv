/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.design.components

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiTheme

/**
 * Primary capsule button (46dp high, min 80dp wide for short labels, accent fill,
 * white text) backed by COUI [Button] (`CouiButtonStyle.Primary`) with light
 * actuation haptic. Callers wanting full-bleed width pass `Modifier.fillMaxWidth()`.
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    backdrop: CouiBackdrop? = null,
) {
    val haptics = LocalHapticFeedback.current
    Button(
        modifier = modifier
            .widthIn(min = 80.dp)
            .height(46.dp),
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        enabled = enabled,
        backdrop = backdrop,
        dark = CouiTheme.isDark,
        style = CouiButtonStyle.Primary,
    ) {
        Text(
            text = text,
            kind = CouiTextKind.Button,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
