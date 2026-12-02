package io.github.jonassjoh.kronaby.android.persistence

import android.content.Context
import android.content.SharedPreferences
import io.github.jonassjoh.kronaby.android.modules.ModuleMigration
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.ModuleEnablement
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.nextModuleCopy
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import java.security.MessageDigest

/** Local per-watch preferences; no raw Bluetooth address or assumed active connection is persisted. */
class WatchActionStore internal constructor(
    private val preferences: SharedPreferences,
    private val prefix: String = "",
) : ModulePreferences {
    constructor(context: Context, deviceKey: String) : this(
        context.getSharedPreferences("actions-${digest(deviceKey)}", Context.MODE_PRIVATE),
    )

    fun assignments(): List<ActionAssignment> {
        val entries = if (preferences.contains(ASSIGNMENTS)) {
            preferences.getStringSet(ASSIGNMENTS, emptySet()).orEmpty()
        } else {
            null
        }
        val assignments = AssignmentCodec.load(
            entries,
            preferences.getString(TRIGGER_BUTTON, null),
            preferences.getString(TRIGGER_GESTURE, null),
            preferences.getString(ACTION, null),
        )
        if (entries == null) saveAssignments(assignments)
        return assignments
    }

    fun saveAssignments(assignments: List<ActionAssignment>) = preferences.edit()
        .putStringSet(ASSIGNMENTS, AssignmentCodec.encode(assignments))
        .remove(TRIGGER_BUTTON).remove(TRIGGER_GESTURE).remove(ACTION).apply()

    // Button profiles and the active one, per watch.
    fun profiles(): List<io.github.jonassjoh.kronaby.core.profiles.ButtonProfile> =
        ProfileCodec.decode(preferences.getString(PROFILES, "").orEmpty())

    fun saveProfiles(
        profiles: List<io.github.jonassjoh.kronaby.core.profiles.ButtonProfile>,
        active: io.github.jonassjoh.kronaby.core.profiles.ActiveProfiles,
    ) {
        preferences.edit().putString(PROFILES, ProfileCodec.encode(profiles))
            .putString(ACTIVE_BUTTON_PROFILES, ProfileCodec.encodeActiveButtons(active)).apply {
                if (active.all == null) remove(ACTIVE_PROFILE) else putString(ACTIVE_PROFILE, active.all)
            }.apply()
    }

    fun activeProfiles() = io.github.jonassjoh.kronaby.core.profiles.ActiveProfiles(
        preferences.getString(ACTIVE_PROFILE, null),
        ProfileCodec.decodeActiveButtons(preferences.getString(ACTIVE_BUTTON_PROFILES, "").orEmpty()),
    )

    /** Moves the numbered presets of this fork's 0.7.29 into profiles, once ([PresetMigration]). */
    fun migratePresets(label: (WatchButton) -> String) {
        if (!preferences.contains(NUMBERED_PROFILES) && !preferences.contains(PRESETS)) return
        val (profiles, active) = PresetMigration.migrate(
            preferences.getString(NUMBERED_PROFILES, null),
            profiles(),
            preferences.getString(PRESETS, "").orEmpty(),
            preferences.getString(ACTIVE_PRESETS, "").orEmpty(),
            preferences.getString(ACTIVE_PROFILE, null),
            label,
        )
        saveProfiles(profiles, active)
        preferences.edit().remove(NUMBERED_PROFILES).remove(PRESETS).remove(ACTIVE_PRESETS).apply()
    }

    fun moduleEnablement(): ModuleEnablement {
        val disabled = preferences.getStringSet(DISABLED_MODULES, emptySet()).orEmpty()
        return ModuleEnablement(disabled.mapNotNull { runCatching { WatchAction.valueOf(it) }.getOrNull() }.toSet())
    }

    fun saveModuleConfiguration(
        assignments: List<ActionAssignment>,
        modules: ModuleEnablement,
        configuration: ModuleConfiguration = ModuleConfiguration {},
        action: WatchAction? = null,
    ) {
        val edit = preferences.edit()
            .putStringSet(ASSIGNMENTS, AssignmentCodec.encode(assignments))
            .putStringSet(DISABLED_MODULES, modules.disabled.map { it.name }.toSet())
            .remove(TRIGGER_BUTTON).remove(TRIGGER_GESTURE).remove(ACTION)
        configuration.writeTo(PreferenceWriter(edit, action?.let(::modulePrefix).orEmpty()))
        edit.apply()
    }

    override fun boolean(key: String, default: Boolean): Boolean = preferences.getBoolean(prefix + key, default)

    override fun integer(key: String, default: Int): Int = preferences.getInt(prefix + key, default)

    override fun string(key: String, default: String): String = preferences.getString(prefix + key, default) ?: default

    override fun edit(durable: Boolean, write: ModuleConfiguration) {
        val editor = preferences.edit()
        write.writeTo(PreferenceWriter(editor, prefix))
        if (durable) {
            check(editor.commit()) { "Could not save module recovery state" }
        } else {
            editor.apply()
        }
    }

    fun forModule(action: WatchAction): WatchActionStore = WatchActionStore(preferences, modulePrefix(action))

    fun copies(): List<WatchAction> = preferences.getStringSet(COPIED_MODULES, emptySet()).orEmpty()
        .mapNotNull { runCatching { WatchAction.valueOf(it) }.getOrNull() }
        .filter { it.number > 1 }.sortedWith(compareBy({ it.base.name }, { it.number }))

    /** Retired catalogue entries must not leave bindings or copies that the runtime cannot construct. */
    fun removeUnavailableModules(installed: Set<WatchAction>) {
        require(installed.all { it.number == 1 })
        val bindings = assignments()
        val copies = copies()
        val disabled = moduleEnablement().disabled
        val removedCopies = copies.filter { it.base !in installed }
        if (bindings.all { it.action.base in installed } && removedCopies.isEmpty() &&
            disabled.all { it.base in installed }
        ) {
            return
        }
        val edit = preferences.edit()
        removedCopies.forEach { copy ->
            preferences.all.keys.filter { it.startsWith(modulePrefix(copy)) }.forEach(edit::remove)
        }
        edit.putStringSet(ASSIGNMENTS, AssignmentCodec.encode(bindings.filter { it.action.base in installed }))
        edit.putStringSet(COPIED_MODULES, copies.filter { it.base in installed }.map { it.name }.toSet())
        edit.putStringSet(DISABLED_MODULES, disabled.filter { it.base in installed }.map { it.name }.toSet())
        check(edit.commit()) { "Could not remove unavailable modules" }
    }

    fun addCopy(
        action: WatchAction,
        configuration: ModuleConfiguration = ModuleConfiguration {},
        triggers: Set<ActionTrigger> = emptySet(),
    ): WatchAction {
        val copies = copies()
        val next = nextModuleCopy(action, copies)
        val edit = preferences.edit()
        preferences.all.keys.filter { it.startsWith(modulePrefix(next)) }.forEach(edit::remove)
        edit.putStringSet(COPIED_MODULES, (copies + next).map { it.name }.toSet())
        val assignments = assignments().map { binding ->
            if (binding.action == action && binding.trigger in triggers) binding.copy(action = next) else binding
        }
        edit.putStringSet(ASSIGNMENTS, AssignmentCodec.encode(assignments))
        edit.putStringSet(
            DISABLED_MODULES,
            preferences.getStringSet(DISABLED_MODULES, emptySet()).orEmpty() - next.name,
        )
        configuration.writeTo(PreferenceWriter(edit, modulePrefix(next)))
        check(edit.commit()) { "Could not create module copy" }
        return next
    }

    fun removeCopy(action: WatchAction) {
        require(action.number > 1)
        val edit = preferences.edit()
        preferences.all.keys.filter { it.startsWith(modulePrefix(action)) }.forEach(edit::remove)
        edit.putStringSet(COPIED_MODULES, copies().filterNot { it == action }.map { it.name }.toSet())
        edit.putStringSet(ASSIGNMENTS, AssignmentCodec.encode(assignments().filterNot { it.action == action }))
        edit.putStringSet(
            DISABLED_MODULES,
            preferences.getStringSet(DISABLED_MODULES, emptySet()).orEmpty() - action.name,
        )
        check(edit.commit()) { "Could not remove module copy" }
    }

    fun migrateCopies(action: WatchAction, migration: ModuleMigration) {
        val marker = "modules.instances.v1.${action.name}"
        if (preferences.getBoolean(marker, false)) return
        val edit = preferences.edit()
        val copies = copies().toMutableList()
        var bindings = assignments()
        val disabled = preferences.getStringSet(DISABLED_MODULES, emptySet()).orEmpty().toMutableSet()
        migration.copies.forEach { source ->
            val next = nextModuleCopy(action, copies)
            copies += next
            if (action.name in disabled) disabled += next.name
            preferences.all.keys.filter { it.startsWith(modulePrefix(next)) }.forEach(edit::remove)
            source.configuration.writeTo(PreferenceWriter(edit, modulePrefix(next)))
            bindings = bindings.map { binding ->
                if (binding.action == action &&
                    binding.trigger in source.triggers
                ) {
                    binding.copy(action = next)
                } else {
                    binding
                }
            }
        }
        migration.obsoleteKeys.forEach(edit::remove)
        edit.putStringSet(COPIED_MODULES, copies.map { it.name }.toSet())
        edit.putStringSet(ASSIGNMENTS, AssignmentCodec.encode(bindings))
        edit.putStringSet(DISABLED_MODULES, disabled)
        edit.putBoolean(marker, true)
        check(edit.commit()) { "Could not migrate module settings" }
    }

    private fun modulePrefix(action: WatchAction): String = if (action.number == 1) "" else "copy.${action.name}."

    private class PreferenceWriter(private val editor: SharedPreferences.Editor, private val prefix: String = "") :
        ModulePreferenceWriter {
        override fun string(key: String, value: String) {
            editor.putString(prefix + key, value)
        }
        override fun boolean(key: String, value: Boolean) {
            editor.putBoolean(prefix + key, value)
        }

        override fun integer(key: String, value: Int) {
            editor.putInt(prefix + key, value)
        }
    }

    internal companion object {
        private const val PROFILES = "profiles.v1"
        private const val ACTIVE_PROFILE = "profiles.active"
        private const val ACTIVE_BUTTON_PROFILES = "profiles.active.buttons"

        // Written by 0.7.29 of this fork only; read once by [migratePresets].
        private const val NUMBERED_PROFILES = "profiles.v2"
        private const val PRESETS = "presets.v1"
        private const val ACTIVE_PRESETS = "presets.active"

        /**
         * Replaces one watch's settings with another's: buttons, profiles, modules, dials. What describes the
         * target watch itself stays as it is ([KEPT]).
         */
        fun copy(context: Context, fromKey: String, toKey: String): Boolean {
            val source = context.getSharedPreferences("actions-${digest(fromKey)}", Context.MODE_PRIVATE).all
            if (source.isEmpty() || digest(fromKey) == digest(toKey)) return false
            val target = context.getSharedPreferences("actions-${digest(toKey)}", Context.MODE_PRIVATE)
            fun kept(key: String) = KEPT.any { it in key }
            val edit = target.edit()
            target.all.keys.filterNot(::kept).forEach(edit::remove)
            source.filterKeys { !kept(it) }.forEach { (key, value) ->
                when (value) {
                    is Boolean -> edit.putBoolean(key, value)
                    is Int -> edit.putInt(key, value)
                    is Long -> edit.putLong(key, value)
                    is Float -> edit.putFloat(key, value)
                    is String -> edit.putString(key, value)
                    is Set<*> -> edit.putStringSet(key, value.map { it.toString() }.toSet())
                }
            }
            return edit.commit()
        }

        // What describes the target watch itself: the face last shown, its activity (step readings, goal and how
        // they are collected), the place the watch was lost or a bookmark captured, habit history, the tally count
        // and its display marker, the pusher mode last written for the camera, and the schedules, which are stored
        // as what the watch was last sent.
        private val KEPT = listOf(
            "dial.shown", "activity.", "lost-watch.place", "location.bookmark", "habit.history", "tally.value",
            "display.restore_time", "camera.", "schedule.",
        )

        fun digest(deviceKey: String): String = MessageDigest.getInstance("SHA-256").digest(deviceKey.toByteArray())
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

        const val TRIGGER_BUTTON = "trigger.button"
        const val TRIGGER_GESTURE = "trigger.gesture"
        const val ACTION = "action"
        const val ASSIGNMENTS = "assignments.v2"
        const val COPIED_MODULES = "modules.copies.v1"
        const val DISABLED_MODULES = "modules.disabled.v1"
    }
}
