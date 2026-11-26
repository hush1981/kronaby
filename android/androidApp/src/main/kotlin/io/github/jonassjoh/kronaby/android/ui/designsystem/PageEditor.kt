package io.github.jonassjoh.kronaby.android.ui.designsystem

import androidx.compose.runtime.Composable

internal interface PageEditor {
    val dirty: Boolean
    val canSend: Boolean
    fun save(): Boolean

    @Composable fun Content()
}
