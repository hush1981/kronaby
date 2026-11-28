package io.github.jonassjoh.kronaby.core.protocol

/** Known wire names, resolved to each watch's discovered numeric IDs at runtime. */
enum class WatchCommand(val wireName: String) {
    BATTERY("bat"),
    ERROR("error"),
    ALARMS("alarm"),
    STILLNESS("stillness"),
    DO_NOT_DISTURB("dnd"),
    SHOW_VIEW("show_view"),
    STEPS_DAY("steps_day"),
    STEPS_TARGET("steps_target"),
    VIBRATOR_START("vibrator_start"),
    VIBRATOR_END("vibrator_end"),
    BUTTON("button"),
    MAP_BUILDINFO("map_buildinfo"),
    STATUS_BUILDINFO("status_buildinfo"),
    CAPABILITIES("cap"),
    DEFAULT_COMPLICATIONS("comp_def"),
    REMOTE_DATA("remote_data"),
    DATETIME("datetime"),
    TIMEZONE("timezone"),
    RECALIBRATE("recalibrate"),
    RECALIBRATE_HAND("recalibrate_hand"),
    RECALIBRATE_MOVE("recalibrate_move"),
    VIBRATOR_CONFIG("vibrator_config"),
    TRIGGERS("triggers"),
    ONBOARDING_DONE("onboarding_done"),
}
