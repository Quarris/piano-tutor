package app.pianotutor.listen

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.media.midi.MidiReceiver
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

private const val MIDI_STREAMING = 3

val UsbDevice.sendsMidi
    get() = (0 until interfaceCount).map(::getInterface)
        .any { it.interfaceClass == UsbConstants.USB_CLASS_AUDIO && it.interfaceSubclass == MIDI_STREAMING }

@Suppress("DEPRECATION")
class MidiPiano(context: Context) : AutoCloseable {
    private val usb: UsbManager? = context.getSystemService(UsbManager::class.java)
    private val midi: MidiManager? = context.getSystemService(MidiManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val devices = mutableStateMapOf<MidiDeviceInfo, MidiDevice>()
    private val changes = MutableSharedFlow<KeyChange>(extraBufferCapacity = 64)
    private val keys = PianoKeys { changes.tryEmit(it) }
    private val callback = object : MidiManager.DeviceCallback() {
        override fun onDeviceAdded(info: MidiDeviceInfo) = connect(info)

        override fun onDeviceRemoved(info: MidiDeviceInfo) {
            devices.remove(info)?.close()
            keys.releaseAll()
        }
    }

    val keyChanges: SharedFlow<KeyChange> = changes
    val name get() = devices.keys.firstOrNull()?.run { properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "Piano" }

    init {
        midi?.registerDeviceCallback(callback, handler)
        midi?.devices?.forEach(::connect)
    }

    fun usbDevice(): UsbDevice? = usb?.deviceList?.values?.run { firstOrNull { it.sendsMidi } ?: firstOrNull() }

    private fun connect(info: MidiDeviceInfo) {
        if (info.type == MidiDeviceInfo.TYPE_VIRTUAL || info.outputPortCount == 0) return
        midi?.openDevice(info, { device -> if (device != null) listen(info, device) }, handler)
    }

    private fun listen(info: MidiDeviceInfo, device: MidiDevice) {
        devices.put(info, device)?.close()
        for (port in 0 until info.outputPortCount) {
            val reader = MidiReader(keys)
            device.openOutputPort(port)?.connect(object : MidiReceiver() {
                override fun onSend(bytes: ByteArray, offset: Int, count: Int, timestamp: Long) = reader.read(bytes, offset, count)
            })
        }
    }

    override fun close() {
        midi?.unregisterDeviceCallback(callback)
        devices.values.forEach { it.close() }
    }
}
