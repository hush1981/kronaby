package io.github.jonassjoh.kronaby.core.actions

/** Phone location only. Coordinates never imply the watch has GPS or reveal its independent location. */
data class SavedPlace(val latitude: Double, val longitude: Double, val accuracyMeters: Double, val capturedAt: Long) {
    init {
        require(latitude.isFinite() && latitude in -90.0..90.0)
        require(longitude.isFinite() && longitude in -180.0..180.0)
        require(accuracyMeters.isFinite() && accuracyMeters >= 0)
        require(capturedAt in 0..253_402_300_799_000L)
    }

    fun encode(): String = "1;$latitude;$longitude;$accuracyMeters;$capturedAt"
    override fun toString(): String = "SavedPlace(redacted)"

    companion object {
        const val MAX_FIX_AGE_MILLIS = 120_000L
        fun recent(ageMillis: Long): Boolean = ageMillis in 0..MAX_FIX_AGE_MILLIS
        fun decode(text: String): SavedPlace? = runCatching {
            require(text.length <= 256)
            val fields = text.split(';')
            require(fields.size == 5 && fields[0] == "1")
            SavedPlace(fields[1].toDouble(), fields[2].toDouble(), fields[3].toDouble(), fields[4].toLong())
        }.getOrNull()
    }
}
