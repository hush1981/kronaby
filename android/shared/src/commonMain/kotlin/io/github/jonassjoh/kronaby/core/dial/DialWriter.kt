package io.github.jonassjoh.kronaby.core.dial

import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchProtocol

/** Writes default dials only. Never sends comp_btn, triggers or legacy complications. */
class DialWriter(private val watch: WatchCommandClient) {
    private var mainEngaged = false

    suspend fun showMain(hands: HandAngles) {
        check(watch.hasCommand(WatchCommand.DEFAULT_COMPLICATIONS) && watch.hasCommand(WatchCommand.REMOTE_DATA))
        watch.send(WatchCommand.REMOTE_DATA) { WatchProtocol.remoteHandAngles(it, hands.hour, hands.minute) }
        if (!mainEngaged) {
            watch.send(WatchCommand.DEFAULT_COMPLICATIONS, WatchProtocol::mainRemoteDisplay)
            mainEngaged = true
        }
    }

    suspend fun returnToTime() {
        watch.send(WatchCommand.DEFAULT_COMPLICATIONS, WatchProtocol::normalTimeDisplay)
        reset()
    }

    fun reset() {
        mainEngaged = false
    }

    suspend fun clock(fields: List<Int>, utcOffset: Boolean) {
        watch.send(WatchCommand.DATETIME) { WatchProtocol.clockTime(it, fields, utcOffset) }
    }

    suspend fun show(modes: List<Int>, hands: List<HandAngles>?, timezone: Pair<Int, Int>?) {
        reset()
        require(modes.size in 1..3)
        check(watch.hasCommand(WatchCommand.DEFAULT_COMPLICATIONS))
        check(timezone == null || watch.hasCommand(WatchCommand.TIMEZONE))
        check(hands == null || watch.hasCommand(WatchCommand.REMOTE_DATA))
        if (timezone != null) {
            watch.send(WatchCommand.TIMEZONE) { WatchProtocol.timezone(it, timezone.first, timezone.second) }
        }
        if (hands != null) {
            require(hands.size in 1..modes.size)
            watch.send(WatchCommand.REMOTE_DATA) { WatchProtocol.remoteDials(it, hands) }
        }
        watch.send(WatchCommand.DEFAULT_COMPLICATIONS) { WatchProtocol.defaultDials(it, modes) }
    }
}
