package com.example.sharedrop.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "transfers",
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["status"]),
        Index(value = ["direction"])
    ]
)
data class TransferEntity(
    @PrimaryKey val transferId: String,
    val fileName: String,
    val fileSize: Long,
    val fileType: String,
    val peerName: String,
    val direction: String,
    val method: String,
    val status: String,
    val timestamp: Long,
    val completedAt: Long? = null,
    val errorMessage: String? = null,
    val fileCount: Int = 1,
    val checksumHex: String? = null
)

@Entity(
    tableName = "transfer_files",
    foreignKeys = [
        ForeignKey(
            entity = TransferEntity::class,
            parentColumns = ["transferId"],
            childColumns = ["transferId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["transferId"])]
)
data class TransferFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transferId: String,
    val fileName: String,
    val sizeBytes: Long,
    val mimeType: String,
    val localUri: String,
    val sha256: String? = null
)

@Entity(
    tableName = "devices",
    indices = [Index(value = ["isTrusted"]), Index(value = ["lastSeenAt"])]
)
data class DeviceEntity(
    @PrimaryKey val deviceId: String,
    val displayName: String,
    val lastHost: String? = null,
    val lastPort: Int = 45880,
    val preferredMethod: String,
    val deviceAddress: String? = null,
    val isTrusted: Boolean = false,
    val lastSeenAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sessions",
    foreignKeys = [
        ForeignKey(
            entity = DeviceEntity::class,
            parentColumns = ["deviceId"],
            childColumns = ["peerDeviceId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["peerDeviceId"]), Index(value = ["expiresAt"])]
)
data class SessionEntity(
    @PrimaryKey val sessionId: String,
    val peerDeviceId: String,
    val method: String,
    val createdAt: Long,
    val expiresAt: Long,
    val isActive: Boolean
)

@Entity(
    tableName = "groups",
    indices = [Index(value = ["createdAt"])]
)
data class GroupEntity(
    @PrimaryKey val groupId: String,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "group_members",
    primaryKeys = ["groupId", "deviceId"],
    foreignKeys = [
        ForeignKey(
            entity = GroupEntity::class,
            parentColumns = ["groupId"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = DeviceEntity::class,
            parentColumns = ["deviceId"],
            childColumns = ["deviceId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["groupId"]), Index(value = ["deviceId"])]
)
data class GroupMemberEntity(
    val groupId: String,
    val deviceId: String,
    val lastStatus: String,
    val updatedAt: Long = System.currentTimeMillis()
)
