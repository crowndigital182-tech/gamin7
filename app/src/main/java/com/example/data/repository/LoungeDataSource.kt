package com.example.data.repository

import com.example.core.model.BarItem
import com.example.core.model.ConsolePlatform
import com.example.core.model.GamingStation
import com.example.core.model.SessionRecord
import com.example.core.model.VenueProfile
import kotlinx.coroutines.flow.Flow

/**
 * Shared contract implemented by both [LocalLoungeRepository] (direct on-device storage requiring
 * zero login screen) and [LoungeRepository] (optional Google-authenticated Firestore cloud sync).
 */
interface LoungeDataSource {
    fun observeProfile(userId: String): Flow<VenueProfile?>
    fun observeStations(userId: String): Flow<List<GamingStation>>
    fun observeBarItems(userId: String): Flow<List<BarItem>>
    fun observeSessions(userId: String): Flow<List<SessionRecord>>

    suspend fun ensureVenueProfile(userId: String): Result<Unit>

    suspend fun updateVenueProfile(
        userId: String,
        venueName: String,
        language: String,
        ps5Rate: Long,
        ps4Rate: Long,
        xboxRate: Long,
        roundingStepDa: Long,
        autoPowerPlug: Boolean,
        desktopBridgeUrl: String
    ): Result<Unit>

    suspend fun updateLanguage(userId: String, language: String): Result<Unit>

    suspend fun addStation(
        userId: String,
        name: String,
        label: String,
        platform: ConsolePlatform,
        hourlyRateDa: Long,
        ipAddress: String,
        macAddress: String,
        xboxLiveId: String,
        psnCredential: String,
        psnAccountId: String = "",
        rpKey: String = "",
        powerOnUrl: String,
        powerOffUrl: String,
        streamUrl: String,
        sortOrder: Long
    ): Result<String>

    suspend fun updateStationConfig(
        userId: String,
        stationId: String,
        name: String,
        label: String,
        platform: ConsolePlatform,
        hourlyRateDa: Long,
        ipAddress: String,
        macAddress: String,
        xboxLiveId: String,
        psnCredential: String,
        psnAccountId: String = "",
        rpKey: String = "",
        powerOnUrl: String,
        powerOffUrl: String,
        streamUrl: String
    ): Result<Unit>

    suspend fun saveStationPairingKeys(
        userId: String,
        stationId: String,
        psnAccountId: String,
        psnCredential: String,
        rpKey: String,
        macAddress: String
    ): Result<Unit>

    suspend fun saveStationXboxLiveId(
        userId: String,
        stationId: String,
        xboxLiveId: String
    ): Result<Unit>

    suspend fun deleteStation(userId: String, stationId: String): Result<Unit>

    suspend fun startSession(
        userId: String,
        stationId: String,
        gameName: String,
        customerName: String,
        startEpochMs: Long
    ): Result<Unit>

    suspend fun pauseSession(
        userId: String,
        stationId: String,
        pauseEpochMs: Long
    ): Result<Unit>

    suspend fun resumeSession(
        userId: String,
        station: GamingStation,
        nowEpochMs: Long
    ): Result<Unit>

    suspend fun transferSession(
        userId: String,
        fromStation: GamingStation,
        toStationId: String
    ): Result<Unit>

    suspend fun addBarOrderToStation(
        userId: String,
        station: GamingStation,
        item: BarItem,
        quantityToAdd: Long
    ): Result<Unit>

    suspend fun finishSessionAndRecord(
        userId: String,
        station: GamingStation,
        durationMinutes: Long,
        playCostDa: Long,
        barCostDa: Long
    ): Result<Unit>

    suspend fun addBarItem(
        userId: String,
        nameAr: String,
        nameFr: String,
        category: String,
        priceDa: Long,
        stockQuantity: Long
    ): Result<Unit>

    suspend fun updateBarStock(userId: String, itemId: String, newQuantity: Long): Result<Unit>

    suspend fun deleteBarItem(userId: String, itemId: String): Result<Unit>

    suspend fun deleteSessionRecord(userId: String, sessionId: String): Result<Unit>
}
