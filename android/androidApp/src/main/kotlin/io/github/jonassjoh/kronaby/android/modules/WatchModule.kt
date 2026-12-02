package io.github.jonassjoh.kronaby.android.modules

import androidx.compose.runtime.Composable
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.app.LabState
import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.WatchActionStore
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/** Android integration for one module. The host does not inspect concrete module types. */
interface WatchModule {
    val action: WatchAction
    val title: Int

    /** Shown under the title only when the title alone is not enough. */
    val description: Int? get() = null

    val feature: WatchFeature?
    val active: Boolean get() = false

    /** Other action instances this one uses (macros), so they are never cleaned up as unassigned. */
    val references: Set<WatchAction> get() = emptySet()
    val working: Boolean get() = false

    fun load(store: WatchActionStore?) {}
    fun legacyMigration(store: WatchActionStore): ModuleMigration = ModuleMigration()
    fun bind(session: WatchSession)
    fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?)
    fun onDisconnected() {
        feature?.onDisconnected()
    }
    fun deactivate() {}
    suspend fun cleanup() {}

    @Composable
    fun rememberEditor(): ModuleEditor = EmptyModuleEditor

    @Composable
    fun Mode() {}

    @Composable
    fun Recovery() {}
}

data class ModuleCopyConfiguration(val configuration: ModuleConfiguration, val triggers: Set<ActionTrigger>)
data class ModuleMigration(
    val copies: List<ModuleCopyConfiguration> = emptyList(),
    val obsoleteKeys: Set<String> = emptySet(),
)

/** Each module keeps its own typed draft behind this common presentation/save contract. */
interface ModuleEditor {
    val valid: Boolean get() = true
    val dirty: Boolean get() = false
    val canSave: Boolean get() = valid
    val validationError: Int get() = R.string.module_invalid_settings
    val configuration: ModuleConfiguration get() = ModuleConfiguration {}
    fun saved() {}

    @Composable
    fun Entry(needsSave: Boolean, onOpen: () -> Unit) {}

    @Composable
    fun Settings(editable: Boolean) {}

    @Composable
    fun Guide() {}
}

private object EmptyModuleEditor : ModuleEditor

class ModuleEnvironment(
    val state: StateFlow<LabState>,
    val scope: CoroutineScope,
    val busy: () -> Boolean,
    val disconnecting: () -> Boolean,
    val execute: (WatchAction, () -> Unit) -> Boolean,
    val changed: () -> Unit,
    val report: (String) -> Unit,
    val reportResource: (Int) -> Unit,
    val log: (String) -> Unit,
    val failConnection: () -> Unit,
    val foreground: () -> Boolean = { false },
    // Macros: run another action instance directly, list instances a macro may use, and name them.
    val runAction: (WatchAction) -> Boolean = { false },
    val macroChoices: () -> List<WatchAction> = { emptyList() },
    val describeAction: (WatchAction) -> String = { it.name },
    // Stop alarm: the watch's own copy of the phone alarm ends with the phone's alarm.
    val phoneAlarmEnded: () -> Unit = {},
    // Switch profile: applies the named profile, or the next one for a button (null = for all buttons).
    val switchProfile: (String?, WatchButton?, ActionAssignment?) -> SwitchedProfile? = { _, _, _ -> null },
    // Every profile's name and the button it is for (null = all buttons), in list order.
    val profiles: () -> List<Pair<String, WatchButton?>> = { emptyList() },
) {
    fun withScope(scope: CoroutineScope): ModuleEnvironment = ModuleEnvironment(
        state, scope, busy, disconnecting, execute, changed, report, reportResource, log, failConnection, foreground,
        runAction, macroChoices, describeAction, phoneAlarmEnded, switchProfile, profiles,
    )
}

/** A profile was put in use: its place among the profiles for the same buttons, and its button (null = all). */
data class SwitchedProfile(val position: Int, val button: WatchButton?)
