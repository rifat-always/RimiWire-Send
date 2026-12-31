package com.example.sharedrop.data

import com.example.sharedrop.core.FileUtils
import com.example.sharedrop.domain.ConnectionMethod
import com.example.sharedrop.domain.DeviceRepository
import com.example.sharedrop.domain.GroupRepository
import com.example.sharedrop.domain.PeerDevice
import com.example.sharedrop.domain.SharedFileItem
import com.example.sharedrop.domain.TransferDirection
import com.example.sharedrop.domain.TransferHistoryRecord
import com.example.sharedrop.domain.TransferRepository
import com.example.sharedrop.domain.TransferStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomTransferRepository(private val transferDao: TransferDao) : TransferRepository {

    override fun observeHistory(): Flow<List<TransferHistoryRecord>> =
        transferDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeTransferById(transferId: String): Flow<TransferHistoryRecord?> =
        transferDao.observeById(transferId).map { it?.toDomain() }

    override suspend fun recordTransferStart(record: TransferHistoryRecord, files: List<SharedFileItem>) {
        transferDao.upsert(record.toEntity())
        if (files.isNotEmpty()) {
            transferDao.insertFiles(
                files.map { file ->
                    TransferFileEntity(
                        transferId = record.transferId,
                        fileName = file.name,
                        sizeBytes = file.sizeBytes,
                        mimeType = file.mimeType,
                        localUri = file.uriString
                    )
                }
            )
        }
    }

    override suspend fun updateTransferStatus(
        transferId: String,
        status: TransferStatus,
        completedAt: Long?,
        errorMessage: String?,
        checksumHex: String?
    ) {
        transferDao.updateStatus(
            transferId = transferId,
            status = status.name,
            completedAt = completedAt,
            errorMessage = errorMessage,
            checksumHex = checksumHex
        )
    }

    override suspend fun clearHistory() {
        transferDao.clearAll()
    }

    override suspend fun deleteTransfer(transferId: String) {
        transferDao.deleteById(transferId)
    }

    override suspend fun getFilesForTransfer(transferId: String): List<SharedFileItem> =
        transferDao.getFilesForTransfer(transferId).map { entity ->
            SharedFileItem(
                id = entity.localUri,
                uriString = entity.localUri,
                name = entity.fileName,
                sizeBytes = entity.sizeBytes,
                mimeType = entity.mimeType,
                category = FileUtils.classifyCategory(entity.fileName, entity.mimeType)
            )
        }

    private fun TransferEntity.toDomain() = TransferHistoryRecord(
        transferId = transferId,
        fileName = fileName,
        fileSize = fileSize,
        fileType = fileType,
        peerName = peerName,
        direction = runCatching { TransferDirection.valueOf(direction) }.getOrDefault(TransferDirection.SEND),
        method = runCatching { ConnectionMethod.valueOf(method) }.getOrDefault(ConnectionMethod.LOCAL_WIFI),
        status = runCatching { TransferStatus.valueOf(status) }.getOrDefault(TransferStatus.PENDING),
        timestamp = timestamp,
        completedAt = completedAt,
        errorMessage = errorMessage,
        fileCount = fileCount,
        checksumHex = checksumHex
    )

    private fun TransferHistoryRecord.toEntity() = TransferEntity(
        transferId = transferId,
        fileName = fileName,
        fileSize = fileSize,
        fileType = fileType,
        peerName = peerName,
        direction = direction.name,
        method = method.name,
        status = status.name,
        timestamp = timestamp,
        completedAt = completedAt,
        errorMessage = errorMessage,
        fileCount = fileCount,
        checksumHex = checksumHex
    )
}

class RoomDeviceRepository(private val deviceDao: DeviceDao) : DeviceRepository {

    override fun observeTrustedDevices(): Flow<List<PeerDevice>> =
        deviceDao.observeTrusted().map { rows ->
            rows.map {
                PeerDevice(
                    id = it.deviceId,
                    name = it.displayName,
                    host = it.lastHost,
                    port = it.lastPort,
                    method = runCatching { ConnectionMethod.valueOf(it.preferredMethod) }
                        .getOrDefault(ConnectionMethod.LOCAL_WIFI),
                    deviceAddress = it.deviceAddress,
                    isTrusted = it.isTrusted,
                    isReachable = false,
                    signalHint = "Trusted",
                    lastSeenAt = it.lastSeenAt
                )
            }
        }

    override suspend fun upsertDevice(device: PeerDevice) {
        val existing = deviceDao.findById(device.id)
        deviceDao.upsert(
            DeviceEntity(
                deviceId = device.id,
                displayName = device.name,
                lastHost = device.host,
                lastPort = device.port,
                preferredMethod = device.method.name,
                deviceAddress = device.deviceAddress,
                isTrusted = existing?.isTrusted ?: device.isTrusted,
                lastSeenAt = System.currentTimeMillis()
            )
        )
    }

    override suspend fun setTrusted(deviceId: String, trusted: Boolean) {
        deviceDao.setTrusted(deviceId, trusted)
    }

    override suspend fun renameDevice(deviceId: String, newName: String) {
        val clean = newName.trim().take(40)
        if (clean.isNotEmpty()) {
            deviceDao.rename(deviceId, clean)
        }
    }

    override suspend fun removeDevice(deviceId: String) {
        deviceDao.deleteById(deviceId)
    }

    override suspend fun isTrusted(deviceId: String): Boolean {
        return deviceDao.findById(deviceId)?.isTrusted == true
    }
}

class RoomGroupRepository(
    private val groupDao: GroupDao,
    private val deviceDao: DeviceDao
) : GroupRepository {

    override suspend fun createGroup(groupId: String, name: String, members: List<PeerDevice>) {
        groupDao.upsertGroup(GroupEntity(groupId = groupId, name = name))
        members.forEach { member ->
            val existing = deviceDao.findById(member.id)
            deviceDao.upsert(
                DeviceEntity(
                    deviceId = member.id,
                    displayName = member.name,
                    lastHost = member.host,
                    lastPort = member.port,
                    preferredMethod = member.method.name,
                    deviceAddress = member.deviceAddress,
                    isTrusted = existing?.isTrusted ?: member.isTrusted,
                    lastSeenAt = System.currentTimeMillis()
                )
            )
        }
        groupDao.upsertMembers(
            members.map {
                GroupMemberEntity(
                    groupId = groupId,
                    deviceId = it.id,
                    lastStatus = TransferStatus.PENDING.name
                )
            }
        )
    }

    override suspend fun updateMemberStatus(groupId: String, deviceId: String, status: TransferStatus) {
        groupDao.updateMemberStatus(groupId, deviceId, status.name, System.currentTimeMillis())
    }
}
