package com.eva.bluetoothterminalapp.data.bluetooth

import android.bluetooth.BluetoothSocket
import android.os.SystemClock
import android.util.Log
import com.eva.bluetoothterminalapp.data.bluetooth.util.replaceLineSeparatorFrom
import com.eva.bluetoothterminalapp.data.bluetooth.util.replaceLineSeparatorTo
import com.eva.bluetoothterminalapp.domain.bluetooth.models.BluetoothMessage
import com.eva.bluetoothterminalapp.domain.bluetooth.models.BluetoothMessageType
import com.eva.bluetoothterminalapp.domain.exceptions.BTSocketNotConnectedException
import com.eva.bluetoothterminalapp.domain.settings.enums.BTTerminalDisplayMode
import com.eva.bluetoothterminalapp.domain.settings.repository.BTSettingsDataSore
import com.eva.bluetoothterminalapp.domain.utils.PlatformCoroutineDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

private const val TAG = "TRANSFER_LOGGER"

// a message ends when nothing new arrives for this long
private const val MESSAGE_IDLE_MILLIS = 300L
// how often to check the stream while it is quiet
private const val READ_POLL_MILLIS = 20L
// flush anyway once this much is pending, so an endless stream cannot grow unbounded
private const val MAX_PENDING_BYTES = 64 * 1_024

class BluetoothTransferService(
	private val socket: BluetoothSocket,
	private val btSettings: BTSettingsDataSore,
	private val dispatchers: PlatformCoroutineDispatchers,
) {
	private val _inputStream: InputStream
		get() = socket.inputStream
	private val _outputStream: OutputStream
		get() = socket.outputStream

	private val _buffer = ByteArray(4 * 1_024)

	fun readFromStream(canRead: Boolean): Flow<BluetoothMessage> {
		return flow {

			val config = btSettings.getSettings()
			val mode = config.displayMode
			val lineSeparator = config.newLineCharReceive

			val pending = ByteArrayOutputStream()
			var lastReadAt = 0L

			suspend fun flushPending() {
				if (pending.size() == 0) return
				val bytes = pending.toByteArray()
				pending.reset()
				// decode once for the whole message so multi-byte characters are never split
				val message = when (mode) {
					BTTerminalDisplayMode.DISPLAY_MODE_TEXT -> bytes.decodeToString()
					BTTerminalDisplayMode.DISPLAY_MODE_HEX -> bytes.toHexString()
				}
				val convertedMessage = message.replaceLineSeparatorFrom(current = lineSeparator)

				val btMessage = BluetoothMessage(
					message = convertedMessage,
					type = BluetoothMessageType.MESSAGE_FROM_OTHER
				)
				Log.d(TAG, "MESSAGES!!")
				emit(btMessage)
			}

			try {
				while (canRead && socket.isConnected) {
					// throws cancellation exception
					currentCoroutineContext().ensureActive()
					if (_inputStream.available() > 0) {
						val bytesRead = _inputStream.read(_buffer)
						if (bytesRead > 0) {
							pending.write(_buffer, 0, bytesRead)
							lastReadAt = SystemClock.elapsedRealtime()
						}
						if (pending.size() >= MAX_PENDING_BYTES) flushPending()
						continue
					}
					val idleFor = SystemClock.elapsedRealtime() - lastReadAt
					if (pending.size() > 0 && idleFor >= MESSAGE_IDLE_MILLIS) flushPending()
					else delay(READ_POLL_MILLIS)
				}
				// the peer went away, show whatever had already arrived
				flushPending()
			} catch (e: IOException) {
				Log.e(TAG, "ERROR OCCCURED", e)
				e.printStackTrace()
			}
		}
			.flowOn(Dispatchers.IO)
			.catch { err -> Log.e(TAG, "ERROR", err) }
			.onCompletion {
				// ensures logs when the socket is disconnected
				Log.d(TAG, "FINISHED READING THE FLOW")
			}
	}


	suspend fun writeToStream(value: String): Result<Boolean> {
		val config = btSettings.getSettings()
		val charset = config.btTerminalCharSet.charset
		val newlineChar = config.newLineCharSend

		val convertedValue = value.replaceLineSeparatorTo(to = newlineChar)
		val bytes = convertedValue.toByteArray(charset)

		return withContext(dispatchers.io) {
			try {
				// if the socket is not connected return Result failure
				if (!socket.isConnected)
					return@withContext Result.failure(BTSocketNotConnectedException())
				// else write the bytes to the output stream
				_outputStream.write(bytes)
				Log.d(TAG, "WRITTEN TO STREAM")
				Result.success(true)
			} catch (e: Exception) {
				if (e is CancellationException) throw e
				e.printStackTrace()
				Result.failure(e)
			}
		}
	}

	suspend fun writeBytesToStream(value: ByteArray): Result<Boolean> =
		withContext(dispatchers.io) {
			writeBytesToOutputStream(_outputStream, socket.isConnected, value)
		}
}

internal fun writeBytesToOutputStream(
	outputStream: OutputStream,
	isConnected: Boolean,
	value: ByteArray,
): Result<Boolean> {
	if (!isConnected) return Result.failure(BTSocketNotConnectedException())
	return try {
		outputStream.write(value)
		outputStream.flush()
		Result.success(true)
	} catch (e: Exception) {
		Result.failure(e)
	}
}
