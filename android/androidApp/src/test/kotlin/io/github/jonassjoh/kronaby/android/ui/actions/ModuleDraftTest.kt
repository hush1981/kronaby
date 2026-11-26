package io.github.jonassjoh.kronaby.android.ui.actions

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ModuleDraftTest {
    private val original = ActionTrigger(WatchButton.TOP, WatchGesture.PRESS)
    private val draft = ModuleDraft(original.button, original.gesture)

    @Test
    fun newAssignmentNeedsSavingEvenWhenUsingDefaultSelections() {
        assertTrue(draft.isDirty(null))
        assertFalse(draft.isDirty(original))
    }

    @Test
    fun revertingAnyEditedFieldHidesSaveAgain() {
        assertTrue(draft.copy(button = WatchButton.BOTTOM).isDirty(original))
        assertTrue(draft.copy(gesture = WatchGesture.DOUBLE_PRESS).isDirty(original))
        val reverted = draft.copy(enabled = false).copy(enabled = true)
        assertFalse(reverted.isDirty(original))
    }

    @Test
    fun movingAssignmentCannotOverwriteAnotherTrigger() {
        val other = ActionTrigger(WatchButton.BOTTOM, WatchGesture.DOUBLE_PRESS)
        val assignments = listOf(original, other).map { ActionAssignment(it, WatchAction.TALLY_COUNTER) }
        assertFalse(draft.conflicts(assignments, original))
        assertTrue(draft.copy(button = other.button, gesture = other.gesture).conflicts(assignments, original))
        assertTrue(draft.conflicts(assignments, null))
    }

    @Test
    fun savedAssignmentAndSettingsAcknowledgeTheWholeDraft() {
        val changed = draft.copy(button = WatchButton.BOTTOM, enabled = false)
        assertFalse(changed.isDirty(changed.trigger, changed.enabled))
    }

    @Test
    fun unassignedHasNoTriggerAndDoesNotConflictWithExistingButtons() {
        val unassigned = draft.copy(button = null)
        assertTrue(unassigned.trigger == null)
        assertTrue(unassigned.isDirty(original))
        assertFalse(unassigned.isDirty(null))
        assertFalse(unassigned.conflicts(listOf(ActionAssignment(original, WatchAction.TALLY_COUNTER)), original))
        assertFalse(unassigned.copy(gesture = WatchGesture.DOUBLE_PRESS).isDirty(null))
    }

    @Test
    fun enabledChoiceIsSavedIndependentlyOfAssignment() {
        val disabled = draft.copy(button = null, enabled = false)
        assertTrue(disabled.isDirty(null, savedEnabled = true))
        assertFalse(disabled.isDirty(null, savedEnabled = false))
        assertTrue(disabled.copy(enabled = true).isDirty(null, savedEnabled = false))
    }
}
