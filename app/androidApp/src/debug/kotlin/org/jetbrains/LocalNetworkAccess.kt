package org.jetbrains

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

/**
 * Debug builds talk to a backend on the development machine. Android 17 treats that address as
 * local network and silently drops the connection until the user grants access, so ask before
 * the first request. Must be called from `onCreate`.
 */
internal fun ComponentActivity.withLocalNetworkAccess(block: () -> Unit) {
    val permission = Manifest.permission.ACCESS_LOCAL_NETWORK
    if (Build.VERSION.SDK_INT < 37 || checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
        block()
    } else {
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { block() }.launch(permission)
    }
}
