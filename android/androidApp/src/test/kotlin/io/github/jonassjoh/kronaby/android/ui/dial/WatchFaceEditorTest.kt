package io.github.jonassjoh.kronaby.android.ui.dial

import io.github.jonassjoh.kronaby.core.dial.DialAccess
import io.github.jonassjoh.kronaby.core.dial.DialConfiguration
import io.github.jonassjoh.kronaby.core.dial.DialContent
import io.github.jonassjoh.kronaby.core.dial.DialSettings
import io.github.jonassjoh.kronaby.core.dial.WatchFaceMode
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WatchFaceEditorTest {
    private val unsaved = DialConfiguration(configured = false)

    @Test
    fun untouchedNeverSavedFaceIsNotDirty() {
        // The editor's draft is always marked configured; that alone must not show the save bar.
        assertFalse(watchFaceDirty(unsaved.copy(configured = true), unsaved))
        assertFalse(watchFaceDirty(unsaved.copy(configured = true), unsaved.copy(configured = true)))
    }

    @Test
    fun anyEditIsDirtyAndRevertingClearsIt() {
        val draft = unsaved.copy(configured = true)
        val edited = draft.copy(dials = listOf(DialSettings(content = DialContent.DATE)) + draft.dials.drop(1))

        assertTrue(watchFaceDirty(edited, unsaved))
        assertTrue(watchFaceDirty(draft.copy(mode = WatchFaceMode.OFF), unsaved))
        assertTrue(watchFaceDirty(draft.copy(access = DialAccess.MAIN), unsaved))
        assertFalse(watchFaceDirty(edited.copy(dials = draft.dials), unsaved))
    }
}
