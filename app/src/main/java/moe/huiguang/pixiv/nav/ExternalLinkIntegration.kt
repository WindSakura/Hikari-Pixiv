/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.nav

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.verify.domain.DomainVerificationManager
import android.content.pm.verify.domain.DomainVerificationUserState

/**
 * Synchronizes Android manifest `<activity-alias>` components with user settings so
 * turning off either external integration hides it from system menus & link dispatch.
 */
object ExternalLinkIntegration {

    const val PROCESS_TEXT_ALIAS = "moe.huiguang.pixiv.nav.ExternalProcessTextAlias"
    const val WEB_LINK_ACTIVITY = "moe.huiguang.pixiv.nav.ExternalWebLinkActivity"

    fun sync(
        context: Context,
        processTextEnabled: Boolean,
        externalAppLinksEnabled: Boolean,
    ) {
        setEnabled(context, PROCESS_TEXT_ALIAS, processTextEnabled)
        setEnabled(context, WEB_LINK_ACTIVITY, externalAppLinksEnabled)
    }

    /**
     * Returns true when system app-link verification is enabled and at least one
     * Pixiv/Pixivision domain is approved or selected by the user.
     */
    fun hasApprovedExternalLinks(context: Context): Boolean {
        val manager = context.getSystemService(DomainVerificationManager::class.java) ?: return true
        val userState = runCatching {
            manager.getDomainVerificationUserState(context.packageName)
        }.getOrNull() ?: return true
        if (!userState.isLinkHandlingAllowed) return false
        return userState.hostToStateMap.values.any { state ->
            state == DomainVerificationUserState.DOMAIN_STATE_SELECTED ||
                state == DomainVerificationUserState.DOMAIN_STATE_VERIFIED
        }
    }

    private fun setEnabled(context: Context, className: String, enabled: Boolean) {
        val pm = context.packageManager
        val component = ComponentName(context.packageName, className)
        val desired = if (enabled) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        runCatching {
            if (pm.getComponentEnabledSetting(component) != desired) {
                pm.setComponentEnabledSetting(component, desired, PackageManager.DONT_KILL_APP)
            }
        }
    }
}
