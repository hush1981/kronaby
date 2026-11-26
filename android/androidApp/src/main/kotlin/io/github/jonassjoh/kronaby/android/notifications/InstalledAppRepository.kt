package io.github.jonassjoh.kronaby.android.notifications

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator

internal data class InstalledApp(val packageName: String, val label: String, val icon: Bitmap)

/** Launcher apps in the current Android profile; no broad installed-package permission or network lookup. */
internal class InstalledAppRepository(private val context: Context) {
    suspend fun load(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val manager = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val collator = Collator.getInstance()
        manager.queryIntentActivities(intent, 0)
            .map { it.activityInfo.applicationInfo }
            .filter { it.enabled && it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .mapNotNull { info ->
                try {
                    InstalledApp(
                        info.packageName,
                        manager.getApplicationLabel(info).toString(),
                        manager.getApplicationIcon(info).toBitmap(ICON_SIZE, ICON_SIZE),
                    )
                } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
                    null
                } catch (_: android.content.res.Resources.NotFoundException) {
                    null
                }
            }.sortedWith { left, right -> collator.compare(left.label, right.label) }
    }

    private companion object {
        const val ICON_SIZE = 96
    }
}
