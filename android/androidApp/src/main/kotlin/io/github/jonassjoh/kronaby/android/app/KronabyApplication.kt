package io.github.jonassjoh.kronaby.android.app

import android.app.Application

class KronabyApplication : Application() {
    val watchRuntime: WatchRuntime by lazy { WatchRuntime(this) }
}
