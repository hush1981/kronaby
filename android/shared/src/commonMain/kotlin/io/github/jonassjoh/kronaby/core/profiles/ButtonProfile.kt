package io.github.jonassjoh.kronaby.core.profiles

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Where a profile applies: a saved place and a radius around it. */
data class ProfilePlace(val latitude: Double, val longitude: Double, val radiusMeters: Int = DEFAULT_RADIUS) {
    fun contains(latitude: Double, longitude: Double): Boolean = distanceMeters(latitude, longitude) <= radiusMeters

    fun distanceMeters(latitude: Double, longitude: Double): Double {
        val phi1 = Math.toRadians(this.latitude)
        val phi2 = Math.toRadians(latitude)
        val dPhi = Math.toRadians(latitude - this.latitude)
        val dLambda = Math.toRadians(longitude - this.longitude)
        val a = sin(dPhi / 2).pow(2) + cos(phi1) * cos(phi2) * sin(dLambda / 2).pow(2)
        return 2 * EARTH_RADIUS_METERS * asin(sqrt(a))
    }

    companion object {
        const val DEFAULT_RADIUS = 200
        private const val EARTH_RADIUS_METERS = 6_371_000.0
    }
}

/** What reaches the watch while a profile applies. */
enum class ProfileNotifications { ALL, CALLS_ONLY, NONE }

/**
 * A named set of button assignments for one watch. With a time window and/or a place it switches in
 * automatically; without either it is only applied by hand.
 */
data class ButtonProfile(
    val name: String,
    val assignments: List<ActionAssignment>,
    // ISO weekday bits 1–7 (Mon–Sun); 0 = no time rule.
    val days: Int = 0,
    val startMinute: Int = 8 * 60,
    val endMinute: Int = 17 * 60,
    val place: ProfilePlace? = null,
    val notifications: ProfileNotifications = ProfileNotifications.ALL,
) {
    val automatic: Boolean get() = days != 0 || place != null

    /**
     * True when every rule that is set holds. An overnight window (end < start) belongs to the day it starts on.
     * [here] is the phone's last known position, if any; a place rule never matches without it.
     */
    fun matches(minuteOfDay: Int, isoDayOfWeek: Int, here: Pair<Double, Double>?): Boolean {
        if (!automatic) return false
        if (days != 0) {
            val overnight = endMinute < startMinute
            val startDay = if (overnight &&
                minuteOfDay < endMinute
            ) {
                (if (isoDayOfWeek == 1) 7 else isoDayOfWeek - 1)
            } else {
                isoDayOfWeek
            }
            if (days and (1 shl startDay) == 0) return false
            val inside = if (overnight) {
                minuteOfDay >= startMinute || minuteOfDay < endMinute
            } else {
                minuteOfDay in
                    startMinute until endMinute
            }
            if (!inside) return false
        }
        if (place != null && (here == null || !place.contains(here.first, here.second))) return false
        return true
    }
}

object ProfileSelection {
    /** The first automatic profile whose rules hold, in list order; null keeps the current buttons. */
    fun select(profiles: List<ButtonProfile>, minuteOfDay: Int, isoDayOfWeek: Int, here: Pair<Double, Double>?) =
        profiles.firstOrNull { it.matches(minuteOfDay, isoDayOfWeek, here) }
}

/** Switching profiles from a watch button. */
object ProfileSwitch {
    /** The profile after [active] in list order, wrapping around; null when there is no other profile. */
    fun next(names: List<String>, active: String?): String? =
        names.getOrNull((names.indexOf(active) + 1) % names.size.coerceAtLeast(1))?.takeIf { it != active }

    /**
     * The layout to apply: [target], plus the gesture that switched when the target leaves it free, so the same
     * gesture can switch back.
     */
    fun layout(target: List<ActionAssignment>, switcher: ActionAssignment?): List<ActionAssignment> =
        if (switcher == null || target.any { it.trigger == switcher.trigger }) target else target + switcher
}
