package io.github.jonassjoh.kronaby.android.automation

import io.github.jonassjoh.kronaby.core.automation.AutomationKind

/** Intent names for Tasker, Automate, MacroDroid and similar apps. Documented in docs/features/automation.md. */
object AutomationContract {
    // Outgoing: a watch button assigned to the "Tasker / intent" module.
    const val EVENT_BUTTON = "de.paul42.kronaby.BUTTON"
    const val EXTRA_BUTTON = "button"
    const val EXTRA_GESTURE = "gesture"
    const val EXTRA_COPY = "copy"

    // Incoming commands; extras are in core AutomationExtras. Every command needs the token.
    const val EXTRA_TOKEN = "token"

    // Temporary diagnostics: extras `hex` (raw packet) and `read` (command name), first saved watch only.
    const val ACTION_LAB = "de.paul42.kronaby.LAB"
    val actions: Map<String, AutomationKind> = mapOf(
        "de.paul42.kronaby.VIBRATE" to AutomationKind.VIBRATE,
        "de.paul42.kronaby.WATCH_DND" to AutomationKind.WATCH_DND,
        "de.paul42.kronaby.SHOW" to AutomationKind.SHOW,
        "de.paul42.kronaby.ALARM" to AutomationKind.ALARM,
    )
}
