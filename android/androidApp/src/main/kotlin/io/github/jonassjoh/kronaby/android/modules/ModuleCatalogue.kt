package io.github.jonassjoh.kronaby.android.modules

import android.content.Context
import io.github.jonassjoh.kronaby.android.dial.DialController
import io.github.jonassjoh.kronaby.android.modules.automation.HomeAssistantModule
import io.github.jonassjoh.kronaby.android.modules.automation.IntentBroadcastModule
import io.github.jonassjoh.kronaby.android.modules.automation.MacroModule
import io.github.jonassjoh.kronaby.android.modules.automation.SlideModule
import io.github.jonassjoh.kronaby.android.modules.dial.CycleDialModule
import io.github.jonassjoh.kronaby.android.modules.dial.TemporaryDialModule
import io.github.jonassjoh.kronaby.android.modules.feedback.MorseTimeModule
import io.github.jonassjoh.kronaby.android.modules.habit.HabitTrackerModule
import io.github.jonassjoh.kronaby.android.modules.location.LocationBookmarkModule
import io.github.jonassjoh.kronaby.android.modules.media.MediaNextTrackModule
import io.github.jonassjoh.kronaby.android.modules.media.MediaPlayModule
import io.github.jonassjoh.kronaby.android.modules.media.MediaPlayPauseModule
import io.github.jonassjoh.kronaby.android.modules.media.MediaPreviousTrackModule
import io.github.jonassjoh.kronaby.android.modules.media.VolumeDownModule
import io.github.jonassjoh.kronaby.android.modules.media.VolumeUpModule
import io.github.jonassjoh.kronaby.android.modules.mqtt.MqttModule
import io.github.jonassjoh.kronaby.android.modules.phone.CameraModule
import io.github.jonassjoh.kronaby.android.modules.phone.DeclineCallModule
import io.github.jonassjoh.kronaby.android.modules.phone.EmergencyModule
import io.github.jonassjoh.kronaby.android.modules.phone.FindPhoneModule
import io.github.jonassjoh.kronaby.android.modules.phone.FlashlightModule
import io.github.jonassjoh.kronaby.android.modules.phone.MutePhoneModule
import io.github.jonassjoh.kronaby.android.modules.phone.PauseNotificationsModule
import io.github.jonassjoh.kronaby.android.modules.phone.PhoneDndModule
import io.github.jonassjoh.kronaby.android.modules.phone.QuietCallModule
import io.github.jonassjoh.kronaby.android.modules.phone.SnoozeAlarmModule
import io.github.jonassjoh.kronaby.android.modules.phone.StopAlarmModule
import io.github.jonassjoh.kronaby.android.modules.profiles.SwitchProfileModule
import io.github.jonassjoh.kronaby.android.modules.profiles.SwitchWatchProfileModule
import io.github.jonassjoh.kronaby.android.modules.tally.TallyCounterModule
import io.github.jonassjoh.kronaby.android.modules.timing.DiceModule
import io.github.jonassjoh.kronaby.android.modules.timing.StopwatchModule
import io.github.jonassjoh.kronaby.android.modules.timing.StopwatchResetModule
import io.github.jonassjoh.kronaby.android.modules.timing.TimerModule
import io.github.jonassjoh.kronaby.android.modules.transit.NextDepartureModule
import io.github.jonassjoh.kronaby.android.modules.webhook.IftttModule
import io.github.jonassjoh.kronaby.android.modules.webhook.WebhookModule
import io.github.jonassjoh.kronaby.android.presentation.PresentationRemote
import io.github.jonassjoh.kronaby.core.actions.WatchAction

