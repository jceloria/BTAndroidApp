package com.eva.bluetoothterminalapp.data.services

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.eva.bluetoothterminalapp.R
import com.eva.bluetoothterminalapp.data.utils.NotificationConstants

/**
 * Holds no connection of its own, it only runs in the foreground so android does not
 * pause or kill the app while the client screen is connected.
 */
class ClientKeepAliveService : Service() {

	override fun onBind(intent: Intent?): IBinder? = null

	override fun onCreate() {
		super.onCreate()
		// start the foreground asap
		startForeground(NOTIFICATION_ID, buildNotification())
	}

	override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
		startForeground(NOTIFICATION_ID, buildNotification())
		// not sticky, there is no connection left to keep after a process death
		return START_NOT_STICKY
	}

	private fun buildNotification(): Notification {
		val builder = NotificationCompat.Builder(
			this,
			NotificationConstants.BT_CONNECTION_NOTIFICATION_ID
		)
			.setSmallIcon(R.drawable.ic_bluetooth_settings)
			.setContentTitle(getString(R.string.app_name))
			.setContentText(getString(R.string.connection_accepted))
			.setOngoing(true)
			.setPriority(NotificationCompat.PRIORITY_LOW)

		// tapping the notification brings the app back
		packageManager.getLaunchIntentForPackage(packageName)?.let { launchIntent ->
			val pendingIntent = PendingIntent.getActivity(
				applicationContext,
				OPEN_APP_REQUEST_CODE,
				launchIntent,
				PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
			)
			builder.setContentIntent(pendingIntent)
		}
		return builder.build()
	}

	companion object {
		private const val NOTIFICATION_ID = 7201
		private const val OPEN_APP_REQUEST_CODE = 7202
	}
}
