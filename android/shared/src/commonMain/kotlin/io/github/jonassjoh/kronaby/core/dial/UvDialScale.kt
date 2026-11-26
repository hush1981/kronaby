package io.github.jonassjoh.kronaby.core.dial

/** APK 12.14.4 UvIndexModelKt: caps prevent high UV values wrapping to a misleading low value. */
enum class UvDialScale(val divisor: Double, val maximum: Double) {
    TWELVE(12.0, 11.0),
    TWENTY_FOUR(24.0, 23.0),
    THIRTY_ONE(30.0, 29.0),
}

fun uvDialScale(capabilities: DialCapabilities, index: Int): UvDialScale? {
    if (index !in 0 until capabilities.faceCount) return null
    return capabilities.uvScales[index] ?: UvDialScale.TWELVE.takeIf { index == 0 }
}

internal fun reportedUvScale(mask: Int): UvDialScale? = when {
    mask and (1 shl 0) != 0 -> UvDialScale.TWELVE
    mask and (1 shl 1) != 0 -> UvDialScale.TWENTY_FOUR
    mask and (1 shl 2) != 0 -> UvDialScale.TWELVE
    mask and (1 shl 4) != 0 -> UvDialScale.THIRTY_ONE
    else -> null
}
