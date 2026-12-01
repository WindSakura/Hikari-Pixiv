package moe.huiguang.pixiv

import android.app.Application
import coil3.SingletonImageLoader
import moe.huiguang.pixiv.nav.ExternalLinkIntegration

/** Application entry point: builds the one and only [AppContainer]. */
class App : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        val settingsState = container.settings.current
        ExternalLinkIntegration.sync(
            context = this,
            processTextEnabled = settingsState.processTextEnabled,
            externalAppLinksEnabled = settingsState.externalAppLinksEnabled,
        )
        // Coil must fetch through the API client so every image request carries
        // the `Referer: https://www.pixiv.net/` header that i.pximg.net demands.
        SingletonImageLoader.setSafe { container.imageLoader }
    }
}
