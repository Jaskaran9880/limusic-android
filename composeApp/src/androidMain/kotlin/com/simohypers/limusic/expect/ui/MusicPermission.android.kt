package com.simohypers.limusic.expect.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri

private val PERMISSION =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

private class Asked {
    var at = 0L
    var explain = false
}

private fun Activity.explains() = ActivityCompat.shouldShowRequestPermissionRationale(this, PERMISSION)

@Composable
actual fun rememberMusicPermission(): MusicPermission {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val asked = remember { Asked() }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            // Android offers to explain after a refusal, and stops once it won't show the dialog again.
            // Never offered means that, or a dialog closed without an answer, which takes longer.
            val silent = !asked.explain && activity?.explains() != true
            if (!granted && silent && SystemClock.elapsedRealtime() - asked.at < 1_000L) {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    return remember(context, activity, launcher) {
        object : MusicPermission {
            override val granted get() = ContextCompat.checkSelfPermission(context, PERMISSION) == PackageManager.PERMISSION_GRANTED

            override fun request() {
                asked.at = SystemClock.elapsedRealtime()
                asked.explain = activity?.explains() == true
                launcher.launch(PERMISSION)
            }
        }
    }
}
