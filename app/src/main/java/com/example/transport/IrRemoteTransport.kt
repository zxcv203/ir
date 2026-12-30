package com.example.transport

import com.example.data.RemoteButtonEntity
import com.example.data.RemoteDeviceEntity
import com.example.ir.IrManagerHelper
import com.example.ir.IrTransmissionResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [RemoteTransport] adapter wrapping the existing hardware [IrManagerHelper].
 */
class IrRemoteTransport(
    private val irHelper: IrManagerHelper
) : RemoteTransport {

    override val connectionType: ConnectionType = ConnectionType.IR

    private val _connectionStates = MutableStateFlow<Map<Long, TransportConnectionState>>(emptyMap())
    override val connectionStates: StateFlow<Map<Long, TransportConnectionState>> = _connectionStates.asStateFlow()

    val hasEmitter: Boolean get() = irHelper.hasIrEmitter()
    val carrierSummary: String? get() = irHelper.carrierFrequencySummary()

    override suspend fun connect(device: RemoteDeviceEntity): Result<Unit> = Result.success(Unit)

    override suspend fun disconnect(device: RemoteDeviceEntity) = Unit

    override suspend fun sendButton(
        device: RemoteDeviceEntity,
        button: RemoteButtonEntity
    ): TransportSendResult {
        val result = irHelper.transmitButton(
            label = button.label,
            format = button.irFormat,
            frequencyHz = button.frequencyHz,
            payload = button.payload
        )
        return when (result) {
            is IrTransmissionResult.Sent -> {
                val kHz = "%.1f kHz".format(result.frequencyHz / 1000.0)
                TransportSendResult.Sent(
                    buttonLabel = result.buttonLabel,
                    connectionType = ConnectionType.IR,
                    detail = "${result.protocolLabel} • $kHz • ${result.pulseCount} pulses",
                    simulated = result.simulated,
                    frequencyHz = result.frequencyHz,
                    pulseCount = result.pulseCount
                )
            }
            is IrTransmissionResult.Error -> TransportSendResult.Error(
                buttonLabel = result.buttonLabel,
                connectionType = ConnectionType.IR,
                message = result.message
            )
        }
    }

    override suspend fun sendText(device: RemoteDeviceEntity, text: String): TransportSendResult {
        return TransportSendResult.Error(
            buttonLabel = "Text",
            connectionType = ConnectionType.IR,
            message = "Text input is only supported on Wi-Fi Smart TV and Bluetooth HID remotes."
        )
    }

    /**
     * Direct IR transmit helper for Auto-Finder or raw test triggers.
     */
    fun transmitRaw(
        label: String,
        format: com.example.ir.IrFormat,
        frequencyHz: Int,
        payload: String
    ): IrTransmissionResult = irHelper.transmitButton(label, format, frequencyHz, payload)
}
