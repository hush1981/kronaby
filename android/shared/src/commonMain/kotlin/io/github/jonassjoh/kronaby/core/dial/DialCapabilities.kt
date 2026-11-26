package io.github.jonassjoh.kronaby.core.dial

/** Capability field numbers come from APK 12.14.4 Capabilities; these are not command IDs. */
data class DialCapabilities(
    val faceCount: Int = 0,
    val remoteDataFix: Boolean = false,
    val utcOffset: Boolean = false,
    val hundredScaleDials: Set<Int> = emptySet(),
    val dateScaleDials: Set<Int> = emptySet(),
    val weekdayScaleDials: Set<Int> = emptySet(),
    val uvScales: Map<Int, UvDialScale> = emptyMap(),
    val handCounts: List<Int> = emptyList(),
) {
    companion object {
        fun parse(fields: Map<Long, Any?>): DialCapabilities {
            val modern = fields[21L]
            val legacy = fields[1L]
            val faces = (modern ?: legacy) as? List<*> ?: emptyList<Any>()
            require(faces.size in 0..3) { "Unsupported dial layout" }
            faces.forEach { face ->
                require(face is List<*>) { "Invalid dial definition" }
                val hands = if (modern != null) face.getOrNull(0) as? List<*> else face
                require(hands != null && hands.size in 1..2 && hands.all { it is Long && it in 1..65535 }) {
                    "Invalid hand definition"
                }
                if (modern != null) {
                    require(face.getOrNull(1) is Long && (face[1] as Long) in 0..255)
                    require(face.getOrNull(2) is Long && (face[2] as Long) in 0..8)
                }
            }
            fun flag(key: Long): Boolean {
                val value = fields[key] ?: return false
                require(value is Boolean) { "Invalid dial capability flag" }
                return value
            }
            val hundredScaleDials = faces.indices.filter { index ->
                if (modern != null) {
                    // Capabilities.getSupportedScales: Scale.ZeroToHundred position 3 in the scale bitmask.
                    val face = faces[index] as List<*>
                    (face[1] as Long).toInt() and (1 shl 3) != 0
                } else {
                    // Official field-1 fallback assigns ZeroToHundred and ZeroToTwelve to each subdial.
                    index > 0
                }
            }.toSet()
            fun explicitScaleDials(position: Int): Set<Int> = faces.indices.filter { index ->
                // Calendar scales are never implied by the official field-1 legacy fallback.
                modern != null && ((faces[index] as List<*>)[1] as Long).toInt() and (1 shl position) != 0
            }.toSet()
            return DialCapabilities(
                faces.size,
                flag(4),
                flag(37),
                hundredScaleDials,
                explicitScaleDials(4), // Scale.ZeroToThirtyOne
                explicitScaleDials(5), // Scale.DaysOfWeek
                faces.indices.mapNotNull { index ->
                    val scale = if (modern != null) {
                        reportedUvScale(((faces[index] as List<*>)[1] as Long).toInt())
                    } else {
                        UvDialScale.TWELVE
                    }
                    scale?.let { index to it }
                }.toMap(),
                faces.map { face ->
                    val definition = face as List<*>
                    if (modern != null) (definition[0] as List<*>).size else definition.size
                },
            )
        }
    }
}
