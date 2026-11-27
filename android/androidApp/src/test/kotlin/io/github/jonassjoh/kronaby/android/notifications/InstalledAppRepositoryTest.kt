package io.github.jonassjoh.kronaby.android.notifications

import android.Manifest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InstalledAppRepositoryTest {
    @Test
    fun appsThatAndroidBlocksFromNotifyingAreRecognised() {
        val notify = arrayOf(Manifest.permission.POST_NOTIFICATIONS)

        assertTrue(canPostNotifications(deviceSdk = 33, targetSdk = 33, requestedPermissions = notify))
        assertFalse(canPostNotifications(deviceSdk = 33, targetSdk = 33, requestedPermissions = null))
        assertFalse(canPostNotifications(deviceSdk = 34, targetSdk = 34, requestedPermissions = arrayOf("other")))

        // Older targets get a runtime prompt, and older Android versions have no notification permission.
        assertTrue(canPostNotifications(deviceSdk = 34, targetSdk = 32, requestedPermissions = null))
        assertTrue(canPostNotifications(deviceSdk = 32, targetSdk = 34, requestedPermissions = null))
    }
}
