package com.example.sharedrop

import android.content.Context
import com.example.sharedrop.connection.ConnectionOrchestrator
import com.example.sharedrop.connection.ConnectionSessionManager
import com.example.sharedrop.connection.DeviceDiscoveryManager
import com.example.sharedrop.connection.HotspotConnectionAdapter
import com.example.sharedrop.connection.LocalWifiConnectionAdapter
import com.example.sharedrop.connection.WiFiDirectConnectionAdapter
import com.example.sharedrop.core.SecurityUtils
import com.example.sharedrop.data.DataStoreSettingsRepository
import com.example.sharedrop.data.RoomDeviceRepository
import com.example.sharedrop.data.RoomGroupRepository
import com.example.sharedrop.data.RoomTransferRepository
import com.example.sharedrop.data.ShareDropDatabase
import com.example.sharedrop.filemanager.LocalFileRepository
import com.example.sharedrop.transfer.TransferEngine
import com.example.sharedrop.update.AppUpdateManager
import com.example.sharedrop.webshare.WebShareServer

/**
 * Clean constructor-injection dependency container for RimiWire Send.
 */
class ShareDropContainer(context: Context) {
    val appContext: Context = context.applicationContext

    private val devicePrefs = appContext.getSharedPreferences("sharedrop_identity", Context.MODE_PRIVATE)
    val ownDeviceId: String = devicePrefs.getString("device_id", null)
        ?: SecurityUtils.generateDeviceId().also {
            devicePrefs.edit().putString("device_id", it).apply()
        }

    val database = ShareDropDatabase.getInstance(appContext)
    val settingsRepository = DataStoreSettingsRepository(appContext)
    val transferRepository = RoomTransferRepository(database.transferDao())
    val deviceRepository = RoomDeviceRepository(database.deviceDao())
    val groupRepository = RoomGroupRepository(database.groupDao(), database.deviceDao())
    val fileRepository = LocalFileRepository(appContext)

    val localWifiAdapter = LocalWifiConnectionAdapter(appContext, ownDeviceId)
    val wifiDirectAdapter = WiFiDirectConnectionAdapter(appContext)
    val hotspotAdapter = HotspotConnectionAdapter(appContext)

    val connectionOrchestrator = ConnectionOrchestrator(
        localWifiAdapter = localWifiAdapter,
        wifiDirectAdapter = wifiDirectAdapter,
        hotspotAdapter = hotspotAdapter
    )
    val discoveryManager = DeviceDiscoveryManager(connectionOrchestrator)
    val sessionManager = ConnectionSessionManager(connectionOrchestrator)

    val transferEngine = TransferEngine(
        context = appContext,
        ownDeviceId = ownDeviceId,
        transferRepository = transferRepository,
        deviceRepository = deviceRepository,
        groupRepository = groupRepository
    )

    val webShareServer = WebShareServer(
        context = appContext,
        transferRepository = transferRepository
    )

    val appUpdateManager = AppUpdateManager()

    fun release() {
        webShareServer.stop()
        transferEngine.stopReceiverServer()
        connectionOrchestrator.release()
    }
}
