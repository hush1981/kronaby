package io.github.jonassjoh.kronaby.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionPage
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionTheme
import io.github.jonassjoh.kronaby.android.ui.settings.PrivacyScreen

/** A dedicated offline rationale; opening Health Connect's privacy link does not reconnect a watch. */
class HealthPrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompanionTheme {
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    CompanionPage(header = {}) { PrivacyScreen() }
                }
            }
        }
    }
}
