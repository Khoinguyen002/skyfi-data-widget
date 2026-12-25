package com.khoinguyen.skyfidata.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.khoinguyen.skyfidata.MainActivity
import com.khoinguyen.skyfidata.R
import com.khoinguyen.skyfidata.data.PackageInfo
import com.khoinguyen.skyfidata.data.Prefs
import com.khoinguyen.skyfidata.util.Fmt

object Notifier {
    private const val CHANNEL_ID = "low_data"
    private const val NOTIF_ID = 1001
    const val LOW_DATA_THRESHOLD_MB = 500L

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(
                    R.string.notif_channel_desc, LOW_DATA_THRESHOLD_MB
                )
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    /** Bắn thông báo 1 lần cho mỗi gói/chu kỳ khi data còn <= 500 MB. */
    fun maybeNotifyLowData(context: Context, pkg: PackageInfo) {
        if (pkg.totalDataMb <= 0) return
        val key = "${pkg.packageName}|${pkg.toDate}"

        if (pkg.remainDataMb > LOW_DATA_THRESHOLD_MB) {
            if (Prefs.getAlertKey(context) == key) Prefs.setAlertKey(context, null)
            return
        }
        if (Prefs.getAlertKey(context) == key) return

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        Prefs.setAlertKey(context, key)
        ensureChannel(context)

        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_skyfi)
            .setContentTitle(context.getString(R.string.notif_title))
            .setContentText(
                context.getString(
                    R.string.notif_text_format,
                    Fmt.formatMb(pkg.remainDataMb),
                    Fmt.formatMb(pkg.totalDataMb),
                    Fmt.prettyDateTime(pkg.toDate)
                )
            )
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIF_ID, n)
    }
}