package com.example.transport

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.example.data.RemoteButtonEntity
import com.example.data.RemoteDeviceEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/**
 * Bluetooth HID Device engine turning the phone into a **Combo Remote + Keyboard**
 * controller for Android TV, Google TV, TV Boxes, and PCs (Android 9.0 / API 28+).
 *
 * Uses Report ID 1 for Consumer Control (D-pad, Home, Back, Play/Pause, Volume, Mute, Power)
 * and Report ID 2 for standard 8-byte boot-style Keyboard input.
 */
class BluetoothHidManager(
    context: Context
) : RemoteTransport {

    private val appContext = context.applicationContext
    private val bluetoothManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? = bluetoothManager?.adapter
    private val executor = Executors.newSingleThreadExecutor()

    override val connectionType: ConnectionType = ConnectionType.BLUETOOTH_HID

    private val _connectionStates = MutableStateFlow<Map<Long, TransportConnectionState>>(emptyMap())
    override val connectionStates: StateFlow<Map<Long, TransportConnectionState>> = _connectionStates.asStateFlow()

    private val _bondedDevices = MutableStateFlow<List<BluetoothBondedDevice>>(emptyList())
    val bondedDevices: StateFlow<List<BluetoothBondedDevice>> = _bondedDevices.asStateFlow()

    private val _hidRegistered = MutableStateFlow(false)
    val hidRegistered: StateFlow<Boolean> = _hidRegistered.asStateFlow()

    private val _connectedHostAddress = MutableStateFlow<String?>(null)
    val connectedHostAddress: StateFlow<String?> = _connectedHostAddress.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private var hidDevice: BluetoothHidDevice? = null
    private var activeHost: BluetoothDevice? = null
    private val addressToDeviceIds = mutableMapOf<String, MutableSet<Long>>()

    val isApiSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
    val isBluetoothAvailable: Boolean get() = adapter != null
    val isBluetoothEnabled: Boolean get() = runCatching { adapter?.isEnabled == true }.getOrDefault(false)

    fun hasPermissions(): Boolean = hasRequiredPermissions(appContext)

    fun refreshBondedDevices() {
        if (!hasPermissions()) {
            _bondedDevices.value = emptyList()
            return
        }
        try {
            val paired = adapter?.bondedDevices.orEmpty()
            val connectedAddr = _connectedHostAddress.value
            _bondedDevices.value = paired.map { device ->
                BluetoothBondedDevice(
                    name = device.name?.takeIf { it.isNotBlank() } ?: device.address,
                    address = device.address,
                    isConnected = device.address == connectedAddr
                )
            }.sortedByDescending { it.isConnected }
        } catch (se: SecurityException) {
            _lastError.value = "Bluetooth permission denied"
        }
    }

    /**
     * Initializes and registers the HID Combo Remote + Keyboard SDP profile.
     */
    fun startHidProfile(): Boolean {
        if (!isApiSupported) {
            _lastError.value = "Bluetooth HID requires Android 9.0 (API 28) or higher."
            return false
        }
        if (!hasPermissions()) {
            _lastError.value = "Grant Bluetooth permissions to enable HID remote control."
            return false
        }
        if (!isBluetoothEnabled) {
            _lastError.value = "Turn on Bluetooth to connect to a TV or PC."
            return false
        }
        if (hidDevice != null && _hidRegistered.value) {
            refreshBondedDevices()
            return true
        }
        return startHidProfileApi28()
    }

    @RequiresApi(Build.VERSION_CODES.P)
    @SuppressLint("MissingPermission")
    private fun startHidProfileApi28(): Boolean {
        return try {
            val ok = adapter?.getProfileProxy(
                appContext,
                object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                        if (profile != BluetoothProfile.HID_DEVICE) return
                        val deviceProxy = proxy as BluetoothHidDevice
                        hidDevice = deviceProxy
                        val sdp = BluetoothHidDeviceAppSdpSettings(
                            "PulseIR Remote",
                            "Universal Bluetooth Remote & Keyboard",
                            "PulseIR",
                            BluetoothHidDevice.SUBCLASS1_COMBO,
                            HID_REPORT_DESCRIPTOR
                        )
                        try {
                            deviceProxy.registerApp(sdp, null, null, executor, hidCallbackApi28())
                        } catch (se: SecurityException) {
                            _lastError.value = "Bluetooth connect permission required."
                        }
                    }

                    override fun onServiceDisconnected(profile: Int) {
                        if (profile == BluetoothProfile.HID_DEVICE) {
                            hidDevice = null
                            activeHost = null
                            _hidRegistered.value = false
                            _connectedHostAddress.value = null
                        }
                    }
                },
                BluetoothProfile.HID_DEVICE
            ) ?: false
            ok
        } catch (se: SecurityException) {
            _lastError.value = "Bluetooth permission denied."
            false
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun hidCallbackApi28(): BluetoothHidDevice.Callback = object : BluetoothHidDevice.Callback() {
        @SuppressLint("MissingPermission")
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            _hidRegistered.value = registered
            if (registered) {
                _lastError.value = null
                refreshBondedDevices()
            }
        }

        @SuppressLint("MissingPermission")
        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            val addr = device.address
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    activeHost = device
                    _connectedHostAddress.value = addr
                    val devName = runCatching { device.name }.getOrNull().orEmpty().ifBlank { addr }
                    updateStatesForAddress(addr, TransportConnectionState.Connected("BT • $devName"))
                }
                BluetoothProfile.STATE_CONNECTING -> {
                    updateStatesForAddress(addr, TransportConnectionState.Connecting("Connecting via Bluetooth…"))
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (activeHost?.address == addr) {
                        activeHost = null
                        _connectedHostAddress.value = null
                    }
                    updateStatesForAddress(addr, TransportConnectionState.Disconnected("Disconnected"))
                }
            }
            refreshBondedDevices()
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun connect(device: RemoteDeviceEntity): Result<Unit> = withContext(Dispatchers.IO) {
        val address = device.bluetoothAddress?.trim().orEmpty()
        if (address.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Missing Bluetooth MAC address"))
        }
        addressToDeviceIds.getOrPut(address) { mutableSetOf() }.add(device.id)

        if (!isApiSupported) {
            setState(device.id, TransportConnectionState.Unavailable("Requires Android 9.0+"))
            return@withContext Result.failure(UnsupportedOperationException("Bluetooth HID requires API 28+"))
        }
        if (!hasPermissions()) {
            setState(device.id, TransportConnectionState.Unavailable("Bluetooth permission denied"))
            return@withContext Result.failure(SecurityException("Bluetooth permission denied"))
        }
        if (!isBluetoothEnabled) {
            setState(device.id, TransportConnectionState.Disconnected("Bluetooth is turned off"))
            return@withContext Result.failure(IllegalStateException("Bluetooth is turned off"))
        }

        setState(device.id, TransportConnectionState.Connecting("Connecting to ${device.name}…"))
        if (!_hidRegistered.value) {
            startHidProfile()
            repeat(10) {
                if (_hidRegistered.value) return@repeat
                delay(200)
            }
        }
        connectAddressInternal(address)
    }

    @SuppressLint("MissingPermission")
    fun connectToAddress(address: String): Result<Unit> {
        if (!isApiSupported) return Result.failure(UnsupportedOperationException("Requires Android 9.0+"))
        if (!hasPermissions()) return Result.failure(SecurityException("Bluetooth permission denied"))
        if (!_hidRegistered.value) startHidProfile()
        return connectAddressInternal(address)
    }

    @SuppressLint("MissingPermission")
    private fun connectAddressInternal(address: String): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return Result.failure(UnsupportedOperationException("Requires Android 9.0+"))
        }
        val proxy = hidDevice ?: return Result.failure(IllegalStateException("HID service still starting…"))
        val btDevice = runCatching { adapter?.getRemoteDevice(address) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("Paired device not found: $address"))
        return try {
            val initiated = proxy.connect(btDevice)
            if (initiated) Result.success(Unit)
            else Result.failure(IllegalStateException("Failed to initiate Bluetooth HID connection"))
        } catch (se: SecurityException) {
            Result.failure(se)
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun disconnect(device: RemoteDeviceEntity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        val addr = device.bluetoothAddress ?: return
        val host = activeHost ?: runCatching { adapter?.getRemoteDevice(addr) }.getOrNull() ?: return
        runCatching { hidDevice?.disconnect(host) }
        setState(device.id, TransportConnectionState.Disconnected("Disconnected"))
    }

    @SuppressLint("MissingPermission")
    override suspend fun sendButton(
        device: RemoteDeviceEntity,
        button: RemoteButtonEntity
    ): TransportSendResult = withContext(Dispatchers.IO) {
        if (!isApiSupported) {
            return@withContext TransportSendResult.Error(button.label, ConnectionType.BLUETOOTH_HID, "Requires Android 9.0+")
        }
        if (!hasPermissions()) {
            return@withContext TransportSendResult.Error(button.label, ConnectionType.BLUETOOTH_HID, "Bluetooth permission denied")
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return@withContext TransportSendResult.Error(button.label, ConnectionType.BLUETOOTH_HID, "Requires Android 9.0+")
        }
        val proxy = hidDevice
        val host = activeHost
        if (proxy == null || host == null) {
            return@withContext TransportSendResult.Error(
                button.label,
                ConnectionType.BLUETOOTH_HID,
                "Not connected — tap status pill to connect"
            )
        }

        val key = RemoteCommandKeys.resolve(button)
        val usage = consumerUsageForCommand(key)
        return@withContext try {
            if (usage != null) {
                val down = byteArrayOf((usage and 0xFF).toByte(), ((usage shr 8) and 0xFF).toByte())
                val up = byteArrayOf(0x00, 0x00)
                proxy.sendReport(host, REPORT_ID_CONSUMER, down)
                delay(45)
                proxy.sendReport(host, REPORT_ID_CONSUMER, up)
                TransportSendResult.Sent(button.label, ConnectionType.BLUETOOTH_HID, "HID Consumer • $key")
            } else {
                val kbd = keyboardKeyForCommand(key)
                    ?: return@withContext TransportSendResult.Error(
                        button.label,
                        ConnectionType.BLUETOOTH_HID,
                        "Unmapped BT HID key: $key"
                    )
                sendKeyboardReport(proxy, host, kbd.first, kbd.second)
                TransportSendResult.Sent(button.label, ConnectionType.BLUETOOTH_HID, "HID Keyboard • $key")
            }
        } catch (se: SecurityException) {
            TransportSendResult.Error(button.label, ConnectionType.BLUETOOTH_HID, "Bluetooth permission denied")
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun sendText(device: RemoteDeviceEntity, text: String): TransportSendResult =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                return@withContext TransportSendResult.Error("Text", ConnectionType.BLUETOOTH_HID, "Requires Android 9.0+")
            }
            if (!hasPermissions()) {
                return@withContext TransportSendResult.Error("Text", ConnectionType.BLUETOOTH_HID, "Bluetooth permission denied")
            }
            val proxy = hidDevice
            val host = activeHost
            if (proxy == null || host == null) {
                return@withContext TransportSendResult.Error("Text", ConnectionType.BLUETOOTH_HID, "Not connected")
            }
            var sentCount = 0
            try {
                for (ch in text) {
                    val keystroke = hidKeystrokeForChar(ch) ?: continue
                    sendKeyboardReport(proxy, host, keystroke.first, keystroke.second)
                    delay(20)
                    sentCount++
                }
                TransportSendResult.Sent("Text", ConnectionType.BLUETOOTH_HID, "BT Keyboard • $sentCount keys")
            } catch (se: SecurityException) {
                TransportSendResult.Error("Text", ConnectionType.BLUETOOTH_HID, "Bluetooth permission denied")
            }
        }

    @RequiresApi(Build.VERSION_CODES.P)
    @SuppressLint("MissingPermission")
    private suspend fun sendKeyboardReport(
        proxy: BluetoothHidDevice,
        host: BluetoothDevice,
        modifier: Byte,
        keyCode: Byte
    ) {
        val down = byteArrayOf(modifier, 0x00, keyCode, 0x00, 0x00, 0x00, 0x00, 0x00)
        val up = byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00)
        proxy.sendReport(host, REPORT_ID_KEYBOARD, down)
        delay(25)
        proxy.sendReport(host, REPORT_ID_KEYBOARD, up)
    }

    /**
     * Sends relative mouse pointer movement and wheel scroll via HID Report ID 3.
     */
    @SuppressLint("MissingPermission")
    fun sendMouseMove(dx: Int, dy: Int, wheel: Int = 0, buttons: Int = 0): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !hasPermissions()) return false
        val proxy = hidDevice ?: return false
        val host = activeHost ?: return false
        val report = byteArrayOf(
            (buttons and 0x07).toByte(),
            dx.coerceIn(-127, 127).toByte(),
            dy.coerceIn(-127, 127).toByte(),
            wheel.coerceIn(-127, 127).toByte()
        )
        return runCatching { proxy.sendReport(host, REPORT_ID_MOUSE, report) }.getOrDefault(false)
    }

    /**
     * Sends a left (`1`) or right (`2`) mouse click via HID Report ID 3.
     */
    @SuppressLint("MissingPermission")
    suspend fun sendMouseClick(rightClick: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !hasPermissions()) return@withContext false
        val mask = if (rightClick) 0x02 else 0x01
        val down = sendMouseMove(0, 0, 0, mask)
        delay(35)
        val up = sendMouseMove(0, 0, 0, 0)
        down && up
    }

    private fun setState(deviceId: Long, state: TransportConnectionState) {
        _connectionStates.update { it + (deviceId to state) }
    }

    private fun updateStatesForAddress(address: String, state: TransportConnectionState) {
        val ids = addressToDeviceIds[address] ?: return
        _connectionStates.update { current ->
            val next = current.toMutableMap()
            ids.forEach { next[it] = state }
            next
        }
    }

    @SuppressLint("MissingPermission")
    fun release() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { hidDevice?.unregisterApp() }
            runCatching { adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, hidDevice) }
        }
        hidDevice = null
        activeHost = null
        executor.shutdownNow()
    }

    companion object {
        const val REPORT_ID_CONSUMER = 1
        const val REPORT_ID_KEYBOARD = 2
        const val REPORT_ID_MOUSE = 3

        fun requiredPermissions(): Array<String> {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_ADVERTISE
                )
            } else {
                emptyArray()
            }
        }

        fun hasRequiredPermissions(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
            return requiredPermissions().all { perm ->
                ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
            }
        }

        /**
         * Combined USB HID Report Descriptor:
         * - Report ID 1: Consumer Control (16-bit usage code: D-pad, Home, Back, Volume, Mute, Media, Power)
         * - Report ID 2: Standard 8-byte Keyboard (Modifier + Reserved + 6 keycodes)
         */
        val HID_REPORT_DESCRIPTOR: ByteArray = byteArrayOf(
            // --- Report ID 1: Consumer Control ---
            0x05, 0x0C,                   // Usage Page (Consumer)
            0x09, 0x01,                   // Usage (Consumer Control)
            0xA1.toByte(), 0x01,          // Collection (Application)
            0x85.toByte(), REPORT_ID_CONSUMER.toByte(),
            0x19, 0x00,                   //   Usage Minimum (0x00)
            0x2A, 0xFF.toByte(), 0x03,    //   Usage Maximum (0x03FF)
            0x15, 0x00,                   //   Logical Minimum (0)
            0x26, 0xFF.toByte(), 0x03,    //   Logical Maximum (0x03FF)
            0x75, 0x10,                   //   Report Size (16)
            0x95.toByte(), 0x01,          //   Report Count (1)
            0x81.toByte(), 0x00,          //   Input (Data, Array)
            0xC0.toByte(),                // End Collection

            // --- Report ID 2: Keyboard ---
            0x05, 0x01,                   // Usage Page (Generic Desktop)
            0x09, 0x06,                   // Usage (Keyboard)
            0xA1.toByte(), 0x01,          // Collection (Application)
            0x85.toByte(), REPORT_ID_KEYBOARD.toByte(),
            0x05, 0x07,                   //   Usage Page (Key Codes)
            0x19, 0xE0.toByte(),          //   Usage Minimum (224 - Left Ctrl)
            0x29, 0xE7.toByte(),          //   Usage Maximum (231 - Right GUI)
            0x15, 0x00,                   //   Logical Minimum (0)
            0x25, 0x01,                   //   Logical Maximum (1)
            0x75, 0x01,                   //   Report Size (1)
            0x95.toByte(), 0x08,          //   Report Count (8)
            0x81.toByte(), 0x02,          //   Input (Data, Variable, Absolute) - Modifier byte
            0x95.toByte(), 0x01,          //   Report Count (1)
            0x75, 0x08,                   //   Report Size (8)
            0x81.toByte(), 0x01,          //   Input (Constant) - Reserved byte
            0x95.toByte(), 0x06,          //   Report Count (6)
            0x75, 0x08,                   //   Report Size (8)
            0x15, 0x00,                   //   Logical Minimum (0)
            0x25, 0x65,                   //   Logical Maximum (101)
            0x05, 0x07,                   //   Usage Page (Key Codes)
            0x19, 0x00,                   //   Usage Minimum (0)
            0x29, 0x65,                   //   Usage Maximum (101)
            0x81.toByte(), 0x00,          //   Input (Data, Array) - Key array
            0xC0.toByte(),                // End Collection

            // --- Report ID 3: Mouse / Touchpad ---
            0x05, 0x01,                   // Usage Page (Generic Desktop)
            0x09, 0x02,                   // Usage (Mouse)
            0xA1.toByte(), 0x01,          // Collection (Application)
            0x85.toByte(), REPORT_ID_MOUSE.toByte(),
            0x09, 0x01,                   //   Usage (Pointer)
            0xA1.toByte(), 0x00,          //   Collection (Physical)
            0x05, 0x09,                   //     Usage Page (Button)
            0x19, 0x01,                   //     Usage Minimum (Button 1)
            0x29, 0x03,                   //     Usage Maximum (Button 3)
            0x15, 0x00,                   //     Logical Minimum (0)
            0x25, 0x01,                   //     Logical Maximum (1)
            0x95.toByte(), 0x03,          //     Report Count (3)
            0x75, 0x01,                   //     Report Size (1)
            0x81.toByte(), 0x02,          //     Input (Data, Variable, Absolute)
            0x95.toByte(), 0x01,          //     Report Count (1)
            0x75, 0x05,                   //     Report Size (5)
            0x81.toByte(), 0x01,          //     Input (Constant) - padding
            0x05, 0x01,                   //     Usage Page (Generic Desktop)
            0x09, 0x30,                   //     Usage (X)
            0x09, 0x31,                   //     Usage (Y)
            0x09, 0x38,                   //     Usage (Wheel)
            0x15, 0x81.toByte(),          //     Logical Minimum (-127)
            0x25, 0x7F,                   //     Logical Maximum (127)
            0x75, 0x08,                   //     Report Size (8)
            0x95.toByte(), 0x03,          //     Report Count (3)
            0x81.toByte(), 0x06,          //     Input (Data, Variable, Relative)
            0xC0.toByte(),                //   End Collection
            0xC0.toByte()                 // End Collection
        )

        /**
         * Maps canonical command keys to USB HID Consumer Control 16-bit Usage IDs.
         */
        internal fun consumerUsageForCommand(commandKey: String): Int? = when (commandKey.uppercase()) {
            RemoteCommandKeys.POWER -> 0x0030       // Power
            RemoteCommandKeys.DPAD_UP -> 0x0042     // Menu Up
            RemoteCommandKeys.DPAD_DOWN -> 0x0043   // Menu Down
            RemoteCommandKeys.DPAD_LEFT -> 0x0044   // Menu Left
            RemoteCommandKeys.DPAD_RIGHT -> 0x0045  // Menu Right
            RemoteCommandKeys.DPAD_OK -> 0x0041     // Menu Pick / Select
            RemoteCommandKeys.MENU -> 0x0040        // Menu
            RemoteCommandKeys.CH_UP -> 0x009C       // Channel Increment
            RemoteCommandKeys.CH_DOWN -> 0x009D     // Channel Decrement
            RemoteCommandKeys.NEXT -> 0x00B5        // Scan Next Track
            RemoteCommandKeys.PREV -> 0x00B6        // Scan Previous Track
            RemoteCommandKeys.STOP -> 0x00B7        // Stop
            RemoteCommandKeys.FAST_FWD -> 0x00B3    // Fast Forward
            RemoteCommandKeys.REWIND -> 0x00B4      // Rewind
            RemoteCommandKeys.PLAY_PAUSE -> 0x00CD  // Play/Pause
            RemoteCommandKeys.MUTE -> 0x00E2        // Mute
            RemoteCommandKeys.VOL_UP -> 0x00E9      // Volume Increment
            RemoteCommandKeys.VOL_DOWN -> 0x00EA    // Volume Decrement
            RemoteCommandKeys.HOME -> 0x0223        // AC Home
            RemoteCommandKeys.BACK -> 0x0224        // AC Back
            else -> null
        }

        internal fun keyboardKeyForCommand(commandKey: String): Pair<Byte, Byte>? = when (commandKey.uppercase()) {
            RemoteCommandKeys.ENTER -> 0x00.toByte() to 0x28.toByte()
            RemoteCommandKeys.BACKSPACE -> 0x00.toByte() to 0x2A.toByte()
            RemoteCommandKeys.DASH -> 0x00.toByte() to 0x2D.toByte()
            RemoteCommandKeys.DIGIT_0 -> 0x00.toByte() to 0x27.toByte()
            RemoteCommandKeys.DIGIT_1 -> 0x00.toByte() to 0x1E.toByte()
            RemoteCommandKeys.DIGIT_2 -> 0x00.toByte() to 0x1F.toByte()
            RemoteCommandKeys.DIGIT_3 -> 0x00.toByte() to 0x20.toByte()
            RemoteCommandKeys.DIGIT_4 -> 0x00.toByte() to 0x21.toByte()
            RemoteCommandKeys.DIGIT_5 -> 0x00.toByte() to 0x22.toByte()
            RemoteCommandKeys.DIGIT_6 -> 0x00.toByte() to 0x23.toByte()
            RemoteCommandKeys.DIGIT_7 -> 0x00.toByte() to 0x24.toByte()
            RemoteCommandKeys.DIGIT_8 -> 0x00.toByte() to 0x25.toByte()
            RemoteCommandKeys.DIGIT_9 -> 0x00.toByte() to 0x26.toByte()
            else -> null
        }

        /**
         * Maps ASCII characters to `(modifierByte, hidUsageCode)` for Report ID 2.
         */
        internal fun hidKeystrokeForChar(ch: Char): Pair<Byte, Byte>? {
            val shift: Byte = 0x02
            val none: Byte = 0x00
            return when (ch) {
                in 'a'..'z' -> none to (0x04 + (ch - 'a')).toByte()
                in 'A'..'Z' -> shift to (0x04 + (ch - 'A')).toByte()
                in '1'..'9' -> none to (0x1E + (ch - '1')).toByte()
                '0' -> none to 0x27.toByte()
                '\n' -> none to 0x28.toByte()
                '\b' -> none to 0x2A.toByte()
                ' ' -> none to 0x2C.toByte()
                '-' -> none to 0x2D.toByte()
                '_' -> shift to 0x2D.toByte()
                '=' -> none to 0x2E.toByte()
                '+' -> shift to 0x2E.toByte()
                '.' -> none to 0x37.toByte()
                ',' -> none to 0x36.toByte()
                '/' -> none to 0x38.toByte()
                '?' -> shift to 0x38.toByte()
                ':' -> shift to 0x33.toByte()
                ';' -> none to 0x33.toByte()
                '@' -> shift to 0x1F.toByte()
                '!' -> shift to 0x1E.toByte()
                else -> null
            }
        }
    }
}
