package io.github.jonassjoh.kronaby.android.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator

/** [canNotify] is false for apps Android blocks from posting notifications; they are hidden unless selected. */
internal data class InstalledApp(val packageName: String, val label: String, val icon: Bitmap, val canNotify: Boolean)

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
                        canPostNotifications(
                            Build.VERSION.SDK_INT,
                            info.targetSdkVersion,
                            requestedPermissions(manager, info),
                        ),
                    )
                } catch (_: PackageManager.NameNotFoundException) {
                    null
                } catch (_: android.content.res.Resources.NotFoundException) {
                    null
                }
            }.sortedWith { left, right -> collator.compare(left.label, right.label) }
    }

    private fun requestedPermissions(manager: PackageManager, info: ApplicationInfo): Array<String>? {
        val packageInfo: PackageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.getPackageInfo(
                info.packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
            )
        } else {
            manager.getPackageInfo(info.packageName, PackageManager.GET_PERMISSIONS)
        }
        return packageInfo.requestedPermissions
    }

    private companion object {
        const val ICON_SIZE = 96
    }
}

/**
 * Android 13 and later block notifications from an app that targets Android 13 or later without requesting
 * POST_NOTIFICATIONS, so such an app can never alert. Older apps and older Android versions may still post.
 * The permission name is only compared as text, so its API level does not matter here.
 */
@SuppressLint("InlinedApi")
internal fun canPostNotifications(deviceSdk: Int, targetSdk: Int, requestedPermissions: Array<String>?): Boolean =
    deviceSdk < Build.VERSION_CODES.TIRAMISU ||
        targetSdk < Build.VERSION_CODES.TIRAMISU ||
        requestedPermissions?.contains(Manifest.permission.POST_NOTIFICATIONS) == true
