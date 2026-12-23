/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.store.ThemeMode
import moe.huiguang.pixiv.design.components.NavigationItem
import moe.huiguang.pixiv.design.components.NextChevron

/** The two single-row links on the path to the theme picker, also used by SharedView. */
@Composable
internal fun SettingsEntry(mode: ThemeMode? = null, onClick: () -> Unit) {
    val colors = CouiPageDefaults.themeColors()
    val label = if (mode == null) R.string.settings_title else R.string.settings_appearance_effects
    NavigationItem(
        identity = label,
        radius = if (mode == null) 20.dp else 24.dp,
        onClick = onClick,
        trailing = { NextChevron() },
        summary = mode?.let {
            @Composable {
                Text(
                    text = stringResource(it.labelResource()),
                    kind = CouiTextKind.ItemSummary,
                    color = colors.summary,
                )
            }
        },
    ) {
        Text(text = stringResource(label), kind = CouiTextKind.ItemTitle, color = colors.title)
    }
}
