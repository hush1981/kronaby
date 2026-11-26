package io.github.jonassjoh.kronaby.android.permissions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

object BluetoothPermissions {
    fun scanPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= 31) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    fun connectPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= 31) {
        arrayOf(Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        emptyArray()
    }

    fun canScan(context: Context): Boolean = granted(context, scanPermissions())

    fun canConnect(context: Context): Boolean = granted(context, connectPermissions())

    private fun granted(context: Context, permissions: Array<String>): Boolean = permissions.all {
        context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }
}
