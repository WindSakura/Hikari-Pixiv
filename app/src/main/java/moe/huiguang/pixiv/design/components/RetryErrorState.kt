/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.design.components

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.net.isTimeoutThrowable
import moe.huiguang.pixiv.data.net.sanitizeUserFacingError
import moe.huiguang.pixiv.design.AdaptiveTokens

internal const val TIMEOUT_ERROR_MARKER = "timeout"

fun isRateLimitError(message: String?): Boolean =
    message?.contains("429") == true

fun isTimeoutError(message: String?): Boolean {
    val text = message?.trim().orEmpty()
    if (text.isEmpty()) return false
    return text.contains("timeout", ignoreCase = true) ||
        text.contains("timed out", ignoreCase = true) ||
        text.contains("408") ||
        text.contains("504") ||
        text.contains("超时") ||
        text.contains("逾時") ||
        text.contains("タイムアウト")
}

/** Converts a caught [Throwable] into a clear UI error marker (preserving timeout detection). */
fun formatThrowableMarker(error: Throwable): String =
    if (isTimeoutThrowable(error)) TIMEOUT_ERROR_MARKER else sanitizeUserFacingError(error.message)

/** Formats a caught [Throwable] into a user-facing error message with localized timeout text. */
fun formatUiError(
    error: Throwable,
    resources: Resources,
    fallbackRes: Int = R.string.error_load_failed,
): String = if (isTimeoutThrowable(error)) {
    resources.getString(R.string.error_timeout_title)
} else {
    sanitizeUserFacingError(error.message, resources.getString(fallbackRes))
}

/**
 * Full-screen or inline retry / timeout / rate-limit error block with clear
 * explanation text and a COUI 凝光 primary retry button.
 */
@Composable
fun RetryErrorState(
    error: String?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: CouiBackdrop? = null,
    fillScreen: Boolean = true,
    fallbackMessage: String = stringResource(R.string.error_load_failed),
    extraAction: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val colors = CouiPageDefaults.themeColors()
    val rateLimited = isRateLimitError(error)
    val timedOut = !rateLimited && isTimeoutError(error)
    val headline = when {
        rateLimited -> stringResource(R.string.error_rate_limit_title)
        timedOut -> stringResource(R.string.error_timeout_title)
        else -> error?.takeIf { it.isNotBlank() } ?: fallbackMessage
    }
    val explanation = stringResource(
        when {
            rateLimited -> R.string.error_rate_limit_summary
            timedOut -> R.string.error_timeout_summary
            else -> R.string.error_general_paused_summary
        },
    )
    Box(
        modifier = if (fillScreen) modifier.fillMaxSize() else modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = AdaptiveTokens.ReadableMaxWidth)
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = if (fillScreen) 24.dp else 32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = headline,
                kind = CouiTextKind.ItemTitle,
                color = colors.title,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = explanation,
                kind = CouiTextKind.ItemSummary,
                color = colors.summary,
            )
            Spacer(Modifier.height(18.dp))
            PrimaryButton(
                text = stringResource(R.string.action_retry),
                onClick = onRetry,
                backdrop = backdrop,
            )
            if (extraAction != null) {
                extraAction()
            }
        }
    }
}
