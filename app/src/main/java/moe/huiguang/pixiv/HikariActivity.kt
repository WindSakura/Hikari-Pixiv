/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv

import moe.huiguang.pixiv.design.components.ProvideMotionPlacement
import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import com.itos.coui.menu.ProvideCouiMenuBackdrop
import java.util.Locale
import moe.huiguang.pixiv.data.store.ThemeMode
import moe.huiguang.pixiv.design.HikariTheme

internal val LocalVolumeKeyHandler = staticCompositionLocalOf<MutableState<((KeyEvent) -> Boolean)?>?> { null }

/**
 * Shared host for every Activity in the app: edge-to-edge window plus the COUI
 * theme.
 *
 * The theme follows [ThemeMode] from the shared settings store, so switching
 * light/dark updates every Activity without recreating them. Deliberately
 * contains no window-animation override and no back interception, which is what
 * lets the ROM own the task transitions and the predictive back animation.
 */
abstract class HikariActivity : ComponentActivity() {

    // Keep each bar legible until the theme reveal reaches its background.
    internal var themeWaveStatusDark by mutableStateOf<Boolean?>(null)
    internal var themeWaveNavigationDark by mutableStateOf<Boolean?>(null)

    internal val artworkMotion by lazy { moe.huiguang.pixiv.nav.ArtworkWindowTransition() }
    internal val motionBars by lazy { mutableMapOf<Any, moe.huiguang.pixiv.design.components.MotionBar>() }
    internal val avoidance by lazy { moe.huiguang.pixiv.nav.MotionAvoidance() }
    internal val motionEnabled get() = (application as App).container.settings.state.value.let {
        it.welcomeAccepted && it.sharedViewEnabled
    }
    private var configRevision by mutableIntStateOf(0)
    private val volumeKeyHandlerState = mutableStateOf<((KeyEvent) -> Boolean)?>(null)

    protected open fun shouldFinishEarlyOnCreate(): Boolean = false

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            event != null &&
            volumeKeyHandlerState.value?.invoke(event) == true
        ) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            event != null &&
            volumeKeyHandlerState.value?.invoke(event) == true
        ) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (shouldFinishEarlyOnCreate()) {
            super.onCreate(savedInstanceState)
            finish()
            return
        }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val settings = (application as App).container.settings
        setContent {
            val currentRevision = configRevision
            val state by settings.state.collectAsState()
            val dark = when (state.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            val statusDark = themeWaveStatusDark ?: dark
            val navigationDark = themeWaveNavigationDark ?: dark
            SideEffect {
                currentRevision
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !statusDark
                    isAppearanceLightNavigationBars = !navigationDark
                }
            }
            HikariTheme(
                darkTheme = dark,
                contourGlow = state.contourGlow,
                touchHaptics = state.touchHaptics,
            ) {
                ProvideCouiMenuBackdrop(isolateContent = false) { windowSource ->
                    CompositionLocalProvider(LocalVolumeKeyHandler provides volumeKeyHandlerState) {
                        Box(Modifier.fillMaxSize().then(windowSource)) {
                            if (artworkMotion.supported) ProvideMotionPlacement(avoidance) { Page() } else Page()
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Some ROMs omit the back callback, including after activity recreation.
        avoidance.currentKey()?.let { key ->
            window.decorView.postDelayed({ avoidance.recoverMissingReturn(key) }, 160L)
            // Keep ownership until a normal BACK end can report its duration.
            window.decorView.postDelayed({ avoidance.finish(key) }, 1200L)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        newConfig.locales.takeIf { !it.isEmpty }?.get(0)?.let { Locale.setDefault(it) }
        configRevision++
    }

    @Composable
    protected abstract fun Page()
}
