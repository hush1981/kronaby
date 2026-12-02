package io.github.jonassjoh.kronaby.android.persistence

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.profiles.ButtonPresets
import io.github.jonassjoh.kronaby.core.profiles.ButtonProfile
import io.github.jonassjoh.kronaby.core.profiles.ProfileNotifications
import io.github.jonassjoh.kronaby.core.profiles.ProfilePlace
import io.github.jonassjoh.kronaby.core.protocol.WatchButton

/**
 * One profile per line: name, days, start, end, lat, lon, radius, presets ("button=number", comma-separated),
 * notifications — tab-separated. Before profiles pointed to presets the eighth field held the profile's own
 * assignments (";"-joined); the oldest of those lines have no notifications field.
 */
internal object ProfileCodec {
    fun encode(profiles: List<ButtonProfile>): String = profiles.joinToString("\n") { p ->
        listOf(
            p.name.replace('\t', ' ').replace('\n', ' '),
            p.days.toString(),
            p.startMinute.toString(),
            p.endMinute.toString(),
            p.place?.latitude?.toString().orEmpty(),
            p.place?.longitude?.toString().orEmpty(),
            p.place?.radiusMeters?.toString().orEmpty(),
            p.numbers().entries.joinToString(",") { "${it.key.name}=${it.value}" },
            p.notifications.name,
        ).joinToString("\t")
    }

    fun decode(text: String): List<ButtonProfile> = lines(text) { profile, presets ->
        profile.copy(
            presets = presets.split(',').mapNotNull { entry ->
                runCatching {
                    val (button, number) = entry.split('=')
                    WatchButton.valueOf(button) to number.toInt().also { require(it in ButtonPresets.NUMBERS) }
                }.getOrNull()
            }.toMap(),
        )
    }.distinctBy { it.name }

    /** Profiles saved with their own assignments, for the one-time move into presets. */
    fun decodeLegacy(text: String): List<Pair<ButtonProfile, List<ActionAssignment>>> = lines(text) { profile, own ->
        profile to AssignmentCodec.decode(own.split(';').filter { it.isNotBlank() }.toSet())
    }.distinctBy { it.first.name }

    private fun <T : Any> lines(text: String, build: (ButtonProfile, String) -> T): List<T> = text.lines().mapNotNull {
        runCatching { build(profile(it.split('\t')), it.split('\t')[7]) }.getOrNull()
    }

    private fun profile(f: List<String>): ButtonProfile {
        require(f.size in 8..9 && f[0].isNotBlank())
        val place = if (f[4].isNotBlank() && f[5].isNotBlank()) {
            ProfilePlace(f[4].toDouble(), f[5].toDouble(), f[6].toIntOrNull() ?: ProfilePlace.DEFAULT_RADIUS)
        } else {
            null
        }
        return ButtonProfile(
            name = f[0],
            days = f[1].toInt(),
            startMinute = f[2].toInt(),
            endMinute = f[3].toInt(),
            place = place,
            notifications = ProfileNotifications.entries.firstOrNull { it.name == f.getOrNull(8) }
                ?: ProfileNotifications.ALL,
        )
    }
}
