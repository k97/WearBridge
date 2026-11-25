package com.wearos.ancsbridge.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.content.Context
import android.os.ParcelUuid
import android.util.Log
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Advertises the watch as an ANCS Notification Consumer (ANCS service solicitation),
 * the pairing flow Apple specifies for accessories. The watch then shows up in the
 * iPhone's Settings → Bluetooth list; tapping it makes the iPhone connect to the watch.
 *
 * The GATT server only exists to hold the iPhone's incoming link and report it. It stays
 * open after advertising stops so the link survives until AncsService attaches its GATT
 * client; call [close] when the pairing screen goes away.
 */
@SuppressLint("MissingPermission")
class AncsAdvertiser(private val context: Context) {

    companion object {
        private const val TAG = "AncsAdvertiser"
    }

    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager

    private var gattServer: BluetoothGattServer? = null

    /** The name the iPhone will list the watch under. */
    val advertisedName: String get() = bluetoothManager.adapter?.name ?: "this watch"

    /**
     * Advertise until cancelled, emitting each device that connects to the watch.
     * [background] trades reconnect latency for battery while waiting for a bonded iPhone.
     */
    fun advertise(background: Boolean = false): Flow<BluetoothDevice> = callbackFlow {
        val advertiser = bluetoothManager.adapter?.bluetoothLeAdvertiser
        if (advertiser == null) {
            close(IllegalStateException("Bluetooth is not enabled"))
            return@callbackFlow
        }

        gattServer?.close()
        gattServer = bluetoothManager.openGattServer(context, object : BluetoothGattServerCallback() {
            override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
                Log.i(TAG, "Incoming link ${device.address} status=$status newState=$newState")
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    trySend(device)
                }
            }
        })

        val callback = object : AdvertiseCallback() {
            override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
                Log.i(TAG, "Advertising as '$advertisedName' with ANCS solicitation")
            }

            override fun onStartFailure(errorCode: Int) {
                Log.e(TAG, "Advertising failed: $errorCode")
                close(RuntimeException("Advertising failed: $errorCode"))
            }
        }

        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(
                if (background) AdvertiseSettings.ADVERTISE_MODE_BALANCED
                else AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY
            )
            .setTxPowerLevel(
                if (background) AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM
                else AdvertiseSettings.ADVERTISE_TX_POWER_HIGH
            )
            .setConnectable(true)
            .build()

        // 128-bit solicitation (18 bytes) + flags fills most of the 31-byte packet,
        // so the name goes in the scan response that iOS requests while listing devices
        val data = AdvertiseData.Builder()
            .addServiceSolicitationUuid(ParcelUuid(AncsConstants.ANCS_SERVICE_UUID))
            .build()
        val scanResponse = AdvertiseData.Builder()
            .setIncludeDeviceName(true)
            .build()

        advertiser.startAdvertising(settings, data, scanResponse, callback)

        awaitClose {
            Log.d(TAG, "Stopping advertising")
            advertiser.stopAdvertising(callback)
        }
    }

    fun close() {
        gattServer?.close()
        gattServer = null
    }
}
