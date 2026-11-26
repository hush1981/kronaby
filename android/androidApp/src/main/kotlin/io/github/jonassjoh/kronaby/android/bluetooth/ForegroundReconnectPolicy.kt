package io.github.jonassjoh.kronaby.android.bluetooth

/** One automatic attempt per foreground visit; explicit requests can wait for permission or cleanup. */
internal class ForegroundReconnectPolicy {
    var isForeground = false
        private set
    private var attempted = false
    private var explicitRequest = false

    fun enterForeground() {
        if (!isForeground) attempted = false
        isForeground = true
    }

    fun leaveForeground() {
        isForeground = false
        explicitRequest = false
    }

    fun requestReconnect() {
        explicitRequest = true
    }

    fun suppress() {
        attempted = true
        explicitRequest = false
    }

    fun claimAttempt(autoConnect: Boolean, ready: Boolean): Boolean {
        if (!isForeground || !ready || (!explicitRequest && (!autoConnect || attempted))) return false
        suppress()
        return true
    }
}
