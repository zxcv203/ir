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
    val sortOrder: Int = 0
) {
    val type: DeviceType
        get() = DeviceType.fromString(deviceType)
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
    val sortOrder: Int = 0
) {
    val buttonSection: ButtonSection
        get() = ButtonSection.fromString(section)

    val irFormat: IrFormat
        get() = IrFormat.fromString(format)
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
    indices = [Index("category"), Index("brand"), Index("isDownloaded")]
)
data class IrdbEntryEntity(
    @PrimaryKey val path: String,
    val category: String,
    val brand: String,
    val modelName: String,
    val deviceType: String,
    val isDownloaded: Boolean = false,
    val savedRemoteId: Long? = null,
    val buttonCount: Int = 0
) {
    val type: DeviceType
        get() = DeviceType.fromString(deviceType)

    val displayCategory: String
        get() = category.replace('_', ' ')
}
