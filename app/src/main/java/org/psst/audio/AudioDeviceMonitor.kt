package org.psst.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import org.psst.domain.DevicePolicy

class AudioDeviceMonitor(context: Context) {
    private val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var callback: AudioDeviceCallback? = null

    private fun outputs(): List<AudioDeviceInfo> =
        manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()

    fun isSatisfied(policy: DevicePolicy): Boolean = policy == DevicePolicy.NONE || matchingOutput(policy) != null

    fun matchingOutput(policy: DevicePolicy): AudioDeviceInfo? = outputs().filter {
        when (policy) {
            DevicePolicy.NONE -> false
            DevicePolicy.WIRED_ONLY -> it.isWired
            DevicePolicy.BLUETOOTH_ONLY -> it.isBluetooth
            DevicePolicy.ANY_PERSONAL -> it.isWired || it.isBluetooth
        }
    }.minByOrNull { if (it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) 1 else 0 }

    fun register(policy: DevicePolicy, onChanged: (Boolean) -> Unit) {
        unregister()
        callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<AudioDeviceInfo>) {
                onChanged(isSatisfied(policy))
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<AudioDeviceInfo>) {
                onChanged(isSatisfied(policy))
            }
        }
        manager.registerAudioDeviceCallback(callback, null)
        onChanged(isSatisfied(policy))
    }

    fun unregister() {
        callback?.let { manager.unregisterAudioDeviceCallback(it) }
        callback = null
    }
}

private val AudioDeviceInfo.isWired: Boolean
    get() = type in setOf(
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_HEADSET,
    )

private val AudioDeviceInfo.isBluetooth: Boolean
    get() = type in setOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_HEARING_AID,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
    )
