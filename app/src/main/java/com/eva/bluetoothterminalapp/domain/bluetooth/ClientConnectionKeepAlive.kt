package com.eva.bluetoothterminalapp.domain.bluetooth

/**
 * Keeps the app alive in the background while a client connection is open
 */
interface ClientConnectionKeepAlive {

	fun start()

	fun stop()
}
