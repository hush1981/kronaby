package io.github.jonassjoh.kronaby.android.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.jonassjoh.kronaby.android.app.KronabyApplication
import io.github.jonassjoh.kronaby.core.automation.AutomationRequest

/**
 * Exported on purpose so Tasker & co. can reach it. Nothing happens unless Automation is enabled and the
 * token matches, and only watch settings this app already manages can be changed.
 */
class AutomationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? KronabyApplication ?: return
        val runtime = app.watchRuntime
        val all = app.runtimes
        fun extra(name: String): String? = intent.extras?.get(name)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        if (intent.action == AutomationContract.ACTION_LAB) {
            if (AutomationPreferences(app).accepts(extra(AutomationContract.EXTRA_TOKEN))) {
                runtime.lab(extra("hex"), extra("read"))
            } else {
                runtime.automationLog("Lab rejected: disabled or wrong token")
            }
            return
        }
        val kind = AutomationContract.actions[intent.action] ?: return

        if (!AutomationPreferences(app).accepts(extra(AutomationContract.EXTRA_TOKEN))) {
            runtime.automationLog("Automation ${kind.name} rejected: disabled or wrong token")
            return
        }
        val request = AutomationRequest.parse(kind, ::extra)
        if (request == null) {
            runtime.automationLog("Automation ${kind.name} ignored: invalid extras")
            return
        }
        // Commands go to every connected watch.
        all.forEach { it.automation(request) }
    }
}
