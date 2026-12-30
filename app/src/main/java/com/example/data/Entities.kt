package com.example.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.ir.ButtonSection
import com.example.ir.DeviceType
import com.example.ir.IrFormat

/**
 * Room entity representing a saved physical remote profile.
 */
@Entity(tableName = "remotes")
data class RemoteDeviceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val brand: String,
    val deviceType: String, // DeviceType.name
    val createdAt: Long = System.currentTimeMillis(),
    val sortOrder: Int = 0,
    val connectionType: String = "IR", // ConnectionType.name
    val hostAddress: String? = null,
    val port: Int? = null,
    val wifiBrand: String? = null, // WifiTvBrand.name
    val pairingToken: String? = null,
    val bluetoothAddress: String? = null,
    val macAddress: String? = null,
    val roomTag: String = "Living Room"
) {
    val type: DeviceType
        get() = DeviceType.fromString(deviceType)

    val transportType: com.example.transport.ConnectionType
        get() = com.example.transport.ConnectionType.fromString(connectionType)

    val tvBrand: com.example.transport.WifiTvBrand?
        get() = wifiBrand?.let { com.example.transport.WifiTvBrand.fromString(it) }
}

/**
 * Room entity representing a single IR button belonging to a [RemoteDeviceEntity].
 */
@Entity(
    tableName = "remote_buttons",
    foreignKeys = [
        ForeignKey(
            entity = RemoteDeviceEntity::class,
            parentColumns = ["id"],
            childColumns = ["deviceId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("deviceId")]
)
data class RemoteButtonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deviceId: Long,
    val label: String,
    val section: String, // ButtonSection.name
    val iconKey: String,
    val format: String, // IrFormat.name
    val frequencyHz: Int,
    val payload: String,
    val sortOrder: Int = 0,
    val connectionType: String = "IR", // ConnectionType.name
    val commandKey: String? = null,
    val isPinned: Boolean = false,
    val customColorHex: String? = null
) {
    val buttonSection: ButtonSection
        get() = ButtonSection.fromString(section)

    val irFormat: IrFormat
        get() = IrFormat.fromString(format)

    val transportType: com.example.transport.ConnectionType
        get() = com.example.transport.ConnectionType.fromString(connectionType)
}

/**
 * Aggregate pairing a remote profile with all of its ordered buttons.
 */
data class RemoteWithButtons(
    @Embedded val device: RemoteDeviceEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "deviceId"
    )
    val buttons: List<RemoteButtonEntity>
) {
    val sortedButtons: List<RemoteButtonEntity>
        get() = buttons.sortedBy { it.sortOrder }
}

/**
 * Room entity caching a single device model entry from the Flipper-IRDB repository
 * so the complete searchable catalog stays inside the app offline.
 */
@Entity(
    tableName = "irdb_entries",
    indices = [Index("category"), Index("brand"), Index("isDownloaded"), Index("source")]
)
data class IrdbEntryEntity(
    @PrimaryKey val path: String,
    val category: String,
    val brand: String,
    val modelName: String,
    val deviceType: String,
    val isDownloaded: Boolean = false,
    val savedRemoteId: Long? = null,
    val buttonCount: Int = 0,
    val source: String = "FLIPPER" // IrdbSource.name
) {
    val type: DeviceType
        get() = DeviceType.fromString(deviceType)

    val displayCategory: String
        get() = category.replace('_', ' ')

    val irdbSource: com.example.ir.IrdbSource
        get() = com.example.ir.IrdbSource.fromString(source)
}

/**
 * Room entity representing a saved Macro / Scene sequence.
 */
@Entity(tableName = "macros")
data class MacroEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Room entity representing a single timed step inside a [MacroEntity].
 */
@Entity(
    tableName = "macro_steps",
    foreignKeys = [
        ForeignKey(
            entity = MacroEntity::class,
            parentColumns = ["id"],
            childColumns = ["macroId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = RemoteButtonEntity::class,
            parentColumns = ["id"],
            childColumns = ["buttonId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("macroId"), Index("buttonId")]
)
data class MacroStepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val macroId: Long,
    val buttonId: Long,
    val remoteName: String,
    val buttonLabel: String,
    val delayAfterMs: Long = 500L,
    val stepOrder: Int = 0
)

/**
 * Aggregate pairing a Macro with its ordered steps.
 */
data class MacroWithSteps(
    @Embedded val macro: MacroEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "macroId"
    )
    val steps: List<MacroStepEntity>
) {
    val sortedSteps: List<MacroStepEntity>
        get() = steps.sortedBy { it.stepOrder }
}
