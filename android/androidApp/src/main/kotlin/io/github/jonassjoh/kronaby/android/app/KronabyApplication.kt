package io.github.jonassjoh.kronaby.android.app

import android.app.Application
import java.io.File

class KronabyApplication : Application() {
    val watchRuntime: WatchRuntime by lazy { WatchRuntime(this) }

    override fun onCreate() {
        super.onCreate()
        // Keep the last crash's stack trace so the next start can put it into the diagnostics log.
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { crashFile(this).writeText(error.stackTraceToString().take(MAX_CRASH_CHARS)) }
            previous?.uncaughtException(thread, error)
        }
    }

    companion object {
        private const val MAX_CRASH_CHARS = 8_000

        fun crashFile(application: Application): File = application.filesDir.resolve("last-crash.txt")
    }
}
