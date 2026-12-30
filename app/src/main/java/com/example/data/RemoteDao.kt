package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface RemoteDao {

    @Transaction
    @Query("SELECT * FROM remotes ORDER BY sortOrder ASC, createdAt ASC")
    fun observeAllRemotesWithButtons(): Flow<List<RemoteWithButtons>>

    @Transaction
    @Query("SELECT * FROM remotes WHERE id = :deviceId LIMIT 1")
    fun observeRemoteWithButtons(deviceId: Long): Flow<RemoteWithButtons?>

    @Query("SELECT COUNT(*) FROM remotes")
    suspend fun getRemoteCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRemote(remote: RemoteDeviceEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertButton(button: RemoteButtonEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertButtons(buttons: List<RemoteButtonEntity>)

    @Transaction
    suspend fun insertRemoteWithButtons(
        remote: RemoteDeviceEntity,
        buttons: List<RemoteButtonEntity>
    ): Long {
        val deviceId = insertRemote(remote)
        if (buttons.isNotEmpty()) {
            insertButtons(
                buttons.mapIndexed { index, button ->
                    button.copy(deviceId = deviceId, sortOrder = index)
                }
            )
        }
        return deviceId
    }

    @Query("DELETE FROM remotes WHERE id = :deviceId")
    suspend fun deleteRemoteById(deviceId: Long)

    @Query("DELETE FROM remote_buttons WHERE id = :buttonId")
    suspend fun deleteButtonById(buttonId: Long)

    @Query("DELETE FROM remotes WHERE id = :deviceId")
    suspend fun deleteRemote(deviceId: Long)

    // --- Flipper-IRDB offline catalog ---

    @Query("SELECT * FROM irdb_entries ORDER BY category ASC, brand ASC, modelName ASC")
    fun observeAllIrdbEntries(): Flow<List<IrdbEntryEntity>>

    @Query("SELECT COUNT(*) FROM irdb_entries")
    suspend fun getIrdbEntryCount(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIrdbEntriesIgnoreExisting(entries: List<IrdbEntryEntity>)

    @Query(
        "UPDATE irdb_entries SET isDownloaded = 1, savedRemoteId = :remoteId, buttonCount = :buttonCount WHERE path = :path"
    )
    suspend fun markIrdbDownloaded(path: String, remoteId: Long, buttonCount: Int)

    @Query(
        "UPDATE irdb_entries SET isDownloaded = 0, savedRemoteId = NULL, buttonCount = 0 WHERE savedRemoteId = :remoteId"
    )
    suspend fun clearIrdbSavedFlagForRemote(remoteId: Long)

    @Query("SELECT * FROM remote_buttons WHERE id = :buttonId LIMIT 1")
    suspend fun getButtonById(buttonId: Long): RemoteButtonEntity?

    @Query("SELECT * FROM remotes ORDER BY sortOrder ASC, createdAt ASC LIMIT 1")
    suspend fun getFirstRemote(): RemoteDeviceEntity?

    @Transaction
    @Query("SELECT * FROM remotes WHERE id = :deviceId LIMIT 1")
    suspend fun getRemoteWithButtons(deviceId: Long): RemoteWithButtons?

    @Query("SELECT * FROM remotes WHERE id = :deviceId LIMIT 1")
    suspend fun getRemoteById(deviceId: Long): RemoteDeviceEntity?

    @Query("UPDATE remotes SET pairingToken = :token WHERE id = :deviceId")
    suspend fun updateWifiPairingToken(deviceId: Long, token: String?)

    @Query("UPDATE remotes SET roomTag = :roomTag WHERE id = :deviceId")
    suspend fun updateRemoteRoom(deviceId: Long, roomTag: String)

    @Query("UPDATE remotes SET macAddress = :mac WHERE id = :deviceId")
    suspend fun updateRemoteMac(deviceId: Long, mac: String?)

    @Query("UPDATE remotes SET sortOrder = :sortOrder WHERE id = :deviceId")
    suspend fun updateRemoteSortOrder(deviceId: Long, sortOrder: Int)

    @Query("UPDATE remote_buttons SET isPinned = :isPinned, customColorHex = :colorHex WHERE id = :buttonId")
    suspend fun updateButtonCustomization(buttonId: Long, isPinned: Boolean, colorHex: String?)

    // --- Macros / Scenes ---

    @Transaction
    @Query("SELECT * FROM macros ORDER BY createdAt DESC")
    fun observeAllMacros(): Flow<List<MacroWithSteps>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMacro(macro: MacroEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMacroSteps(steps: List<MacroStepEntity>)

    @Transaction
    suspend fun insertMacroWithSteps(macro: MacroEntity, steps: List<MacroStepEntity>): Long {
        val macroId = insertMacro(macro)
        if (steps.isNotEmpty()) {
            insertMacroSteps(steps.mapIndexed { idx, s -> s.copy(macroId = macroId, stepOrder = idx) })
        }
        return macroId
    }

    @Query("DELETE FROM macros WHERE id = :macroId")
    suspend fun deleteMacroById(macroId: Long)
}
