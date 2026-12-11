package dev.vulcanlauncher.home

import android.content.pm.PackageManager
import dev.vulcanlauncher.VulcanActivity

/** Whether the app holds [permission] right now. */
fun VulcanActivity.granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
