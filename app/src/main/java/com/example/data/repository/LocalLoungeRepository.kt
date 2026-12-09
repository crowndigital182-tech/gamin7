package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.core.model.BarItem
import com.example.core.model.ConsolePlatform
import com.example.core.model.GamingStation
import com.example.core.model.SessionBarOrder
import com.example.core.model.SessionRecord
import com.example.core.model.StationStatus
import com.example.core.model.VenueProfile
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Date
import java.util.UUID

/**
 * Atomic on-device persistence for Crown Gaming Lounge.
 * Allows immediate direct access to all gaming stations, timers, bar stock, reports,
 * PS4/PS5 Chiaki native streaming, and Xbox WebRTC streaming without requiring a login wall.
 */
class LocalLoungeRepository(
    context: Context
) : LoungeDataSource {

    private val storeFile = File(context.applicationContext.filesDir, STORE_FILE_NAME)
    private val lock = Any()

    private val _profile = MutableStateFlow(VenueProfile(id = LOCAL_USER_ID, userId = LOCAL_USER_ID))
    private val _stations = MutableStateFlow<List<GamingStation>>(emptyList())
    private val _barItems = MutableStateFlow<List<BarItem>>(emptyList())
    private val _sessions = MutableStateFlow<List<SessionRecord>>(emptyList())

    init {
        loadFromDisk()
    }

    override fun observeProfile(userId: String): Flow<VenueProfile?> = _profile.asStateFlow()
    override fun observeStations(userId: String): Flow<List<GamingStation>> = _stations.asStateFlow()
    override fun observeBarItems(userId: String): Flow<List<BarItem>> = _barItems.asStateFlow()
    override fun observeSessions(userId: String): Flow<List<SessionRecord>> = _sessions.asStateFlow()

    override suspend fun ensureVenueProfile(userId: String): Result<Unit> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (!storeFile.exists()) {
                _profile.value = _profile.value.copy(id = userId, userId = userId)
                persistLocked()
            }
        }
        Result.success(Unit)
    }

    override suspend fun updateVenueProfile(
        userId: String,
        venueName: String,
        language: String,
        ps5Rate: Long,
        ps4Rate: Long,
        xboxRate: Long,
        roundingStepDa: Long,
        autoPowerPlug: Boolean,
        desktopBridgeUrl: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val cleanName = venueName.trim().ifBlank { "Crown Gaming Lounge" }.take(80)
            val cleanLang = if (language == "fr") "fr" else "ar"
            val cleanStep = if (roundingStepDa in listOf(1L, 5L, 10L, 50L)) roundingStepDa else 5L
            _profile.value = _profile.value.copy(
                id = userId,
                userId = userId,
                venueName = cleanName,
                language = cleanLang,
                ps5HourlyRateDa = ps5Rate.coerceIn(0L, 100_000L),
                ps4HourlyRateDa = ps4Rate.coerceIn(0L, 100_000L),
                xboxHourlyRateDa = xboxRate.coerceIn(0L, 100_000L),
                roundingStepDa = cleanStep,
                autoPowerPlug = autoPowerPlug,
                desktopBridgeUrl = desktopBridgeUrl.trim().take(300),
                updatedAt = Timestamp(Date())
            )
            persistLocked()
        }
        Result.success(Unit)
    }

    override suspend fun updateLanguage(userId: String, language: String): Result<Unit> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val cleanLang = if (language == "fr") "fr" else "ar"
            _profile.value = _profile.value.copy(
                language = cleanLang,
                updatedAt = Timestamp(Date())
            )
            persistLocked()
        }
        Result.success(Unit)
    }

    override suspend fun addStation(
        userId: String,
        name: String,
        label: String,
        platform: ConsolePlatform,
        hourlyRateDa: Long,
        ipAddress: String,
        macAddress: String,
        xboxLiveId: String,
        psnCredential: String,
        psnAccountId: String,
        rpKey: String,
        powerOnUrl: String,
        powerOffUrl: String,
        streamUrl: String,
        sortOrder: Long
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanName = name.trim().take(40)
        if (cleanName.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Station name cannot be blank"))
        }
        val id = "st_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val now = Timestamp(Date())
        synchronized(lock) {
            val created = GamingStation(
                id = id,
                userId = userId,
                name = cleanName,
                label = label.trim().take(60),
                platform = platform.code,
                hourlyRateDa = hourlyRateDa.coerceIn(0L, 100_000L),
                status = StationStatus.AVAILABLE.code,
                ipAddress = ipAddress.trim().take(64),
                macAddress = macAddress.trim().take(32),
                xboxLiveId = xboxLiveId.trim().take(64),
                psnCredential = psnCredential.trim().take(128),
                psnAccountId = psnAccountId.trim().take(64),
                rpKey = rpKey.trim().take(64),
                powerOnUrl = powerOnUrl.trim().take(300),
                powerOffUrl = powerOffUrl.trim().take(300),
                streamUrl = streamUrl.trim().take(300),
                sortOrder = sortOrder.coerceIn(0L, 10_000L),
                createdAt = now,
                updatedAt = now
            )
            _stations.value = (_stations.value + created).sortedBy { it.sortOrder }
            persistLocked()
        }
        Result.success(id)
    }

    override suspend fun updateStationConfig(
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
        psnAccountId: String,
        rpKey: String,
        powerOnUrl: String,
        powerOffUrl: String,
        streamUrl: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanName = name.trim().take(40)
        if (stationId.isBlank() || cleanName.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Station ID and name cannot be blank"))
        }
        synchronized(lock) {
            _stations.value = _stations.value.map { st ->
                if (st.id != stationId) st else st.copy(
                    name = cleanName,
                    label = label.trim().take(60),
                    platform = platform.code,
                    hourlyRateDa = hourlyRateDa.coerceIn(0L, 100_000L),
                    ipAddress = ipAddress.trim().take(64),
                    macAddress = macAddress.trim().take(32),
                    xboxLiveId = xboxLiveId.trim().take(64),
                    psnCredential = psnCredential.trim().take(128),
                    psnAccountId = psnAccountId.trim().take(64),
                    rpKey = rpKey.trim().take(64),
                    powerOnUrl = powerOnUrl.trim().take(300),
                    powerOffUrl = powerOffUrl.trim().take(300),
                    streamUrl = streamUrl.trim().take(300),
                    updatedAt = Timestamp(Date())
                )
            }
            persistLocked()
        }
        Result.success(Unit)
    }

    override suspend fun saveStationPairingKeys(
        userId: String,
        stationId: String,
        psnAccountId: String,
        psnCredential: String,
        rpKey: String,
        macAddress: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _stations.value = _stations.value.map { st ->
                if (st.id != stationId) st else st.copy(
                    psnAccountId = psnAccountId.trim().take(64),
                    psnCredential = psnCredential.trim().take(128),
                    rpKey = rpKey.trim().take(64),
                    macAddress = if (macAddress.isNotBlank()) macAddress.trim().take(32) else st.macAddress,
                    updatedAt = Timestamp(Date())
                )
            }
            persistLocked()
        }
        Result.success(Unit)
    }

    override suspend fun saveStationXboxLiveId(
        userId: String,
        stationId: String,
        xboxLiveId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _stations.value = _stations.value.map { st ->
                if (st.id != stationId) st else st.copy(
                    xboxLiveId = xboxLiveId.trim().take(64),
                    updatedAt = Timestamp(Date())
                )
            }
            persistLocked()
        }
        Result.success(Unit)
    }

    override suspend fun deleteStation(userId: String, stationId: String): Result<Unit> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _stations.value = _stations.value.filterNot { it.id == stationId }
            persistLocked()
        }
        Result.success(Unit)
    }

    override suspend fun startSession(
        userId: String,
        stationId: String,
        gameName: String,
        customerName: String,
        startEpochMs: Long
    ): Result<Unit> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _stations.value = _stations.value.map { st ->
                if (st.id != stationId) st else st.copy(
                    status = StationStatus.ACTIVE.code,
                    currentGame = gameName.trim().take(80),
                    customerName = customerName.trim().take(80),
                    sessionStartEpochMs = startEpochMs.coerceAtLeast(1L),
                    pauseStartEpochMs = 0L,
                    accumulatedPausedMs = 0L,
                    barTotalDa = 0L,
                    barOrders = emptyList(),
                    updatedAt = Timestamp(Date())
                )
            }
            persistLocked()
        }
        Result.success(Unit)
    }

    override suspend fun pauseSession(
        userId: String,
        stationId: String,
        pauseEpochMs: Long
    ): Result<Unit> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _stations.value = _stations.value.map { st ->
                if (st.id != stationId) st else st.copy(
                    status = StationStatus.PAUSED.code,
                    pauseStartEpochMs = pauseEpochMs.coerceAtLeast(1L),
                    updatedAt = Timestamp(Date())
                )
            }
            persistLocked()
        }
        Result.success(Unit)
    }

    override suspend fun resumeSession(
        userId: String,
        station: GamingStation,
        nowEpochMs: Long
    ): Result<Unit> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val pausedDelta = if (station.pauseStartEpochMs > 0L) {
                (nowEpochMs - station.pauseStartEpochMs).coerceAtLeast(0L)
            } else 0L
            val newAccumulated = (station.accumulatedPausedMs + pausedDelta).coerceAtLeast(0L)
            _stations.value = _stations.value.map { st ->
                if (st.id != station.id) st else st.copy(
                    status = StationStatus.ACTIVE.code,
                    pauseStartEpochMs = 0L,
                    accumulatedPausedMs = newAccumulated,
                    updatedAt = Timestamp(Date())
                )
            }
            persistLocked()
        }
        Result.success(Unit)
    }

    override suspend fun transferSession(
        userId: String,
        fromStation: GamingStation,
        toStationId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val now = Timestamp(Date())
            _stations.value = _stations.value.map { st ->
                when (st.id) {
                    toStationId -> st.copy(
                        status = fromStation.status,
                        currentGame = fromStation.currentGame.take(80),
                        customerName = fromStation.customerName.take(80),
                        sessionStartEpochMs = fromStation.sessionStartEpochMs,
                        pauseStartEpochMs = fromStation.pauseStartEpochMs,
                        accumulatedPausedMs = fromStation.accumulatedPausedMs,
                        barTotalDa = fromStation.barTotalDa,
                        barOrders = fromStation.barOrders.take(30),
                        updatedAt = now
                    )
                    fromStation.id -> st.copy(
                        status = StationStatus.AVAILABLE.code,
                        currentGame = "",
                        customerName = "",
                        sessionStartEpochMs = 0L,
                        pauseStartEpochMs = 0L,
                        accumulatedPausedMs = 0L,
                        barTotalDa = 0L,
                        barOrders = emptyList(),
                        updatedAt = now
                    )
                    else -> st
                }
            }
            persistLocked()
        }
        Result.success(Unit)
    }

    override suspend fun addBarOrderToStation(
        userId: String,
        station: GamingStation,
        item: BarItem,
        quantityToAdd: Long
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (quantityToAdd <= 0L) {
            return@withContext Result.failure(IllegalArgumentException("Quantity must be positive"))
        }
        synchronized(lock) {
            val currentStation = _stations.value.firstOrNull { it.id == station.id } ?: station
            val existingOrders = currentStation.barOrders.toMutableList()
            val idx = existingOrders.indexOfFirst { it.itemId == item.id }
            if (idx >= 0) {
                val cur = existingOrders[idx]
                existingOrders[idx] = cur.copy(quantity = cur.quantity + quantityToAdd)
            } else if (existingOrders.size < 30) {
                existingOrders.add(
                    SessionBarOrder(
                        itemId = item.id,
                        nameAr = item.nameAr,
                        nameFr = item.nameFr,
                        unitPriceDa = item.priceDa,
                        quantity = quantityToAdd
                    )
                )
            }
            val newBarTotal = existingOrders.sumOf { it.unitPriceDa * it.quantity }.coerceAtMost(10_000_000L)
            val now = Timestamp(Date())

            _stations.value = _stations.value.map { st ->
                if (st.id != station.id) st else st.copy(
                    barTotalDa = newBarTotal,
                    barOrders = existingOrders,
                    updatedAt = now
                )
            }
            if (item.id.isNotBlank()) {
                _barItems.value = _barItems.value.map { bar ->
                    if (bar.id != item.id) bar else bar.copy(
                        stockQuantity = (bar.stockQuantity - quantityToAdd).coerceAtLeast(0L),
                        updatedAt = now
                    )
                }
            }
            persistLocked()
        }
        Result.success(Unit)
    }

    override suspend fun finishSessionAndRecord(
        userId: String,
        station: GamingStation,
        durationMinutes: Long,
        playCostDa: Long,
        barCostDa: Long
    ): Result<Unit> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val safePlay = playCostDa.coerceIn(0L, 10_000_000L)
            val safeBar = barCostDa.coerceIn(0L, 10_000_000L)
            val now = Timestamp(Date())
            val record = SessionRecord(
                id = "sess_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                userId = userId,
                stationId = station.id.ifBlank { "unknown" }.take(128),
                stationName = station.name.ifBlank { "POST" }.take(40),
                platform = station.platformEnum.code,
                gameName = station.currentGame.take(80),
                customerName = station.customerName.take(80),
                durationMinutes = durationMinutes.coerceIn(0L, 100_000L),
                playCostDa = safePlay,
                barCostDa = safeBar,
                totalCostDa = safePlay + safeBar,
                completedAt = now,
                createdAt = now
            )
            _sessions.value = (listOf(record) + _sessions.value).take(200)
            _stations.value = _stations.value.map { st ->
                if (st.id != station.id) st else st.copy(
                    status = StationStatus.AVAILABLE.code,
                    currentGame = "",
                    customerName = "",
                    sessionStartEpochMs = 0L,
                    pauseStartEpochMs = 0L,
                    accumulatedPausedMs = 0L,
                    barTotalDa = 0L,
                    barOrders = emptyList(),
                    updatedAt = now
                )
            }
            persistLocked()
        }
        Result.success(Unit)
    }

    override suspend fun addBarItem(
        userId: String,
        nameAr: String,
        nameFr: String,
        category: String,
        priceDa: Long,
        stockQuantity: Long
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanAr = nameAr.trim().ifBlank { nameFr.trim() }.take(60)
        val cleanFr = nameFr.trim().ifBlank { nameAr.trim() }.take(60)
        if (cleanAr.isBlank() || cleanFr.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Item name cannot be blank"))
        }
        val safeCategory = if (category in listOf("DRINK", "SNACK", "COFFEE")) category else "DRINK"
        val now = Timestamp(Date())
        synchronized(lock) {
            val item = BarItem(
                id = "bar_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                userId = userId,
                nameAr = cleanAr,
                nameFr = cleanFr,
                category = safeCategory,
                priceDa = priceDa.coerceIn(0L, 100_000L),
                stockQuantity = stockQuantity.coerceIn(0L, 100_000L),
                createdAt = now,
                updatedAt = now
            )
            _barItems.value = (_barItems.value + item).sortedBy { it.nameFr.lowercase() }
            persistLocked()
        }
        Result.success(Unit)
    }

    override suspend fun updateBarStock(userId: String, itemId: String, newQuantity: Long): Result<Unit> =
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                _barItems.value = _barItems.value.map { bar ->
                    if (bar.id != itemId) bar else bar.copy(
                        stockQuantity = newQuantity.coerceIn(0L, 100_000L),
                        updatedAt = Timestamp(Date())
                    )
                }
                persistLocked()
            }
            Result.success(Unit)
        }

    override suspend fun deleteBarItem(userId: String, itemId: String): Result<Unit> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _barItems.value = _barItems.value.filterNot { it.id == itemId }
            persistLocked()
        }
        Result.success(Unit)
    }

    override suspend fun deleteSessionRecord(userId: String, sessionId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                _sessions.value = _sessions.value.filterNot { it.id == sessionId }
                persistLocked()
            }
            Result.success(Unit)
        }

    // --- Atomic JSON Persistence ---

    private fun loadFromDisk() {
        synchronized(lock) {
            if (!storeFile.exists()) return
            try {
                val root = JSONObject(storeFile.readText(Charsets.UTF_8))
                root.optJSONObject("profile")?.let { p ->
                    _profile.value = VenueProfile(
                        id = p.optString("id", LOCAL_USER_ID),
                        userId = p.optString("userId", LOCAL_USER_ID),
                        venueName = p.optString("venueName", "Crown Gaming Lounge"),
                        language = p.optString("language", "ar"),
                        ps5HourlyRateDa = p.optLong("ps5HourlyRateDa", 300L),
                        ps4HourlyRateDa = p.optLong("ps4HourlyRateDa", 200L),
                        xboxHourlyRateDa = p.optLong("xboxHourlyRateDa", 250L),
                        roundingStepDa = p.optLong("roundingStepDa", 5L),
                        autoPowerPlug = p.optBoolean("autoPowerPlug", true),
                        desktopBridgeUrl = p.optString("desktopBridgeUrl", "")
                    )
                }

                val stArr = root.optJSONArray("stations") ?: JSONArray()
                val loadedStations = ArrayList<GamingStation>(stArr.length())
                for (i in 0 until stArr.length()) {
                    val o = stArr.optJSONObject(i) ?: continue
                    val ordersArr = o.optJSONArray("barOrders") ?: JSONArray()
                    val orders = ArrayList<SessionBarOrder>(ordersArr.length())
                    for (j in 0 until ordersArr.length()) {
                        val bo = ordersArr.optJSONObject(j) ?: continue
                        orders.add(
                            SessionBarOrder(
                                itemId = bo.optString("itemId"),
                                nameAr = bo.optString("nameAr"),
                                nameFr = bo.optString("nameFr"),
                                unitPriceDa = bo.optLong("unitPriceDa"),
                                quantity = bo.optLong("quantity", 1L)
                            )
                        )
                    }
                    loadedStations.add(
                        GamingStation(
                            id = o.optString("id"),
                            userId = o.optString("userId", LOCAL_USER_ID),
                            name = o.optString("name", "POST ${i + 1}"),
                            label = o.optString("label"),
                            platform = o.optString("platform", ConsolePlatform.PS5.code),
                            hourlyRateDa = o.optLong("hourlyRateDa", 300L),
                            status = o.optString("status", StationStatus.AVAILABLE.code),
                            currentGame = o.optString("currentGame"),
                            customerName = o.optString("customerName"),
                            sessionStartEpochMs = o.optLong("sessionStartEpochMs"),
                            pauseStartEpochMs = o.optLong("pauseStartEpochMs"),
                            accumulatedPausedMs = o.optLong("accumulatedPausedMs"),
                            barTotalDa = o.optLong("barTotalDa"),
                            barOrders = orders,
                            ipAddress = o.optString("ipAddress"),
                            macAddress = o.optString("macAddress"),
                            xboxLiveId = o.optString("xboxLiveId"),
                            psnCredential = o.optString("psnCredential"),
                            psnAccountId = o.optString("psnAccountId"),
                            rpKey = o.optString("rpKey"),
                            powerOnUrl = o.optString("powerOnUrl"),
                            powerOffUrl = o.optString("powerOffUrl"),
                            streamUrl = o.optString("streamUrl"),
                            sortOrder = o.optLong("sortOrder", i.toLong())
                        )
                    )
                }
                _stations.value = loadedStations.sortedBy { it.sortOrder }

                val barArr = root.optJSONArray("barItems") ?: JSONArray()
                val loadedBar = ArrayList<BarItem>(barArr.length())
                for (i in 0 until barArr.length()) {
                    val o = barArr.optJSONObject(i) ?: continue
                    loadedBar.add(
                        BarItem(
                            id = o.optString("id"),
                            userId = o.optString("userId", LOCAL_USER_ID),
                            nameAr = o.optString("nameAr"),
                            nameFr = o.optString("nameFr"),
                            category = o.optString("category", "DRINK"),
                            priceDa = o.optLong("priceDa"),
                            stockQuantity = o.optLong("stockQuantity")
                        )
                    )
                }
                _barItems.value = loadedBar.sortedBy { it.nameFr.lowercase() }

                val sessArr = root.optJSONArray("sessions") ?: JSONArray()
                val loadedSessions = ArrayList<SessionRecord>(sessArr.length())
                for (i in 0 until sessArr.length()) {
                    val o = sessArr.optJSONObject(i) ?: continue
                    val completedMs = o.optLong("completedAtEpochMs", 0L)
                    val ts = if (completedMs > 0L) Timestamp(Date(completedMs)) else null
                    loadedSessions.add(
                        SessionRecord(
                            id = o.optString("id"),
                            userId = o.optString("userId", LOCAL_USER_ID),
                            stationId = o.optString("stationId"),
                            stationName = o.optString("stationName"),
                            platform = o.optString("platform", ConsolePlatform.PS5.code),
                            gameName = o.optString("gameName"),
                            customerName = o.optString("customerName"),
                            durationMinutes = o.optLong("durationMinutes"),
                            playCostDa = o.optLong("playCostDa"),
                            barCostDa = o.optLong("barCostDa"),
                            totalCostDa = o.optLong("totalCostDa"),
                            completedAt = ts,
                            createdAt = ts
                        )
                    )
                }
                _sessions.value = loadedSessions
            } catch (e: Exception) {
                Log.w(TAG, "Failed to read local store; starting clean: ${e.message}")
            }
        }
    }

    private fun persistLocked() {
        try {
            val root = JSONObject()
            val p = _profile.value
            root.put(
                "profile",
                JSONObject().apply {
                    put("id", p.id)
                    put("userId", p.userId)
                    put("venueName", p.venueName)
                    put("language", p.language)
                    put("ps5HourlyRateDa", p.ps5HourlyRateDa)
                    put("ps4HourlyRateDa", p.ps4HourlyRateDa)
                    put("xboxHourlyRateDa", p.xboxHourlyRateDa)
                    put("roundingStepDa", p.roundingStepDa)
                    put("autoPowerPlug", p.autoPowerPlug)
                    put("desktopBridgeUrl", p.desktopBridgeUrl)
                }
            )

            val stArr = JSONArray()
            _stations.value.forEach { st ->
                val ordersArr = JSONArray()
                st.barOrders.forEach { bo ->
                    ordersArr.put(
                        JSONObject().apply {
                            put("itemId", bo.itemId)
                            put("nameAr", bo.nameAr)
                            put("nameFr", bo.nameFr)
                            put("unitPriceDa", bo.unitPriceDa)
                            put("quantity", bo.quantity)
                        }
                    )
                }
                stArr.put(
                    JSONObject().apply {
                        put("id", st.id)
                        put("userId", st.userId)
                        put("name", st.name)
                        put("label", st.label)
                        put("platform", st.platform)
                        put("hourlyRateDa", st.hourlyRateDa)
                        put("status", st.status)
                        put("currentGame", st.currentGame)
                        put("customerName", st.customerName)
                        put("sessionStartEpochMs", st.sessionStartEpochMs)
                        put("pauseStartEpochMs", st.pauseStartEpochMs)
                        put("accumulatedPausedMs", st.accumulatedPausedMs)
                        put("barTotalDa", st.barTotalDa)
                        put("barOrders", ordersArr)
                        put("ipAddress", st.ipAddress)
                        put("macAddress", st.macAddress)
                        put("xboxLiveId", st.xboxLiveId)
                        put("psnCredential", st.psnCredential)
                        put("psnAccountId", st.psnAccountId)
                        put("rpKey", st.rpKey)
                        put("powerOnUrl", st.powerOnUrl)
                        put("powerOffUrl", st.powerOffUrl)
                        put("streamUrl", st.streamUrl)
                        put("sortOrder", st.sortOrder)
                    }
                )
            }
            root.put("stations", stArr)

            val barArr = JSONArray()
            _barItems.value.forEach { bar ->
                barArr.put(
                    JSONObject().apply {
                        put("id", bar.id)
                        put("userId", bar.userId)
                        put("nameAr", bar.nameAr)
                        put("nameFr", bar.nameFr)
                        put("category", bar.category)
                        put("priceDa", bar.priceDa)
                        put("stockQuantity", bar.stockQuantity)
                    }
                )
            }
            root.put("barItems", barArr)

            val sessArr = JSONArray()
            _sessions.value.forEach { s ->
                sessArr.put(
                    JSONObject().apply {
                        put("id", s.id)
                        put("userId", s.userId)
                        put("stationId", s.stationId)
                        put("stationName", s.stationName)
                        put("platform", s.platform)
                        put("gameName", s.gameName)
                        put("customerName", s.customerName)
                        put("durationMinutes", s.durationMinutes)
                        put("playCostDa", s.playCostDa)
                        put("barCostDa", s.barCostDa)
                        put("totalCostDa", s.totalCostDa)
                        put("completedAtEpochMs", s.completedAt?.toDate()?.time ?: 0L)
                    }
                )
            }
            root.put("sessions", sessArr)

            val tmpFile = File(storeFile.parentFile, "$STORE_FILE_NAME.tmp")
            tmpFile.writeText(root.toString(), Charsets.UTF_8)
            if (!tmpFile.renameTo(storeFile)) {
                storeFile.writeText(root.toString(), Charsets.UTF_8)
                tmpFile.delete()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to persist local lounge store", e)
        }
    }

    companion object {
        private const val TAG = "LocalLoungeRepository"
        const val LOCAL_USER_ID = "local_device"
        private const val STORE_FILE_NAME = "crown_gaming_local_store.json"
    }
}
