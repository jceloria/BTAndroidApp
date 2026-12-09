package com.eva.bluetoothterminalapp.data.services

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.eva.bluetoothterminalapp.domain.bluetooth.ClientConnectionKeepAlive

private const val TAG = "CLIENT_KEEP_ALIVE"

class AndroidClientConnectionKeepAlive(
	private val context: Context,
) : ClientConnectionKeepAlive {

	private val _intent: Intent
		get() = Intent(context, ClientKeepAliveService::class.java)

	override fun start() {
		try {
			ContextCompat.startForegroundService(context, _intent)
		} catch (e: Exception) {
			// android refuses a foreground service started from the background
			Log.w(TAG, "CANNOT START KEEP ALIVE SERVICE", e)
		}
	}

	override fun stop() {
		try {
			context.stopService(_intent)
		} catch (e: Exception) {
			Log.w(TAG, "CANNOT STOP KEEP ALIVE SERVICE", e)
		}
	}
}