/** The single production factory list for originals and independently configured copies. */
private fun moduleFactories(
    context: Context,
    environment: ModuleEnvironment,
    dials: DialController,
): Map<WatchAction, (WatchAction) -> WatchModule> = linkedMapOf(
    WatchAction.TALLY_COUNTER to { TallyCounterModule(environment, dials, it) },
    WatchAction.MEDIA_PLAY_PAUSE to { MediaPlayPauseModule(context, environment, it) },
    WatchAction.MEDIA_NEXT_TRACK to { MediaNextTrackModule(context, environment, it) },
    WatchAction.MEDIA_PREVIOUS_TRACK to { MediaPreviousTrackModule(context, environment, it) },
    WatchAction.VOLUME_UP to { VolumeUpModule(context, environment, it) },
    WatchAction.VOLUME_DOWN to { VolumeDownModule(context, environment, it) },
    WatchAction.FIND_PHONE to { FindPhoneModule(context, environment, it) },
    WatchAction.MUTE_PHONE to { MutePhoneModule(context, environment, it) },
    WatchAction.QUIET_CALL to { QuietCallModule(context, environment, it) },
    WatchAction.HABIT_TRACKER to { HabitTrackerModule(context, environment, it) },
    WatchAction.LOCATION_BOOKMARK to { LocationBookmarkModule(context, environment, it) },
    WatchAction.NEXT_DEPARTURE to { NextDepartureModule(context, environment, dials, action = it) },
    WatchAction.MEDIA_PLAY to { MediaPlayModule(context, environment, it) },
    WatchAction.TEMPORARY_DIAL to { TemporaryDialModule(context, environment, dials, it) },
    WatchAction.WEBHOOK to { WebhookModule(context, environment, action = it) },
    WatchAction.IFTTT to { IftttModule(context, environment, it) },
    WatchAction.MQTT to { MqttModule(context, environment, it) },
    WatchAction.PHONE_DND to { PhoneDndModule(context, environment, it) },
    WatchAction.PAUSE_NOTIFICATIONS to { PauseNotificationsModule(environment, it) },
    WatchAction.INTENT_BROADCAST to { IntentBroadcastModule(context, environment, it) },
    WatchAction.STOPWATCH to { StopwatchModule(environment, dials, it) },
    WatchAction.STOPWATCH_RESET to { StopwatchResetModule(environment, it) },
    WatchAction.TIMER to { TimerModule(context, environment, dials, it) },
    WatchAction.CYCLE_DIAL to { CycleDialModule(context, environment, dials, it) },
    WatchAction.FLASHLIGHT to { FlashlightModule(context, environment, it) },
    WatchAction.DICE to { DiceModule(context, environment, dials, it) },
    WatchAction.EMERGENCY to { EmergencyModule(context, environment, it) },
    WatchAction.MACRO to { MacroModule(environment, it) },
    WatchAction.SWITCH_PROFILE to { SwitchProfileModule(environment, dials, it) },
    WatchAction.SWITCH_WATCH_PROFILE to { SwitchWatchProfileModule(environment, it) },
    WatchAction.STOP_ALARM to { StopAlarmModule(context, environment, it) },
    WatchAction.SNOOZE_ALARM to { SnoozeAlarmModule(context, environment, it) },
    WatchAction.DECLINE_CALL to { DeclineCallModule(context, environment, it) },
    WatchAction.MORSE_TIME to { MorseTimeModule(environment, it) },
    WatchAction.HOME_ASSISTANT to { HomeAssistantModule(context, environment, it) },
    WatchAction.OPEN_CAMERA to { CameraModule(context, environment, it) },
    WatchAction.SLIDE_NEXT to { SlideModule(context, environment, PresentationRemote.get(context), true, it) },
    WatchAction.SLIDE_PREVIOUS to { SlideModule(context, environment, PresentationRemote.get(context), false, it) },
)

fun installedModules(context: Context, environment: ModuleEnvironment, dials: DialController): List<WatchModule> =
    moduleFactories(context, environment, dials).keys.map { createModule(context, environment, dials, it) }

fun createModule(
    context: Context,
    environment: ModuleEnvironment,
    dials: DialController,
    action: WatchAction,
): WatchModule = moduleFactories(context, environment.forAction(action), dials).getValue(action.base).invoke(action)
