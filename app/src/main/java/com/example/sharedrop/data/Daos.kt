package com.example.sharedrop.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TransferDao {
    @Query("SELECT * FROM transfers ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<TransferEntity>>

    @Query("SELECT * FROM transfers WHERE transferId = :transferId LIMIT 1")
    fun observeById(transferId: String): Flow<TransferEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(transfer: TransferEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFiles(files: List<TransferFileEntity>)

    @Query(
        """
        UPDATE transfers
        SET status = :status,
            completedAt = :completedAt,
            errorMessage = :errorMessage,
            checksumHex = COALESCE(:checksumHex, checksumHex)
        WHERE transferId = :transferId
        """
    )
    suspend fun updateStatus(
        transferId: String,
        status: String,
        completedAt: Long?,
        errorMessage: String?,
        checksumHex: String?
    )

    @Query("SELECT * FROM transfer_files WHERE transferId = :transferId ORDER BY id ASC")
    suspend fun getFilesForTransfer(transferId: String): List<TransferFileEntity>

    @Query("DELETE FROM transfers WHERE transferId = :transferId")
    suspend fun deleteById(transferId: String)

    @Query("DELETE FROM transfers")
    suspend fun clearAll()
}

@Dao
interface DeviceDao {
    @Query("SELECT * FROM devices WHERE isTrusted = 1 ORDER BY lastSeenAt DESC")
    fun observeTrusted(): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM devices WHERE deviceId = :deviceId LIMIT 1")
    suspend fun findById(deviceId: String): DeviceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(device: DeviceEntity)

    @Query("UPDATE devices SET isTrusted = :trusted WHERE deviceId = :deviceId")
    suspend fun setTrusted(deviceId: String, trusted: Boolean)

    @Query("UPDATE devices SET displayName = :displayName WHERE deviceId = :deviceId")
    suspend fun rename(deviceId: String, displayName: String)

    @Query("DELETE FROM devices WHERE deviceId = :deviceId")
    suspend fun deleteById(deviceId: String)
}

@Dao
interface SessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: SessionEntity)

    @Query("UPDATE sessions SET isActive = 0 WHERE sessionId = :sessionId")
    suspend fun deactivate(sessionId: String)

    @Query("DELETE FROM sessions WHERE expiresAt < :nowMs")
    suspend fun pruneExpired(nowMs: Long)
}

@Dao
interface GroupDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGroup(group: GroupEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMembers(members: List<GroupMemberEntity>)

    @Query(
        """
        UPDATE group_members
        SET lastStatus = :status, updatedAt = :updatedAt
        WHERE groupId = :groupId AND deviceId = :deviceId
        """
    )
    suspend fun updateMemberStatus(groupId: String, deviceId: String, status: String, updatedAt: Long)
}
