package io.github.jonassjoh.kronaby.android.ui.actions

import io.github.jonassjoh.kronaby.android.modules.ModuleEditor
import io.github.jonassjoh.kronaby.android.modules.transit.TransitSettings
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ModuleEditorTest {
    @Test
    fun unconfiguredTransitRequiresSaveTimeValidation() {
        val editor = object : ModuleEditor {
            override val valid = TransitSettings().route() != null
        }
        assertFalse(editor.valid)
        assertFalse(editor.canSave)
    }

    @Test
    fun invalidEditedSettingsStillPreventSavingUntilCorrected() {
        val editor = object : ModuleEditor {
            override val valid = false
            override val dirty = true
        }
        assertFalse(editor.canSave)
    }
}
