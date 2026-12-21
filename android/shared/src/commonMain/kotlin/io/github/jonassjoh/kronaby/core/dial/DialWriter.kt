package io.github.jonassjoh.kronaby.core.dial

import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchProtocol

/**
 * The only sender of `comp_def` and `remote_data`; never sends comp_btn, triggers or legacy complications.
 *
 * Both commands are positional (main, small dial 1, small dial 2), so the user's dial lock is a prefix length:
 * modes and hand pairs past [writableFaces] are dropped, and nothing is written when it is 0. A shorter `comp_def`
 * is assumed to leave later faces untouched, as the tally's main-only list already relies on (not yet verified on
 * hardware for every model). Dial writes return false when the lock prevented them.
 */
class DialWriter(private val watch: WatchCommandClient, private val writableFaces: () -> Int) {
    private var mainEngaged = false

    // Remote slots that got their validity on this connection; a writer lives for one connection.
    private var configuredSlots = 0

    /** Faces this app may change now, from the main dial onwards. */
    val writable: Int get() = writableFaces().coerceIn(0, MAX_FACES)

    /**
     * Hands on the main dial. [faceModes] and [faceHands] are the face shown until now: when its small dials show
     * remote values, they are written along. On the Apex a main-only write left the right small dial's hand on 0
     * (reported 2026-12-21), so its value and mode are repeated instead of relying on the watch keeping them.
     */
    suspend fun showMain(
        hands: HandAngles,
        faceModes: List<Int>? = null,
        faceHands: List<HandAngles>? = null,
    ): Boolean {
        val limit = writable
        if (limit < 1) return false
        check(watch.hasCommand(WatchCommand.DEFAULT_COMPLICATIONS) && watch.hasCommand(WatchCommand.REMOTE_DATA))
        val smallHands = faceHands.orEmpty().drop(1).take(limit - 1)
        val smallModes = faceModes.orEmpty().drop(1).take(limit - 1).takeIf { smallHands.isNotEmpty() }.orEmpty()
        if (smallHands.isEmpty()) {
            watch.send(WatchCommand.REMOTE_DATA) { WatchProtocol.remoteHandAngles(it, hands.hour, hands.minute) }
        } else {
            watch.send(WatchCommand.REMOTE_DATA) { WatchProtocol.remoteDials(it, listOf(hands) + smallHands) }
        }
        if (!mainEngaged) {
            if (smallModes.isEmpty()) {
                watch.send(WatchCommand.DEFAULT_COMPLICATIONS, WatchProtocol::mainRemoteDisplay)
            } else {
                watch.send(WatchCommand.DEFAULT_COMPLICATIONS) {
                    WatchProtocol.defaultDials(it, listOf(MAIN_REMOTE_MODE) + smallModes)
                }
            }
            mainEngaged = true
        }
        return true
    }

    suspend fun returnToTime(): Boolean {
        reset()
        if (writable < 1) return false
        check(watch.hasCommand(WatchCommand.DEFAULT_COMPLICATIONS))
        watch.send(WatchCommand.DEFAULT_COMPLICATIONS, WatchProtocol::normalTimeDisplay)
        return true
    }

    fun reset() {
        mainEngaged = false
    }

    /** The watch clock is not a dial; the watch-face mode alone decides whether it is written. */
    suspend fun clock(fields: List<Int>, utcOffset: Boolean) {
        watch.send(WatchCommand.DATETIME) { WatchProtocol.clockTime(it, fields, utcOffset) }
    }

    /**
     * [modesOnWatch]: the watch already shows these modes and only the remote values are refreshed; `comp_def` is
     * then left out. Before the first remote values of a connection the slots get their validity
     * (`remote_data_config`): without it the Apex showed a small dial's value for seconds only.
     */
    suspend fun show(
        modes: List<Int>,
        hands: List<HandAngles>?,
        timezone: Pair<Int, Int>?,
        modesOnWatch: Boolean = false,
    ): Boolean {
        reset()
        require(modes.size in 1..MAX_FACES)
        require(hands == null || hands.size in 1..modes.size)
        val limit = writable
        if (limit == 0) return false
        val allowedModes = modes.take(limit)
        val allowedHands = hands?.take(limit)
        // The native world-time offset only matters to a face this app may select as world time.
        val allowedTimezone = timezone?.takeIf { NATIVE_WORLD_TIME_MODE in allowedModes }
        check(watch.hasCommand(WatchCommand.DEFAULT_COMPLICATIONS))
        check(allowedTimezone == null || watch.hasCommand(WatchCommand.TIMEZONE))
        check(allowedHands == null || watch.hasCommand(WatchCommand.REMOTE_DATA))
        if (allowedTimezone != null) {
            watch.send(WatchCommand.TIMEZONE) {
                WatchProtocol.timezone(it, allowedTimezone.first, allowedTimezone.second)
            }
        }
        if (allowedHands != null) {
            if (allowedHands.size > configuredSlots && watch.hasCommand(WatchCommand.REMOTE_DATA_CONFIG)) {
                watch.send(WatchCommand.REMOTE_DATA_CONFIG) { WatchProtocol.remoteDataConfig(it, allowedHands.size) }
                configuredSlots = allowedHands.size
            }
            watch.send(WatchCommand.REMOTE_DATA) { WatchProtocol.remoteDials(it, allowedHands) }
        }
        if (!modesOnWatch || allowedHands == null) {
            watch.send(WatchCommand.DEFAULT_COMPLICATIONS) { WatchProtocol.defaultDials(it, allowedModes) }
        }
        return true
    }

    companion object {
        /** Main dial plus two small dials: the longest `comp_def` and `remote_data` lists this app writes. */
        const val MAX_FACES = 3

        /** `comp_def` world-time mode, driven by the `timezone` offset. */
        const val NATIVE_WORLD_TIME_MODE = 1

        /** `comp_def` mode for hands the phone sets on the main dial. */
        const val MAIN_REMOTE_MODE = 3
    }
}
