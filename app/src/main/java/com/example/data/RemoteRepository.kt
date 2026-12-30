package com.example.data

import android.content.Context
import com.example.ir.ButtonSection
import com.example.ir.DeviceType
import com.example.ir.IrFormat
import com.example.ir.ParsedFlipperButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Single source of truth for offline remotes and buttons backed by Room.
 */
class RemoteRepository(
    private val context: Context,
    private val dao: RemoteDao
) {
    val allRemotes: Flow<List<RemoteWithButtons>> = dao.observeAllRemotesWithButtons()

    fun observeRemote(deviceId: Long): Flow<RemoteWithButtons?> =
        dao.observeRemoteWithButtons(deviceId)

    /**
     * Populates the starter TV, AC, and AV Receiver remotes if the database is empty.
     */
    suspend fun seedIfEmpty() = withContext(Dispatchers.IO) {
        if (dao.getRemoteCount() == 0) {
            val seeds = SeedJsonLoader.loadSeedRemotes(context)
            for ((device, buttons) in seeds) {
                dao.insertRemoteWithButtons(device, buttons)
            }
        }
    }

    suspend fun createRemote(
        name: String,
        brand: String,
        type: DeviceType
    ): Long = withContext(Dispatchers.IO) {
        val count = dao.getRemoteCount()
        dao.insertRemote(
            RemoteDeviceEntity(
                name = name.trim(),
                brand = brand.trim().ifBlank { "Custom" },
                deviceType = type.name,
                sortOrder = count
            )
        )
    }

    suspend fun importFlipperRemote(
        name: String,
        brand: String,
        type: DeviceType,
        buttons: List<ParsedFlipperButton>
    ): Long = withContext(Dispatchers.IO) {
        val count = dao.getRemoteCount()
        val device = RemoteDeviceEntity(
            name = name.trim().ifBlank { "Imported Remote" },
            brand = brand.trim().ifBlank { "Flipper-IRDB" },
            deviceType = type.name,
            sortOrder = count
        )
        val entities = buttons.mapIndexed { index, button ->
            RemoteButtonEntity(
                deviceId = 0L,
                label = button.name,
                section = button.section.name,
                iconKey = button.iconKey,
                format = button.format.name,
                frequencyHz = button.frequencyHz,
                payload = button.payload,
                sortOrder = index
            )
        }
        dao.insertRemoteWithButtons(device, entities)
    }

    suspend fun addCustomButton(
        deviceId: Long,
        label: String,
        section: ButtonSection,
        iconKey: String,
        format: IrFormat,
        frequencyHz: Int,
        payload: String,
        sortOrder: Int
    ): Long = withContext(Dispatchers.IO) {
        dao.insertButton(
            RemoteButtonEntity(
                deviceId = deviceId,
                label = label.trim(),
                section = section.name,
                iconKey = iconKey,
                format = format.name,
                frequencyHz = frequencyHz,
                payload = payload.trim(),
                sortOrder = sortOrder
            )
        )
    }

    suspend fun deleteRemote(deviceId: Long) = withContext(Dispatchers.IO) {
        dao.clearIrdbSavedFlagForRemote(deviceId)
        dao.deleteRemoteById(deviceId)
    }

    suspend fun deleteButton(buttonId: Long) = withContext(Dispatchers.IO) {
        dao.deleteButtonById(buttonId)
    }

    val allMacros: Flow<List<MacroWithSteps>> = dao.observeAllMacros()

    suspend fun getButtonById(buttonId: Long): RemoteButtonEntity? = withContext(Dispatchers.IO) {
        dao.getButtonById(buttonId)
    }

    suspend fun createMacro(name: String, steps: List<MacroStepEntity>): Long = withContext(Dispatchers.IO) {
        dao.insertMacroWithSteps(MacroEntity(name = name.trim()), steps)
    }

    suspend fun deleteMacro(macroId: Long) = withContext(Dispatchers.IO) {
        dao.deleteMacroById(macroId)
    }

    suspend fun createWifiRemote(
        name: String,
        brand: com.example.transport.WifiTvBrand,
        hostAddress: String,
        port: Int = brand.defaultPort,
        pairingToken: String? = null
    ): Long = withContext(Dispatchers.IO) {
        val count = dao.getRemoteCount()
        val device = RemoteDeviceEntity(
            name = name.trim().ifBlank { "${brand.displayName} TV" },
            brand = brand.displayName,
            deviceType = DeviceType.TV.name,
            sortOrder = count,
            connectionType = com.example.transport.ConnectionType.WIFI.name,
            hostAddress = hostAddress.trim(),
            port = port,
            wifiBrand = brand.name,
            pairingToken = pairingToken
        )
        val buttons = com.example.transport.RemoteCommandKeys.starterButtonsFor(
            connectionType = com.example.transport.ConnectionType.WIFI,
            deviceType = DeviceType.TV
        )
        dao.insertRemoteWithButtons(device, buttons)
    }

    suspend fun createBluetoothRemote(
        name: String,
        bluetoothAddress: String
    ): Long = withContext(Dispatchers.IO) {
        val count = dao.getRemoteCount()
        val device = RemoteDeviceEntity(
            name = name.trim().ifBlank { "Bluetooth Device" },
            brand = "Bluetooth HID",
            deviceType = DeviceType.TV.name,
            sortOrder = count,
            connectionType = com.example.transport.ConnectionType.BLUETOOTH_HID.name,
            bluetoothAddress = bluetoothAddress.trim()
        )
        val buttons = com.example.transport.RemoteCommandKeys.starterButtonsFor(
            connectionType = com.example.transport.ConnectionType.BLUETOOTH_HID,
            deviceType = DeviceType.TV
        )
        dao.insertRemoteWithButtons(device, buttons)
    }

    suspend fun getRemoteById(deviceId: Long): RemoteDeviceEntity? = withContext(Dispatchers.IO) {
        dao.getRemoteById(deviceId)
    }

    suspend fun updateWifiPairingToken(deviceId: Long, token: String?) = withContext(Dispatchers.IO) {
        dao.updateWifiPairingToken(deviceId, token)
    }

    suspend fun updateRemoteRoom(deviceId: Long, roomTag: String) = withContext(Dispatchers.IO) {
        dao.updateRemoteRoom(deviceId, roomTag.trim().ifBlank { "Living Room" })
    }

    suspend fun updateRemoteMac(deviceId: Long, mac: String?) = withContext(Dispatchers.IO) {
        dao.updateRemoteMac(deviceId, mac?.trim()?.takeIf { it.isNotEmpty() })
    }

    suspend fun reorderRemotes(orderedIds: List<Long>) = withContext(Dispatchers.IO) {
        orderedIds.forEachIndexed { index, id ->
            dao.updateRemoteSortOrder(id, index)
        }
    }

    suspend fun updateButtonCustomization(
        buttonId: Long,
        isPinned: Boolean,
        colorHex: String?
    ) = withContext(Dispatchers.IO) {
        dao.updateButtonCustomization(buttonId, isPinned, colorHex)
    }

    suspend fun restoreBackupJson(jsonText: String): Result<Int> = withContext(Dispatchers.IO) {
        BackupExporter.parseLibraryBackupJson(jsonText).map { pairs ->
            var inserted = 0
            for ((device, buttons) in pairs) {
                dao.insertRemoteWithButtons(device, buttons)
                inserted++
            }
            inserted
        }
    }
}
