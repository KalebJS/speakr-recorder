package dev.kalebjs.speakr.recorder

import android.app.Application

/**
 * Initializes process-scoped state before any activity, service, or worker can
 * touch [App]. Without this, a service or worker running after a process
 * restart would hit an uninitialized [App.context].
 */
class SpeakrRecorderApp : Application() {
    override fun onCreate() {
        super.onCreate()
        App.init(this)
    }
}
