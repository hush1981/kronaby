package io.github.jonassjoh.kronaby.core.actions

import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.dial.clockHands
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand

enum class TransitMode {
    TRAIN,
    METRO,
    TRAM,
    BUS,
    FERRY,
    ON_DEMAND,
    NATIONAL_TRAIN,
    ACCESSIBLE_BUS,
}

data class TransitStop(val id: String, val name: String, val locality: String = "") {
    val displayName: String get() = if (locality.isBlank() ||
        name.endsWith("($locality)")
    ) {
        name
    } else {
        "$name ($locality)"
    }
    init {
        require(id.length in 1..64 && id.all(Char::isDigit))
        require(name.isNotBlank() && name.length <= 256)
    }
}

data class TransitRoute(
    val origin: TransitStop,
    val destination: TransitStop,
    val modes: Set<TransitMode> = TransitMode.entries.toSet(),
) {
    init {
        require(origin.id != destination.id && modes.isNotEmpty())
    }
}

data class TransitDeparture(
    val epochSeconds: Long,
    val realtime: Boolean,
    val line: String,
    val boardingStop: String,
    val delaySeconds: Long = 0,
    val cancelled: Boolean = false,
)

/** Provider boundary allows additional networks without coupling watch behavior to a vendor's JSON. */
interface TransitService {
    suspend fun stops(refresh: Boolean = false): List<TransitStop>
    suspend fun searchStops(query: String): List<TransitStop> = stops().filter {
        it.displayName.contains(query, ignoreCase = true)
    }
    suspend fun departures(route: TransitRoute, nowSeconds: Long): List<TransitDeparture>
}

class NextDepartureFeature(watch: WatchCommandClient, action: WatchAction = WatchAction.NEXT_DEPARTURE) :
    ButtonActionFeature(
        watch,
        action,
        setOf(WatchCommand.BUTTON, WatchCommand.DEFAULT_COMPLICATIONS, WatchCommand.REMOTE_DATA),
    )

fun departureHands(hour: Int, minute: Int) = clockHands(hour, minute)

fun earliestDeparture(departures: List<TransitDeparture>, nowSeconds: Long): TransitDeparture? =
    upcomingDepartures(departures, nowSeconds).firstOrNull()

fun upcomingDepartures(departures: List<TransitDeparture>, nowSeconds: Long): List<TransitDeparture> =
    departures.filter { !it.cancelled && it.epochSeconds >= nowSeconds }
        .distinctBy { Triple(it.epochSeconds, it.line, it.boardingStop) }.sortedBy { it.epochSeconds }.take(3)
