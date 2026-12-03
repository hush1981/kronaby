package io.github.jonassjoh.kronaby.core.profiles

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.dial.DialSettings
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.schedules.WeeklyAlarm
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
 * What a profile for all buttons can bring along. A part that is shared by all profiles stays as it is when such
 * a profile is applied; otherwise every profile for all buttons keeps its own.
 */
enum class ProfilePart(val button: WatchButton? = null) {
    TOP(WatchButton.TOP),
    CROWN(WatchButton.CROWN),
    BOTTOM(WatchButton.BOTTOM),
    WATCH_FACE,
    ALARMS,
    ;

    companion object {
        /** Buttons follow the profile; watch face and alarms are the same in every profile. */
        val SHARED_BY_DEFAULT = setOf(WATCH_FACE, ALARMS)

        fun buttons(shared: Set<ProfilePart>): Set<WatchButton> = shared.mapNotNull { it.button }.toSet()
    }
}

/**
 * A named set of button assignments for one watch: for all three buttons, or for one [button] only, which then
 * replaces just that button's gestures. A profile for all buttons can switch in automatically with a time window
 * and/or a place; a one-button profile is only applied by hand or by the Switch button profile action.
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
    // Null = all buttons.
    val button: WatchButton? = null,
    // What the three dials show and the watch alarms, for a profile for all buttons when these are not shared by
    // all profiles. Null = not saved yet: the profile takes over what the watch has when it is first applied.
    val face: List<DialSettings>? = null,
    val alarms: List<WeeklyAlarm>? = null,
) {
    val automatic: Boolean get() = button == null && (days != 0 || place != null)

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

/** The profiles in use: one for all buttons and, on top of it, one for each button that has its own. */
data class ActiveProfiles(val all: String? = null, val buttons: Map<WatchButton, String> = emptyMap()) {
    fun of(button: WatchButton?): String? = if (button == null) all else buttons[button]

    fun uses(profile: ButtonProfile): Boolean = of(profile.button) == profile.name
}

/** What [ProfileSwitch.part] asks for: [write] goes to the watch, [store] into the profile in use. */
data class PartStep<T : Any>(val owner: String?, val write: T? = null, val store: T? = null)

/** Switching profiles, by hand or from a watch button. */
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

    /**
     * The buttons after applying [profile]: a profile for all buttons replaces everything, a one-button profile
     * only that button's gestures.
     */
    fun apply(
        profile: ButtonProfile,
        current: List<ActionAssignment>,
        switcher: ActionAssignment? = null,
        shared: Set<WatchButton> = emptySet(),
    ): List<ActionAssignment> {
        val button = profile.button ?: return layout(
            // A button shared by all profiles keeps its gestures.
            profile.assignments.filter { it.trigger.button !in shared } +
                current.filter { it.trigger.button in shared },
            switcher,
        )
        val own = layout(
            profile.assignments.filter { it.trigger.button == button },
            switcher?.takeIf { it.trigger.button == button },
        )
        return current.filter { it.trigger.button != button } + own
    }

    /**
     * A profile for all buttons ends every one-button profile, except on a button shared by all profiles; a
     * one-button profile takes over its button.
     */
    fun activate(
        active: ActiveProfiles,
        profile: ButtonProfile,
        shared: Set<WatchButton> = emptySet(),
    ): ActiveProfiles = profile.button?.let { active.copy(buttons = active.buttons + (it to profile.name)) }
        ?: ActiveProfiles(profile.name, active.buttons.filterKeys { it in shared })

    /**
     * One step of keeping a part that is not shared (watch face, alarms) in step with the profile for all buttons
     * in use. [owner] is the profile whose part the watch has now, [saved] what the profile in use holds and
     * [live] what the watch has. The profile's part is written when another profile's is on the watch; once it is
     * there, changes on the watch are saved back into the profile. A profile without a saved part takes over what
     * the watch has.
     */
    fun <T : Any> part(active: String?, owner: String?, saved: T?, live: T): PartStep<T> = when {
        active == null -> PartStep(null)
        owner == active -> PartStep(active, store = live.takeIf { it != saved })
        saved == null -> PartStep(active, store = live)
        saved == live -> PartStep(active)
        else -> PartStep(owner, write = saved)
    }

    /**
     * Keeps the profiles in use in step with button edits, so switching back restores them. A button with its own
     * profile saves into that one; the profile for all buttons keeps what it held for such a button.
     */
    fun follow(
        profiles: List<ButtonProfile>,
        active: ActiveProfiles,
        current: List<ActionAssignment>,
    ): List<ButtonProfile> {
        val own = active.buttons.filter { (button, name) -> profiles.any { it.name == name && it.button == button } }
        return profiles.map { profile ->
            val button = profile.button
            when {
                button != null && own[button] == profile.name ->
                    profile.copy(assignments = current.filter { it.trigger.button == button })

                button == null && profile.name == active.all -> profile.copy(
                    assignments = profile.assignments.filter { it.trigger.button in own } +
                        current.filter { it.trigger.button !in own },
                )

                else -> profile
            }
        }
    }

    /**
     * Confirmation of a one-button profile on the main hands: the hour hand points to the button (2 top, 3 crown,
     * 4 bottom, where the pushers sit on the case), the minute hand to the hour mark of the profile's place among
     * that button's profiles (12 for the twelfth).
     */
    fun hands(button: WatchButton, position: Int): HandAngles {
        val hour = when (button) {
            WatchButton.TOP -> 2
            WatchButton.CROWN -> 3
            WatchButton.BOTTOM -> 4
        }
        return HandAngles(hour * DEGREES_PER_HOUR, position.coerceAtLeast(1) % 12 * DEGREES_PER_HOUR)
    }

    private const val DEGREES_PER_HOUR = 30
}
