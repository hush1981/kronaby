package io.github.jonassjoh.kronaby.android.persistence

import io.github.jonassjoh.kronaby.android.dial.DialSettingsCodec
import io.github.jonassjoh.kronaby.core.profiles.ActiveProfiles
import io.github.jonassjoh.kronaby.core.profiles.ButtonProfile
import io.github.jonassjoh.kronaby.core.profiles.ProfileNotifications
import io.github.jonassjoh.kronaby.core.profiles.ProfilePlace
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.schedules.AlarmScheduleCodec

/**
 * One profile per line: name, days, start, end, lat, lon, radius, assignments (";"-joined), notifications, button
 * (empty = all buttons), watch face (the three dials, empty = none saved), alarms (empty = none saved) —
 * tab-separated. Older lines have eight fields (no notifications), nine (no button) or ten (no face and alarms).
 */
internal object ProfileCodec {
    fun encode(profiles: List<ButtonProfile>): String = profiles.joinToString("\n") { p ->
        listOf(
            clean(p.name),
            p.days.toString(),
            p.startMinute.toString(),
            p.endMinute.toString(),
            p.place?.latitude?.toString().orEmpty(),
            p.place?.longitude?.toString().orEmpty(),
            p.place?.radiusMeters?.toString().orEmpty(),
            AssignmentCodec.encode(p.assignments).sorted().joinToString(";"),
            p.notifications.name,
            p.button?.name.orEmpty(),
            p.face?.joinToString(DIALS) { DialSettingsCodec.encode(it) }.orEmpty(),
            p.alarms?.let(AlarmScheduleCodec::encode).orEmpty(),
        ).joinToString("\t")
    }

    fun decode(text: String): List<ButtonProfile> = text.lines().mapNotNull { line ->
        runCatching {
            val f = line.split('\t')
            require(f.size in 8..12 && f[0].isNotBlank())
            val place = if (f[4].isNotBlank() && f[5].isNotBlank()) {
                ProfilePlace(f[4].toDouble(), f[5].toDouble(), f[6].toIntOrNull() ?: ProfilePlace.DEFAULT_RADIUS)
            } else {
                null
            }
            val button = f.getOrNull(9)?.takeIf { it.isNotEmpty() }?.let(WatchButton::valueOf)
            ButtonProfile(
                f[0],
                // A one-button profile only holds gestures of its own button.
                AssignmentCodec.decode(f[7].split(';').filter { it.isNotBlank() }.toSet())
                    .filter { button == null || it.trigger.button == button },
                f[1].toInt(),
                f[2].toInt(),
                f[3].toInt(),
                place,
                ProfileNotifications.entries.firstOrNull { it.name == f.getOrNull(8) } ?: ProfileNotifications.ALL,
                button,
                // Only a profile for all buttons brings a watch face and alarms.
                f.getOrNull(10)?.takeIf { it.isNotEmpty() && button == null }?.split(DIALS)
                    ?.mapNotNull(DialSettingsCodec::decode)?.takeIf { it.size == DIAL_COUNT },
                f.getOrNull(11)?.takeIf { it.isNotEmpty() && button == null }?.let(AlarmScheduleCodec::decode),
            )
        }.getOrNull()
    }.distinctBy { it.name }

    /** The one-button profiles in use: one line per button, "button, name", tab-separated. */
    fun encodeActiveButtons(active: ActiveProfiles): String =
        active.buttons.entries.sortedBy { it.key.wireId }.joinToString("\n") { "${it.key.name}\t${clean(it.value)}" }

    fun decodeActiveButtons(text: String): Map<WatchButton, String> = text.lines().mapNotNull { line ->
        runCatching {
            val (button, name) = line.split('\t')
            WatchButton.valueOf(button) to name.also { require(it.isNotBlank()) }
        }.getOrNull()
    }.toMap()

    private fun clean(name: String) = name.replace('\t', ' ').replace('\n', ' ')

    // Between the three dials; their own fields are "|"-separated.
    private const val DIALS = "\u001E"
    private const val DIAL_COUNT = 3
}
