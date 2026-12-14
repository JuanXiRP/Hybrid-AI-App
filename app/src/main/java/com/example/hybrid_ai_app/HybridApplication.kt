package com.example.hybrid_ai_app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import io.sentry.android.core.SentryAndroid

@HiltAndroidApp
class HybridApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        initCrashReporting()
    }

    /**
     * Crash reporting is off in debug builds and whenever no DSN was configured.
     *
     * Started here instead of by the SDK's content provider (`io.sentry.auto-init` is false in the
     * manifest) so `beforeSend` is in place before the first event. Nothing identifying leaves the
     * device: no user, no request, no screenshots, no view hierarchy, and no OkHttp or logcat
     * integration, so a request body can never be captured.
     */
    private fun initCrashReporting() {
        if (BuildConfig.SENTRY_DSN.isBlank() || BuildConfig.DEBUG) return

        SentryAndroid.init(this) { options ->
            options.dsn = BuildConfig.SENTRY_DSN
            options.environment = "production"
            options.isSendDefaultPii = false
            options.isAttachScreenshot = false
            options.isAttachViewHierarchy = false
            options.tracesSampleRate = null
            options.setBeforeSend { event, _ ->
                event.user = null
                event.request = null
                event
            }
        }
    }
}
