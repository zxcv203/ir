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
}
