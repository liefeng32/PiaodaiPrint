package com.piaodai.print.util

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Android 12+ runtime permission rules for Classic Bluetooth SPP.
 * - API 31+: BLUETOOTH_CONNECT (and BLUETOOTH_SCAN for discovery, declared with
 *   neverForLocation so location permission is not required).
 * - API <=30: Bluetooth permissions are install-time; discovery needs FINE_LOCATION.
 */
object BluetoothPermissions {

    fun hasConnect(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            granted(context, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            true
        }
    }

    fun hasScan(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            granted(context, Manifest.permission.BLUETOOTH_SCAN)
        } else {
            granted(context, Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    /** Permissions to request before a print job. Notification permission is optional. */
    fun missingForPrint(context: Context): List<String> {
        val list = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !granted(context, Manifest.permission.BLUETOOTH_CONNECT)) {
            list.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !granted(context, Manifest.permission.POST_NOTIFICATIONS)
        ) {
            list.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        return list
    }

    /** Permissions to request for bonded-device listing, pairing and discovery. */
    @SuppressLint("InlinedApi")
    fun missingForScan(context: Context): List<String> {
        val list = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!granted(context, Manifest.permission.BLUETOOTH_CONNECT)) list.add(Manifest.permission.BLUETOOTH_CONNECT)
            if (!granted(context, Manifest.permission.BLUETOOTH_SCAN)) list.add(Manifest.permission.BLUETOOTH_SCAN)
        } else {
            if (!granted(context, Manifest.permission.ACCESS_FINE_LOCATION)) list.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !granted(context, Manifest.permission.POST_NOTIFICATIONS)
        ) {
            list.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        return list
    }

    fun isBluetoothAvailable(context: Context): Boolean {
        return try {
            context.getSystemService(BluetoothManager::class.java)?.adapter != null
        } catch (_: Throwable) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun isBluetoothEnabled(context: Context): Boolean {
        return try {
            context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
        } catch (_: Throwable) {
            false
        }
    }

    private fun granted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
