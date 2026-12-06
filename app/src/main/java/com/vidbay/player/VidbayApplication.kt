package com.vidbay.player

import android.app.Application
import com.vidbay.player.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class VidbayApplication : Application() {

    /**
     * Application-wide scope surviving Activity/ViewModel teardown so critical
     * Room writes (e.g. resume playback position onPause/onStop under MIUI/HyperOS)
     * complete reliably without cancellation.
     */
    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Lazy manual DI container to avoid startup overhead when PlayerActivity
     * is launched directly via ACTION_VIEW from external apps.
     */
    val container: AppContainer by lazy {
        AppContainer(
            appContext = applicationContext,
            applicationScope = applicationScope
        )
    }
}
