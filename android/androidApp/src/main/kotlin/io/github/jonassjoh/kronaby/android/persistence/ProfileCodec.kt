package io.github.jonassjoh.kronaby.android.persistence

import io.github.jonassjoh.kronaby.core.profiles.ButtonProfile
import io.github.jonassjoh.kronaby.core.profiles.ProfilePlace

/** One profile per line: name, days, start, end, lat, lon, radius, assignments (";"-joined) — tab-separated. */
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
            AssignmentCodec.encode(p.assignments).sorted().joinToString(";"),
        ).joinToString("\t")
    }

    fun decode(text: String): List<ButtonProfile> = text.lines().mapNotNull { line ->
        runCatching {
            val f = line.split('\t')
            require(f.size == 8 && f[0].isNotBlank())
            val place = if (f[4].isNotBlank() && f[5].isNotBlank()) {
                ProfilePlace(f[4].toDouble(), f[5].toDouble(), f[6].toIntOrNull() ?: ProfilePlace.DEFAULT_RADIUS)
            } else {
                null
            }
            ButtonProfile(
                f[0],
                AssignmentCodec.decode(f[7].split(';').filter { it.isNotBlank() }.toSet()),
                f[1].toInt(),
                f[2].toInt(),
                f[3].toInt(),
                place,
            )
        }.getOrNull()
    }.distinctBy { it.name }
}
