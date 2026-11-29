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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.text.Collator

/** [canNotify] is false for apps Android blocks from posting notifications; they are hidden unless selected. */
internal data class InstalledApp(val packageName: String, val label: String, val icon: Bitmap, val canNotify: Boolean)

/**
 * Launcher apps in the current Android profile; no broad installed-package permission or network lookup.
 *
 * Labels and icons come out of every app's own resources, which is slow for a whole phone. Apps are therefore read
 * side by side, an app that has not been updated keeps what was read before, and the last list stays available for
 * the next visit to the page while the app is on screen.
 */
internal class InstalledAppRepository(private val context: Context) {
    /** The list from the last load in this process, or null when there is none for the current language. */
    val cached: List<InstalledApp>? get() = snapshot?.takeIf { it.locales == locales() }?.apps

    suspend fun load(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val manager = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val locales = locales()
        val known = snapshot?.takeIf { it.locales == locales }?.entries.orEmpty()
        val infos = manager.queryIntentActivities(intent, 0)
            .map { it.activityInfo.applicationInfo }
            .filter { it.enabled && it.packageName != context.packageName }
            .distinctBy { it.packageName }

        val entries = coroutineScope {
            infos.map { info -> async(loaders) { entry(manager, info, known[info.packageName]) } }.awaitAll()
        }.filterNotNull()
        val collator = Collator.getInstance()
        val apps = entries.map { it.app }.sortedWith { left, right -> collator.compare(left.label, right.label) }
        snapshot = Snapshot(locales, entries.associateBy { it.app.packageName }, apps)
        apps
    }

    private fun entry(manager: PackageManager, info: ApplicationInfo, known: Entry?): Entry? = try {
        val packageInfo = packageInfo(manager, info)
        if (known != null && known.updated == packageInfo.lastUpdateTime) {
            known
        } else {
            val permissions = packageInfo.requestedPermissions
            Entry(
                InstalledApp(
                    info.packageName,
                    manager.getApplicationLabel(info).toString(),
                    manager.getApplicationIcon(info).toBitmap(ICON_SIZE, ICON_SIZE),
                    canPostNotifications(Build.VERSION.SDK_INT, info.targetSdkVersion, permissions),
                ),
                packageInfo.lastUpdateTime,
            )
        }
    } catch (_: PackageManager.NameNotFoundException) {
        null
    } catch (_: android.content.res.Resources.NotFoundException) {
        null
    }

    private fun packageInfo(manager: PackageManager, info: ApplicationInfo): PackageInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.getPackageInfo(
                info.packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
            )
        } else {
            manager.getPackageInfo(info.packageName, PackageManager.GET_PERMISSIONS)
        }

    // App labels follow the language of this app's own resources.
    private fun locales(): String = context.resources.configuration.locales.toLanguageTags()

    private class Entry(val app: InstalledApp, val updated: Long)

    private class Snapshot(val locales: String, val entries: Map<String, Entry>, val apps: List<InstalledApp>)

    companion object {
        private const val ICON_SIZE = 96
        private const val LOADERS = 4
        private val loaders = Dispatchers.IO.limitedParallelism(LOADERS)

        @Volatile
        private var snapshot: Snapshot? = null

        /** Frees the list and its icons; called once the app is no longer on screen. */
        fun release() {
            snapshot = null
        }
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
