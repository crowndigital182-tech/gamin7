package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.ArabicStrings
import com.example.core.i18n.FrenchStrings
import com.example.core.model.BarItem
import com.example.core.model.ConsolePlatform
import com.example.core.model.GamingStation
import com.example.core.model.SessionRecord
import com.example.core.model.StationStatus
import com.example.core.model.VenueProfile
import com.example.data.repository.LoungeDataSource
import com.example.hardware.ChiakiNativeBridge
import com.example.hardware.ChiakiVideoCodec
import com.example.hardware.ConsoleHardwareController
import com.example.hardware.ConsoleLiveTelemetry
import com.example.hardware.ConsolePowerState
import com.example.hardware.ConsoleQuickMacro
import com.example.hardware.DiscoveredConsole
import com.example.hardware.HardwareCommandResult
import com.example.hardware.LanDiagnosticEntry
import com.example.hardware.NativeStreamState
import com.example.hardware.PairingKeyVault
import com.example.hardware.PingStatus
import com.example.hardware.PsnAccountIdCodec
import com.example.hardware.PsnAuthClient
import com.example.hardware.StationStreamSessionState
import com.example.hardware.StoredPairingCredentials
import com.example.hardware.StoredXboxAuth
import com.example.hardware.XboxHomeConsole
import com.example.hardware.XboxStationStreamState
import com.example.hardware.XboxWebRtcEngine
import com.example.hardware.XboxXHomeClient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class StationFilter {
    ALL, AVAILABLE, ACTIVE, PAUSED
}

data class BannerToast(
    val message: String,
    val isError: Boolean = false
)

class LoungeViewModel(
    private val repository: LoungeDataSource,
    val hardwareController: ConsoleHardwareController,
    private val pairingKeyVault: PairingKeyVault,
    val currentUserId: String
) : ViewModel() {

    // Live 1-second clock for real-time hour/minute/second play timers & DA fees
    private val _nowEpochMs = MutableStateFlow(System.currentTimeMillis())
    val nowEpochMs: StateFlow<Long> = _nowEpochMs.asStateFlow()

    // Filter & layout UI state
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow(StationFilter.ALL)
    val selectedFilter: StateFlow<StationFilter> = _selectedFilter.asStateFlow()

    private val _compactGridMode = MutableStateFlow(false)
    val compactGridMode: StateFlow<Boolean> = _compactGridMode.asStateFlow()

    // LAN auto-discovery & live ping statuses
    private val _scanningLan = MutableStateFlow(false)
    val scanningLan: StateFlow<Boolean> = _scanningLan.asStateFlow()

    private val _discoveredConsoles = MutableStateFlow<List<DiscoveredConsole>>(emptyList())
    val discoveredConsoles: StateFlow<List<DiscoveredConsole>> = _discoveredConsoles.asStateFlow()

    private val _hasScannedLan = MutableStateFlow(false)
    val hasScannedLan: StateFlow<Boolean> = _hasScannedLan.asStateFlow()

    private val _pingStatuses = MutableStateFlow<Map<String, PingStatus>>(emptyMap())
    val pingStatuses: StateFlow<Map<String, PingStatus>> = _pingStatuses.asStateFlow()

    private val _hardwareFeedback = MutableStateFlow<String?>(null)
    val hardwareFeedback: StateFlow<String?> = _hardwareFeedback.asStateFlow()

    private val _lanDiagnostics = MutableStateFlow<List<LanDiagnosticEntry>>(emptyList())
    val lanDiagnostics: StateFlow<List<LanDiagnosticEntry>> = _lanDiagnostics.asStateFlow()

    val nativeSessionStates: StateFlow<Map<String, StationStreamSessionState>> =
        ChiakiNativeBridge.stationStates

    private val xboxClient = XboxXHomeClient()

    val xboxSessionStates: StateFlow<Map<String, XboxStationStreamState>> =
        XboxWebRtcEngine.stationStates

    private val _isXboxSignedIn = MutableStateFlow(pairingKeyVault.loadXboxAuth() != null)
    val isXboxSignedIn: StateFlow<Boolean> = _isXboxSignedIn.asStateFlow()

    private val _xboxAuthInProgress = MutableStateFlow(false)
    val xboxAuthInProgress: StateFlow<Boolean> = _xboxAuthInProgress.asStateFlow()

    private val _xboxAuthError = MutableStateFlow<String?>(null)
    val xboxAuthError: StateFlow<String?> = _xboxAuthError.asStateFlow()

    private val _xboxHomeConsoles = MutableStateFlow<List<XboxHomeConsole>>(emptyList())
    val xboxHomeConsoles: StateFlow<List<XboxHomeConsole>> = _xboxHomeConsoles.asStateFlow()

    private val _consoleTelemetry = MutableStateFlow<Map<String, ConsoleLiveTelemetry>>(emptyMap())
    val consoleTelemetry: StateFlow<Map<String, ConsoleLiveTelemetry>> = _consoleTelemetry.asStateFlow()

    private val psnAuthClient = PsnAuthClient()

    private val _pairingInProgress = MutableStateFlow(false)
    val pairingInProgress: StateFlow<Boolean> = _pairingInProgress.asStateFlow()

    private val _psnLookupInProgress = MutableStateFlow(false)
    val psnLookupInProgress: StateFlow<Boolean> = _psnLookupInProgress.asStateFlow()

    private val _pairingError = MutableStateFlow<String?>(null)
    val pairingError: StateFlow<String?> = _pairingError.asStateFlow()

    // Bottom emerald toast banner (matches screenshot)
    private val _toast = MutableStateFlow<BannerToast?>(null)
    val toast: StateFlow<BannerToast?> = _toast.asStateFlow()

    // Firestore streams with mandatory two-tier Flow error unwrapping
    val profileState: StateFlow<UiState<VenueProfile>> = repository.observeProfile(currentUserId)
        .map<VenueProfile?, UiState<VenueProfile>> { profile ->
            UiState.Success(profile ?: VenueProfile(userId = currentUserId))
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Error observing profile", root)
            emit(UiState.Error(root.message ?: "Failed to load venue profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val stationsState: StateFlow<UiState<List<GamingStation>>> = repository.observeStations(currentUserId)
        .map<List<GamingStation>, UiState<List<GamingStation>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Error observing stations", root)
            emit(UiState.Error(root.message ?: "Failed to load gaming stations"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val barItemsState: StateFlow<UiState<List<BarItem>>> = repository.observeBarItems(currentUserId)
        .map<List<BarItem>, UiState<List<BarItem>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Error observing bar items", root)
            emit(UiState.Error(root.message ?: "Failed to load stock"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val sessionsState: StateFlow<UiState<List<SessionRecord>>> = repository.observeSessions(currentUserId)
        .map<List<SessionRecord>, UiState<List<SessionRecord>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Error observing sessions", root)
            emit(UiState.Error(root.message ?: "Failed to load reports"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    init {
        // Bootstrap venue profile document if first sign-in
        viewModelScope.launch {
            repository.ensureVenueProfile(currentUserId)
        }
        // Start 1-second real-time ticker
        viewModelScope.launch {
            while (true) {
                _nowEpochMs.value = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    private fun currentStrings() =
        if (currentProfile().language == "fr") FrenchStrings else ArabicStrings

    fun currentProfile(): VenueProfile =
        (profileState.value as? UiState.Success)?.data ?: VenueProfile(userId = currentUserId)

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setFilter(filter: StationFilter) {
        _selectedFilter.value = filter
    }

    fun toggleCompactGridMode() {
        _compactGridMode.value = !_compactGridMode.value
    }

    fun dismissToast() {
        _toast.value = null
    }

    fun showToast(message: String, isError: Boolean = false) {
        _toast.value = BannerToast(message, isError)
        viewModelScope.launch {
            delay(3600L)
            if (_toast.value?.message == message) {
                _toast.value = null
            }
        }
    }

    fun toggleLanguage() {
        val nextLang = if (currentProfile().language == "fr") AppLanguage.ARABIC.code else AppLanguage.FRENCH.code
        viewModelScope.launch {
            repository.updateLanguage(currentUserId, nextLang)
                .onFailure { showToast(it.localizedMessage ?: "Error", isError = true) }
        }
    }

    fun saveVenueProfile(
        venueName: String,
        language: String,
        ps5Rate: Long,
        ps4Rate: Long,
        xboxRate: Long,
        roundingStepDa: Long,
        autoPowerPlug: Boolean,
        desktopBridgeUrl: String
    ) {
        viewModelScope.launch {
            repository.updateVenueProfile(
                userId = currentUserId,
                venueName = venueName,
                language = language,
                ps5Rate = ps5Rate,
                ps4Rate = ps4Rate,
                xboxRate = xboxRate,
                roundingStepDa = roundingStepDa,
                autoPowerPlug = autoPowerPlug,
                desktopBridgeUrl = desktopBridgeUrl
            ).onSuccess {
                val strings = if (language == "fr") FrenchStrings else ArabicStrings
                showToast(strings.save)
            }.onFailure {
                showToast(it.localizedMessage ?: "Failed to save settings", isError = true)
            }
        }
    }

    private fun appendDiagnostics(entries: List<LanDiagnosticEntry>) {
        if (entries.isEmpty()) return
        _lanDiagnostics.update { current ->
            (entries + current).take(40)
        }
    }

    private fun nowTimeLabel(): String =
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())

    // --- LAN Discovery & Hardware Control ---

    fun scanLanForConsoles() {
        if (_scanningLan.value) return
        viewModelScope.launch {
            _scanningLan.value = true
            val (found, logs) = hardwareController.scanLanConsoles()
            _discoveredConsoles.value = found
            appendDiagnostics(logs)
            _hasScannedLan.value = true
            _scanningLan.value = false
        }
    }

    fun pingStation(station: GamingStation) {
        if (station.ipAddress.isBlank()) return
        viewModelScope.launch {
            val status = hardwareController.pingConsole(station.ipAddress)
            _pingStatuses.update { it + (station.id to status) }
            val msg = if (status.reachable) {
                "${station.name}: ${status.latencyMs}ms"
            } else {
                "${station.name}: ${currentStrings().offlineLabel}"
            }
            _hardwareFeedback.value = msg
            appendDiagnostics(
                listOf(
                    LanDiagnosticEntry(
                        timestamp = nowTimeLabel(),
                        protocol = "PING ${station.ipAddress}",
                        ok = status.reachable,
                        detail = if (status.reachable) "${station.name} reachable in ${status.latencyMs}ms" else "${station.name} unreachable"
                    )
                )
            )
            // Also refresh live DDP power state & running-app-name telemetry
            refreshStationTelemetry(station)
        }
    }

    fun refreshStationTelemetry(station: GamingStation) {
        if (station.ipAddress.isBlank()) return
        viewModelScope.launch {
            val telemetry = hardwareController.queryConsoleTelemetry(station)
            _consoleTelemetry.update { it + (station.id to telemetry) }
            if (telemetry.powerState == ConsolePowerState.AWAKE && telemetry.runningAppName.isNotBlank()) {
                appendDiagnostics(
                    listOf(
                        LanDiagnosticEntry(
                            timestamp = nowTimeLabel(),
                            protocol = "${station.platform} DDP",
                            ok = true,
                            detail = "${station.name} AWAKE · ${telemetry.runningAppName}"
                        )
                    )
                )
            }
        }
    }

    private fun stationWithVaultCredentials(station: GamingStation): GamingStation {
        val creds = loadStoredPairingCredentials(station) ?: return station
        return station.copy(
            psnAccountId = station.psnAccountId.ifBlank { creds.psnAccountIdBase64 },
            psnCredential = station.psnCredential.ifBlank { creds.registKeyHex },
            rpKey = station.rpKey.ifBlank { creds.rpKeyHex },
            macAddress = station.macAddress.ifBlank { creds.consoleMac }
        )
    }

    fun powerOnStation(station: GamingStation) {
        viewModelScope.launch {
            val enriched = stationWithVaultCredentials(station)
            val isPs = enriched.platformEnum == ConsolePlatform.PS5 || enriched.platformEnum == ConsolePlatform.PS4
            if (isPs &&
                enriched.psnCredential.isBlank() &&
                enriched.macAddress.isBlank() &&
                enriched.powerOnUrl.isBlank()
            ) {
                val msg = currentStrings().pairRequiredForPowerError
                _hardwareFeedback.value = "${station.name}: $msg"
                appendDiagnostics(
                    listOf(
                        LanDiagnosticEntry(
                            timestamp = nowTimeLabel(),
                            protocol = "POWER ON (${station.platform})",
                            ok = false,
                            detail = "${station.name} → $msg"
                        )
                    )
                )
                showToast("${station.name} • $msg", isError = true)
                return@launch
            }
            val res: HardwareCommandResult = hardwareController.powerOnStation(enriched)
            _hardwareFeedback.value = "${station.name}: ${res.detail}"
            appendDiagnostics(
                listOf(
                    LanDiagnosticEntry(
                        timestamp = nowTimeLabel(),
                        protocol = "POWER ON (${station.platform})",
                        ok = res.ok,
                        detail = "${station.name} → ${res.detail}"
                    )
                )
            )
            showToast("${station.name} • ${res.detail}", isError = !res.ok)
            if (res.ok) {
                delay(2000L)
                refreshStationTelemetry(enriched)
            }
        }
    }

    fun powerOffStation(station: GamingStation) {
        val bridgeUrl = currentProfile().desktopBridgeUrl
        viewModelScope.launch {
            val strings = currentStrings()
            val enriched = stationWithVaultCredentials(station)
            val isPs = enriched.platformEnum == ConsolePlatform.PS5 || enriched.platformEnum == ConsolePlatform.PS4

            // 1) PlayStation: send real Rest Mode via libchiaki (active stream OR brief temporary session)
            if (isPs) {
                val creds = loadStoredPairingCredentials(enriched)
                if (ChiakiNativeBridge.isStationStreaming(enriched.id)) {
                    val standbyOk = ChiakiNativeBridge.sendConsoleStandby(enriched.id)
                    if (enriched.powerOffUrl.isNotBlank()) {
                        hardwareController.triggerSmartPlug(enriched.powerOffUrl)
                    }
                    val detail = if (standbyOk) {
                        if (strings.isArabic) "تم إرسال أمر وضع السكون (Rest Mode) بنجاح ✓" else "Mode Repos (Rest Mode) envoyé ✓"
                    } else {
                        if (strings.isArabic) "تعذر إرسال وضع السكون — تأكد من استقرار البث" else "Échec de l'envoi du Mode Repos"
                    }
                    _hardwareFeedback.value = "${station.name}: $detail"
                    appendDiagnostics(
                        listOf(
                            LanDiagnosticEntry(
                                timestamp = nowTimeLabel(),
                                protocol = "REST MODE (${station.platform})",
                                ok = standbyOk,
                                detail = "${station.name} → $detail"
                            )
                        )
                    )
                    showToast("${station.name} • $detail", isError = !standbyOk)
                    if (standbyOk) {
                        delay(1800L)
                        refreshStationTelemetry(enriched)
                    }
                    return@launch
                } else if (ChiakiNativeBridge.isNativeLibraryLoaded &&
                    creds != null &&
                    creds.isComplete() &&
                    enriched.ipAddress.isNotBlank()
                ) {
                    _hardwareFeedback.value = "${station.name}: ${strings.sendingRestModeStatus}"
                    val started = ChiakiNativeBridge.startNativeSession(
                        stationId = enriched.id,
                        hostIp = enriched.ipAddress,
                        platform = enriched.platformEnum,
                        registKeyHex = creds.registKeyHex,
                        rpKeyHex = creds.rpKeyHex,
                        codec = ChiakiVideoCodec.H264
                    )
                    var standbyOk = false
                    var failureReason = ""
                    if (started) {
                        val deadline = System.currentTimeMillis() + 7_000L
                        while (System.currentTimeMillis() < deadline) {
                            val st = ChiakiNativeBridge.getStationState(enriched.id)
                            if (st.state == NativeStreamState.STREAMING) {
                                standbyOk = ChiakiNativeBridge.sendConsoleStandby(enriched.id)
                                delay(600L)
                                break
                            }
                            if (st.state == NativeStreamState.ERROR || st.state == NativeStreamState.DISCONNECTED) {
                                failureReason = st.lastError.orEmpty()
                                break
                            }
                            delay(200L)
                        }
                        ChiakiNativeBridge.stopNativeSession(enriched.id)
                    } else {
                        failureReason = ChiakiNativeBridge.getStationState(enriched.id).lastError.orEmpty()
                    }
                    if (enriched.powerOffUrl.isNotBlank()) {
                        hardwareController.triggerSmartPlug(enriched.powerOffUrl)
                    }
                    val detail = if (standbyOk) {
                        if (strings.isArabic) "تم إدخال ${station.platform} في وضع السكون (Rest Mode) ✓" else "${station.platform} mise en Mode Repos ✓"
                    } else {
                        val suffix = if (failureReason.isNotBlank()) " ($failureReason)" else ""
                        if (strings.isArabic) {
                            "تعذر الاتصال بـ ${station.platform} لوضع السكون — تأكد أن الكونسول شغال والـ Remote Play مفعّل$suffix"
                        } else {
                            "Impossible d'activer le Mode Repos sur ${station.platform}$suffix"
                        }
                    }
                    _hardwareFeedback.value = "${station.name}: $detail"
                    appendDiagnostics(
                        listOf(
                            LanDiagnosticEntry(
                                timestamp = nowTimeLabel(),
                                protocol = "REST MODE (${station.platform})",
                                ok = standbyOk,
                                detail = "${station.name} → $detail"
                            )
                        )
                    )
                    showToast("${station.name} • $detail", isError = !standbyOk)
                    if (standbyOk) {
                        delay(1800L)
                        refreshStationTelemetry(enriched)
                    }
                    return@launch
                } else if (enriched.powerOffUrl.isBlank() && bridgeUrl.isBlank()) {
                    val msg = strings.pairRequiredForPowerError
                    _hardwareFeedback.value = "${station.name}: $msg"
                    appendDiagnostics(
                        listOf(
                            LanDiagnosticEntry(
                                timestamp = nowTimeLabel(),
                                protocol = "POWER OFF (${station.platform})",
                                ok = false,
                                detail = "${station.name} → $msg"
                            )
                        )
                    )
                    showToast("${station.name} • $msg", isError = true)
                    return@launch
                }
            }

            // 2) Xbox: send real Sleep via active WebRTC stream if streaming
            if (enriched.platformEnum == ConsolePlatform.XBOX &&
                XboxWebRtcEngine.isStationStreaming(enriched.id)
            ) {
                val sleepOk = XboxWebRtcEngine.executeQuickMacro(xboxClient, enriched.id, ConsoleQuickMacro.SLEEP_CONSOLE)
                if (enriched.powerOffUrl.isNotBlank()) {
                    hardwareController.triggerSmartPlug(enriched.powerOffUrl)
                }
                val detail = if (sleepOk) {
                    if (strings.isArabic) "تم إرسال أمر وضع النوم إلى Xbox ✓" else "Mise en veille Xbox envoyée ✓"
                } else {
                    if (strings.isArabic) "تعذر إرسال أمر النوم إلى Xbox" else "Échec de la mise en veille Xbox"
                }
                _hardwareFeedback.value = "${station.name}: $detail"
                appendDiagnostics(
                    listOf(
                        LanDiagnosticEntry(
                            timestamp = nowTimeLabel(),
                            protocol = "SLEEP (XBOX)",
                            ok = sleepOk,
                            detail = "${station.name} → $detail"
                        )
                    )
                )
                showToast("${station.name} • $detail", isError = !sleepOk)
                return@launch
            }

            // 3) Fallback: TV Smart Plug OFF URL or Desktop LAN Bridge
            val res: HardwareCommandResult = hardwareController.powerOffStation(enriched, bridgeUrl)
            val displayDetail = if (!res.ok && enriched.platformEnum == ConsolePlatform.XBOX && enriched.powerOffUrl.isBlank()) {
                if (strings.isArabic) {
                    "ابدأ بث Xbox المباشر لإرسال وضع النوم، أو أضف رابط قابس التلفاز الذكي."
                } else {
                    "Démarrez le flux Xbox WebRTC pour la mise en veille, ou configurez une prise TV."
                }
            } else {
                res.detail
            }
            _hardwareFeedback.value = "${station.name}: $displayDetail"
            appendDiagnostics(
                listOf(
                    LanDiagnosticEntry(
                        timestamp = nowTimeLabel(),
                        protocol = "POWER OFF (${station.platform})",
                        ok = res.ok,
                        detail = "${station.name} → $displayDetail"
                    )
                )
            )
            showToast("${station.name} • $displayDetail", isError = !res.ok)
        }
    }

    fun triggerSmartPlugPower(station: GamingStation, turnOn: Boolean) {
        val url = if (turnOn) station.powerOnUrl else station.powerOffUrl
        viewModelScope.launch {
            val res: HardwareCommandResult = hardwareController.triggerSmartPlug(url)
            _hardwareFeedback.value = "${station.name}: ${res.detail}"
            appendDiagnostics(
                listOf(
                    LanDiagnosticEntry(
                        timestamp = nowTimeLabel(),
                        protocol = if (turnOn) "TV PLUG ON" else "TV PLUG OFF",
                        ok = res.ok,
                        detail = "${station.name} → ${res.detail}"
                    )
                )
            )
            showToast("${station.name} • ${res.detail}", isError = !res.ok)
        }
    }

    fun wakeConsole(station: GamingStation) {
        viewModelScope.launch {
            val enriched = stationWithVaultCredentials(station)
            val isPs = enriched.platformEnum == ConsolePlatform.PS5 || enriched.platformEnum == ConsolePlatform.PS4
            if (isPs && enriched.psnCredential.isBlank() && enriched.macAddress.isBlank()) {
                val msg = currentStrings().pairRequiredForPowerError
                _hardwareFeedback.value = "${station.name}: $msg"
                appendDiagnostics(
                    listOf(
                        LanDiagnosticEntry(
                            timestamp = nowTimeLabel(),
                            protocol = "WAKE ${station.platform}",
                            ok = false,
                            detail = "${station.name} → $msg"
                        )
                    )
                )
                showToast("${station.name} • $msg", isError = true)
                return@launch
            }
            val res = hardwareController.wakeConsole(enriched)
            _hardwareFeedback.value = "${station.name}: ${res.detail}"
            appendDiagnostics(
                listOf(
                    LanDiagnosticEntry(
                        timestamp = nowTimeLabel(),
                        protocol = "WAKE ${station.platform}",
                        ok = res.ok,
                        detail = "${station.name} → ${res.detail}"
                    )
                )
            )
            showToast("${station.name} • ${res.detail}", isError = !res.ok)
            if (res.ok) {
                delay(2000L)
                refreshStationTelemetry(enriched)
            }
        }
    }

    fun clearPairingError() {
        _pairingError.value = null
    }

    fun fetchPsnAccountIdFromAuthCode(
        authCode: String,
        onResolved: (accountIdBase64: String, onlineId: String) -> Unit
    ) {
        if (_psnLookupInProgress.value) return
        viewModelScope.launch {
            _psnLookupInProgress.value = true
            _pairingError.value = null
            psnAuthClient.exchangeAuthCodeForAccountId(authCode)
                .onSuccess { info ->
                    appendDiagnostics(
                        listOf(
                            LanDiagnosticEntry(
                                timestamp = nowTimeLabel(),
                                protocol = "PSN OAUTH",
                                ok = true,
                                detail = "Resolved PSN Account ID (${info.onlineId.ifBlank { info.numericAccountId }})"
                            )
                        )
                    )
                    onResolved(info.accountIdBase64, info.onlineId)
                }
                .onFailure { err ->
                    val msg = err.localizedMessage ?: "Failed to fetch PSN Account ID from Sony"
                    _pairingError.value = msg
                    appendDiagnostics(
                        listOf(
                            LanDiagnosticEntry(
                                timestamp = nowTimeLabel(),
                                protocol = "PSN OAUTH",
                                ok = false,
                                detail = msg
                            )
                        )
                    )
                }
            _psnLookupInProgress.value = false
        }
    }

    fun loadStoredPairingCredentials(station: GamingStation): StoredPairingCredentials? {
        val vaultCreds = pairingKeyVault.load(station.id)
        if (vaultCreds != null && vaultCreds.isComplete()) return vaultCreds
        if (station.hasPlayStationPairingKeys()) {
            val synced = StoredPairingCredentials(
                stationId = station.id,
                psnAccountIdBase64 = station.psnAccountId,
                registKeyHex = station.psnCredential,
                rpKeyHex = station.rpKey,
                consoleMac = station.macAddress
            )
            pairingKeyVault.save(synced)
            return synced
        }
        return null
    }

    fun registerPlayStationWithPin(
        station: GamingStation,
        psnAccountIdBase64: String,
        pin8Digits: String,
        onFinished: (Boolean) -> Unit
    ) {
        if (_pairingInProgress.value) return
        val normalizedAccountId = PsnAccountIdCodec.normalizeToBase64(psnAccountIdBase64)
        if (normalizedAccountId == null) {
            val errMsg = "Invalid PSN Account ID (use PlayStation Login button or 8-byte Base64)"
            _pairingError.value = errMsg
            _hardwareFeedback.value = "${station.name}: $errMsg"
            onFinished(false)
            return
        }
        viewModelScope.launch {
            _pairingInProgress.value = true
            _pairingError.value = null
            val reg = ChiakiNativeBridge.registerConsole(
                hostIp = station.ipAddress,
                platform = station.platformEnum,
                psnAccountIdBase64 = normalizedAccountId,
                pin8Digits = pin8Digits
            )
            if (reg.ok) {
                // Save encrypted locally in AndroidKeyStore vault first
                pairingKeyVault.save(
                    StoredPairingCredentials(
                        stationId = station.id,
                        psnAccountIdBase64 = normalizedAccountId,
                        registKeyHex = reg.registKeyHex,
                        rpKeyHex = reg.rpKeyHex,
                        consoleMac = reg.consoleMac.ifBlank { station.macAddress },
                        hostName = reg.hostName
                    )
                )
                repository.saveStationPairingKeys(
                    userId = currentUserId,
                    stationId = station.id,
                    psnAccountId = normalizedAccountId,
                    psnCredential = reg.registKeyHex,
                    rpKey = reg.rpKeyHex,
                    macAddress = reg.consoleMac.ifBlank { station.macAddress }
                ).onSuccess {
                    val okMsg = "${station.name} • ${currentStrings().pairedStatusBadge}"
                    _hardwareFeedback.value = okMsg
                    appendDiagnostics(
                        listOf(
                            LanDiagnosticEntry(
                                timestamp = nowTimeLabel(),
                                protocol = "RP REGIST (${station.platform})",
                                ok = true,
                                detail = "${station.name} paired (${reg.hostName.ifBlank { station.ipAddress }})"
                            )
                        )
                    )
                    showToast(okMsg)
                    onFinished(true)
                }.onFailure { err ->
                    val msg = err.localizedMessage ?: "Failed to save pairing keys"
                    _pairingError.value = msg
                    _hardwareFeedback.value = "${station.name}: $msg"
                    showToast(msg, isError = true)
                    onFinished(false)
                }
            } else {
                _pairingError.value = reg.errorMessage
                _hardwareFeedback.value = "${station.name}: ${reg.errorMessage}"
                appendDiagnostics(
                    listOf(
                        LanDiagnosticEntry(
                            timestamp = nowTimeLabel(),
                            protocol = "RP REGIST (${station.platform})",
                            ok = false,
                            detail = "${station.name} → ${reg.errorMessage}"
                        )
                    )
                )
                showToast(reg.errorMessage, isError = true)
                onFinished(false)
            }
            _pairingInProgress.value = false
        }
    }

    fun saveManualPairingKeys(
        station: GamingStation,
        psnAccountId: String,
        psnCredential: String,
        rpKey: String,
        onFinished: (Boolean) -> Unit
    ) {
        val normalizedAccountId = PsnAccountIdCodec.normalizeToBase64(psnAccountId) ?: psnAccountId.trim()
        viewModelScope.launch {
            if (psnCredential.isNotBlank() && rpKey.isNotBlank()) {
                pairingKeyVault.save(
                    StoredPairingCredentials(
                        stationId = station.id,
                        psnAccountIdBase64 = normalizedAccountId,
                        registKeyHex = psnCredential.trim(),
                        rpKeyHex = rpKey.trim(),
                        consoleMac = station.macAddress
                    )
                )
            }
            repository.saveStationPairingKeys(
                userId = currentUserId,
                stationId = station.id,
                psnAccountId = normalizedAccountId,
                psnCredential = psnCredential,
                rpKey = rpKey,
                macAddress = station.macAddress
            ).onSuccess {
                _pairingError.value = null
                _hardwareFeedback.value = "${station.name} • ${currentStrings().pairedStatusBadge}"
                showToast("${station.name} ✓")
                onFinished(true)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to save pairing keys"
                _pairingError.value = msg
                showToast(msg, isError = true)
                onFinished(false)
            }
        }
    }

    fun startNativeChiakiStream(
        station: GamingStation,
        codec: ChiakiVideoCodec = ChiakiVideoCodec.H264
    ) {
        if (!ChiakiNativeBridge.isNativeLibraryLoaded) return
        val creds = loadStoredPairingCredentials(station)
        if (station.ipAddress.isBlank() || creds == null || !creds.isComplete()) {
            val msg = currentStrings().pairRequiredForPowerError
            _hardwareFeedback.value = "${station.name}: $msg"
            showToast("${station.name} • ${currentStrings().unpairedStatusBadge}", isError = true)
            return
        }
        viewModelScope.launch {
            val started = ChiakiNativeBridge.startNativeSession(
                stationId = station.id,
                hostIp = station.ipAddress,
                platform = station.platformEnum,
                registKeyHex = creds.registKeyHex,
                rpKeyHex = creds.rpKeyHex,
                codec = codec
            )
            if (started) {
                _hardwareFeedback.value = "${station.name}: Chiaki ${codec.code} (${station.ipAddress})"
                appendDiagnostics(
                    listOf(
                        LanDiagnosticEntry(
                            timestamp = nowTimeLabel(),
                            protocol = "CHIAKI ${codec.code}",
                            ok = true,
                            detail = "${station.name} @ ${station.ipAddress} streaming (video+audio)"
                        )
                    )
                )
            } else {
                val reason = ChiakiNativeBridge.getStationState(station.id).lastError
                    ?: ChiakiNativeBridge.lastError.value
                    ?: "Stream failed to connect"
                _hardwareFeedback.value = "${station.name}: $reason"
                appendDiagnostics(
                    listOf(
                        LanDiagnosticEntry(
                            timestamp = nowTimeLabel(),
                            protocol = "CHIAKI ${codec.code}",
                            ok = false,
                            detail = "${station.name} → $reason"
                        )
                    )
                )
                showToast(reason, isError = true)
            }
        }
    }

    fun toggleNativeAudioMute(stationId: String) {
        val currentMuted = ChiakiNativeBridge.getStationState(stationId).isMuted
        ChiakiNativeBridge.setAudioMuted(stationId, !currentMuted)
    }

    fun stopNativeChiakiStream(stationId: String) {
        ChiakiNativeBridge.stopNativeSession(stationId)
    }

    fun sendNativeConsoleStandby(station: GamingStation) {
        if (!ChiakiNativeBridge.isNativeLibraryLoaded) return
        if (!ChiakiNativeBridge.isStationStreaming(station.id)) {
            powerOffStation(station)
            return
        }
        viewModelScope.launch {
            val ok = ChiakiNativeBridge.sendConsoleStandby(station.id)
            val msg = if (ok) {
                "${station.name} • Rest Mode ✓"
            } else {
                "${station.name} • Standby failed"
            }
            _hardwareFeedback.value = msg
            appendDiagnostics(
                listOf(
                    LanDiagnosticEntry(
                        timestamp = nowTimeLabel(),
                        protocol = "STANDBY (${station.platform})",
                        ok = ok,
                        detail = if (ok) "${station.name} → Rest Mode sent" else "${station.name} → Standby failed"
                    )
                )
            )
            showToast(msg, isError = !ok)
        }
    }

    // --- Xbox OAuth2 & xHome WebRTC Streaming ---

    private suspend fun obtainValidXboxGsToken(): Result<String> {
        val stored = pairingKeyVault.loadXboxAuth()
            ?: return Result.failure(IllegalStateException("Sign in with Microsoft account first"))
        if (stored.hasValidGsToken()) {
            return Result.success(stored.xHomeGsToken)
        }
        if (!stored.canAutoRefresh()) {
            return Result.failure(IllegalStateException("Xbox session expired; please sign in again"))
        }
        val refreshed = xboxClient.authenticateWithRefreshToken(stored.refreshToken)
            .getOrElse { return Result.failure(it) }
        pairingKeyVault.saveXboxAuth(refreshed)
        _isXboxSignedIn.value = true
        return Result.success(refreshed.xHomeGsToken)
    }

    fun completeXboxOAuthSignIn(authCode: String) {
        if (_xboxAuthInProgress.value) return
        viewModelScope.launch {
            _xboxAuthInProgress.value = true
            _xboxAuthError.value = null
            xboxClient.authenticateWithAuthCode(authCode)
                .onSuccess { auth: StoredXboxAuth ->
                    pairingKeyVault.saveXboxAuth(auth)
                    _isXboxSignedIn.value = true
                    appendDiagnostics(
                        listOf(
                            LanDiagnosticEntry(
                                timestamp = nowTimeLabel(),
                                protocol = "XBOX OAUTH2",
                                ok = true,
                                detail = "Microsoft OAuth → XBL → XSTS → xHome linked & encrypted"
                            )
                        )
                    )
                    xboxClient.fetchHomeConsoles(auth.xHomeGsToken)
                        .onSuccess { consoles -> _xboxHomeConsoles.value = consoles }
                        .onFailure { err -> _xboxAuthError.value = err.localizedMessage }
                    showToast(currentStrings().xboxAccountLinkedBadge)
                }
                .onFailure { err ->
                    val msg = err.localizedMessage ?: "Microsoft OAuth exchange failed"
                    _xboxAuthError.value = msg
                    appendDiagnostics(
                        listOf(
                            LanDiagnosticEntry(
                                timestamp = nowTimeLabel(),
                                protocol = "XBOX OAUTH2",
                                ok = false,
                                detail = msg
                            )
                        )
                    )
                    showToast(msg, isError = true)
                }
            _xboxAuthInProgress.value = false
        }
    }

    fun refreshXboxHomeConsoles() {
        if (_xboxAuthInProgress.value) return
        viewModelScope.launch {
            _xboxAuthInProgress.value = true
            _xboxAuthError.value = null
            val tokenRes = obtainValidXboxGsToken()
            tokenRes.onSuccess { gsToken ->
                xboxClient.fetchHomeConsoles(gsToken)
                    .onSuccess { consoles ->
                        _xboxHomeConsoles.value = consoles
                        appendDiagnostics(
                            listOf(
                                LanDiagnosticEntry(
                                    timestamp = nowTimeLabel(),
                                    protocol = "XBOX xHOME",
                                    ok = true,
                                    detail = "Found ${consoles.size} Xbox Home console(s)"
                                )
                            )
                        )
                    }
                    .onFailure { err ->
                        _xboxAuthError.value = err.localizedMessage ?: "Failed to load Xbox consoles"
                    }
            }.onFailure { err ->
                _xboxAuthError.value = err.localizedMessage
            }
            _xboxAuthInProgress.value = false
        }
    }

    fun linkXboxConsoleToStation(
        station: GamingStation,
        console: XboxHomeConsole,
        onFinished: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            repository.saveStationXboxLiveId(currentUserId, station.id, console.serverId)
                .onSuccess {
                    appendDiagnostics(
                        listOf(
                            LanDiagnosticEntry(
                                timestamp = nowTimeLabel(),
                                protocol = "XBOX LINK",
                                ok = true,
                                detail = "${station.name} → ${console.deviceName} (${console.serverId})"
                            )
                        )
                    )
                    showToast("${station.name} • ${console.deviceName} ✓")
                    onFinished(true)
                }
                .onFailure { err ->
                    showToast(err.localizedMessage ?: "Failed to link Xbox console", isError = true)
                    onFinished(false)
                }
        }
    }

    fun signOutXboxAccount() {
        XboxWebRtcEngine.stopAllSessions(xboxClient)
        pairingKeyVault.removeXboxAuth()
        _isXboxSignedIn.value = false
        _xboxHomeConsoles.value = emptyList()
        _xboxAuthError.value = null
        showToast(currentStrings().xboxSignOutMicrosoft)
    }

    fun startXboxStream(station: GamingStation) {
        if (station.xboxLiveId.isBlank()) {
            showToast(currentStrings().xboxConnectAccountAction, isError = true)
            return
        }
        viewModelScope.launch {
            val tokenRes = obtainValidXboxGsToken()
            val gsToken = tokenRes.getOrElse { err ->
                val msg = err.localizedMessage ?: currentStrings().xboxAccountUnlinkedBadge
                showToast(msg, isError = true)
                return@launch
            }
            val started = XboxWebRtcEngine.startSession(
                context = hardwareController.applicationContext,
                client = xboxClient,
                stationId = station.id,
                gsToken = gsToken,
                serverId = station.xboxLiveId
            )
            appendDiagnostics(
                listOf(
                    LanDiagnosticEntry(
                        timestamp = nowTimeLabel(),
                        protocol = "XBOX WebRTC",
                        ok = started,
                        detail = if (started) {
                            "${station.name} xHome WebRTC stream connected (${station.xboxLiveId})"
                        } else {
                            XboxWebRtcEngine.getStationState(station.id).lastError ?: "xHome WebRTC failed"
                        }
                    )
                )
            )
            if (!started) {
                val err = XboxWebRtcEngine.getStationState(station.id).lastError
                    ?: "Unable to start Xbox WebRTC stream"
                showToast(err, isError = true)
            }
        }
    }

    fun stopXboxStream(stationId: String) {
        XboxWebRtcEngine.stopSession(xboxClient, stationId)
    }

    fun toggleXboxAudioMute(stationId: String) {
        val currentMuted = XboxWebRtcEngine.getStationState(stationId).isMuted
        XboxWebRtcEngine.setAudioMuted(stationId, !currentMuted)
    }

    fun executeConsoleQuickMacro(station: GamingStation, macro: ConsoleQuickMacro) {
        // Sleep macro can work even before opening video stream by auto-connecting for Rest Mode
        if (macro == ConsoleQuickMacro.SLEEP_CONSOLE) {
            val streaming = when (station.platformEnum) {
                ConsolePlatform.XBOX -> XboxWebRtcEngine.isStationStreaming(station.id)
                ConsolePlatform.PS5, ConsolePlatform.PS4 -> ChiakiNativeBridge.isStationStreaming(station.id)
            }
            if (!streaming) {
                powerOffStation(station)
                return
            }
        }
        viewModelScope.launch {
            val ok = when (station.platformEnum) {
                ConsolePlatform.XBOX -> XboxWebRtcEngine.executeQuickMacro(xboxClient, station.id, macro)
                ConsolePlatform.PS5, ConsolePlatform.PS4 -> ChiakiNativeBridge.executeQuickMacro(station.id, macro)
            }
            val strings = currentStrings()
            val detail = if (ok) {
                strings.quickMacroSentToast
            } else if ((station.platformEnum == ConsolePlatform.PS5 || station.platformEnum == ConsolePlatform.PS4) &&
                loadStoredPairingCredentials(station) == null
            ) {
                strings.pairRequiredForPowerError
            } else {
                if (strings.isArabic) "اضغط «بدء بث الشاشة» أولاً لإرسال أوامر اليد" else "Démarrez d'abord le flux en direct"
            }
            _hardwareFeedback.value = "${station.name}: $detail"
            appendDiagnostics(
                listOf(
                    LanDiagnosticEntry(
                        timestamp = nowTimeLabel(),
                        protocol = "MACRO ${macro.name}",
                        ok = ok,
                        detail = "${station.name} → $detail"
                    )
                )
            )
            showToast("${station.name} • $detail", isError = !ok)
        }
    }

    override fun onCleared() {
        super.onCleared()
        ChiakiNativeBridge.stopAllSessions()
        XboxWebRtcEngine.stopAllSessions(xboxClient)
    }

    // --- Station CRUD ---

    fun addStation(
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
    ) {
        val currentCount = (stationsState.value as? UiState.Success)?.data?.size?.toLong() ?: 0L
        viewModelScope.launch {
            repository.addStation(
                userId = currentUserId,
                name = name,
                label = label,
                platform = platform,
                hourlyRateDa = hourlyRateDa,
                ipAddress = ipAddress,
                macAddress = macAddress,
                xboxLiveId = xboxLiveId,
                psnCredential = psnCredential,
                psnAccountId = psnAccountId,
                rpKey = rpKey,
                powerOnUrl = powerOnUrl,
                powerOffUrl = powerOffUrl,
                streamUrl = streamUrl,
                sortOrder = currentCount
            ).onSuccess {
                showToast("$name ✓")
            }.onFailure {
                showToast(it.localizedMessage ?: "Failed to add station", isError = true)
            }
        }
    }

    fun updateStationConfig(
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
    ) {
        viewModelScope.launch {
            repository.updateStationConfig(
                userId = currentUserId,
                stationId = stationId,
                name = name,
                label = label,
                platform = platform,
                hourlyRateDa = hourlyRateDa,
                ipAddress = ipAddress,
                macAddress = macAddress,
                xboxLiveId = xboxLiveId,
                psnCredential = psnCredential,
                psnAccountId = psnAccountId,
                rpKey = rpKey,
                powerOnUrl = powerOnUrl,
                powerOffUrl = powerOffUrl,
                streamUrl = streamUrl
            ).onSuccess {
                showToast("$name ✓")
            }.onFailure {
                showToast(it.localizedMessage ?: "Failed to update station", isError = true)
            }
        }
    }

    fun deleteStation(station: GamingStation) {
        stopNativeChiakiStream(station.id)
        stopXboxStream(station.id)
        pairingKeyVault.remove(station.id)
        viewModelScope.launch {
            repository.deleteStation(currentUserId, station.id)
                .onSuccess { showToast("${station.name} ✕") }
                .onFailure { showToast(it.localizedMessage ?: "Delete failed", isError = true) }
        }
    }

    // --- Session Lifecycle ---

    fun startSession(
        station: GamingStation,
        gameName: String,
        customerName: String,
        triggerPower: Boolean
    ) {
        val strings = currentStrings()
        val finalCustomer = customerName.trim().ifBlank { strings.walkInCustomer }
        val finalGame = gameName.trim().ifBlank { "Free Play" }
        val now = System.currentTimeMillis()
        val bridgeUrl = currentProfile().desktopBridgeUrl

        viewModelScope.launch {
            repository.startSession(
                userId = currentUserId,
                stationId = station.id,
                gameName = finalGame,
                customerName = finalCustomer,
                startEpochMs = now
            ).onSuccess {
                showToast(strings.sessionStartedToast(station.name))
                if (triggerPower) {
                    if (station.powerOnUrl.isNotBlank()) {
                        launch { hardwareController.triggerSmartPlug(station.powerOnUrl) }
                    }
                    if (station.ipAddress.isNotBlank() || station.macAddress.isNotBlank()) {
                        launch { hardwareController.wakeConsole(station) }
                    }
                }
                if (bridgeUrl.isNotBlank()) {
                    launch {
                        hardwareController.notifyDesktopBridge(
                            bridgeUrl = bridgeUrl,
                            event = "SESSION_START",
                            station = station.copy(
                                status = StationStatus.ACTIVE.code,
                                currentGame = finalGame,
                                customerName = finalCustomer
                            )
                        )
                    }
                }
            }.onFailure {
                showToast(it.localizedMessage ?: "Failed to start session", isError = true)
            }
        }
    }

    fun togglePauseSession(station: GamingStation) {
        val strings = currentStrings()
        val now = System.currentTimeMillis()
        val bridgeUrl = currentProfile().desktopBridgeUrl

        viewModelScope.launch {
            if (station.statusEnum == StationStatus.ACTIVE) {
                repository.pauseSession(currentUserId, station.id, now)
                    .onSuccess {
                        showToast(strings.sessionPausedToast(station.name))
                        if (bridgeUrl.isNotBlank()) {
                            launch {
                                hardwareController.notifyDesktopBridge(bridgeUrl, "SESSION_PAUSE", station)
                            }
                        }
                    }
                    .onFailure { showToast(it.localizedMessage ?: "Pause failed", isError = true) }
            } else if (station.statusEnum == StationStatus.PAUSED) {
                repository.resumeSession(currentUserId, station, now)
                    .onSuccess {
                        showToast(strings.sessionResumedToast(station.name))
                        if (bridgeUrl.isNotBlank()) {
                            launch {
                                hardwareController.notifyDesktopBridge(bridgeUrl, "SESSION_RESUME", station)
                            }
                        }
                    }
                    .onFailure { showToast(it.localizedMessage ?: "Resume failed", isError = true) }
            }
        }
    }

    fun transferSession(fromStation: GamingStation, toStation: GamingStation) {
        val strings = currentStrings()
        viewModelScope.launch {
            repository.transferSession(currentUserId, fromStation, toStation.id)
                .onSuccess {
                    showToast(strings.sessionTransferredToast(fromStation.name, toStation.name))
                }
                .onFailure { showToast(it.localizedMessage ?: "Transfer failed", isError = true) }
        }
    }

    fun addBarOrder(station: GamingStation, item: BarItem, quantity: Long) {
        viewModelScope.launch {
            repository.addBarOrderToStation(currentUserId, station, item, quantity)
                .onSuccess {
                    val label = item.localizedName(currentStrings().isArabic)
                    showToast("+$quantity $label → ${station.name}")
                }
                .onFailure { showToast(it.localizedMessage ?: "Order failed", isError = true) }
        }
    }

    fun finishSession(
        station: GamingStation,
        triggerPowerOff: Boolean
    ) {
        val strings = currentStrings()
        val profile = currentProfile()
        val now = System.currentTimeMillis()
        val durationMin = station.calculateDurationMinutes(now)
        val playCost = station.calculatePlayCostDa(now, profile.roundingStepDa)
        val barCost = station.barTotalDa
        val total = playCost + barCost

        viewModelScope.launch {
            repository.finishSessionAndRecord(
                userId = currentUserId,
                station = station,
                durationMinutes = durationMin,
                playCostDa = playCost,
                barCostDa = barCost
            ).onSuccess {
                showToast(strings.sessionEndedToast(station.name, total))
                if (triggerPowerOff && station.powerOffUrl.isNotBlank()) {
                    launch { hardwareController.triggerSmartPlug(station.powerOffUrl) }
                }
                if (profile.desktopBridgeUrl.isNotBlank()) {
                    launch {
                        hardwareController.notifyDesktopBridge(
                            profile.desktopBridgeUrl,
                            "SESSION_STOP",
                            station
                        )
                    }
                }
            }.onFailure {
                showToast(it.localizedMessage ?: "Checkout failed", isError = true)
            }
        }
    }

    // --- Stock CRUD ---

    fun addBarItem(
        nameAr: String,
        nameFr: String,
        category: String,
        priceDa: Long,
        stockQuantity: Long
    ) {
        viewModelScope.launch {
            repository.addBarItem(currentUserId, nameAr, nameFr, category, priceDa, stockQuantity)
                .onSuccess { showToast("${if (currentStrings().isArabic) nameAr else nameFr} ✓") }
                .onFailure { showToast(it.localizedMessage ?: "Failed to add item", isError = true) }
        }
    }

    fun adjustBarStock(item: BarItem, delta: Long) {
        val next = (item.stockQuantity + delta).coerceAtLeast(0L)
        viewModelScope.launch {
            repository.updateBarStock(currentUserId, item.id, next)
                .onFailure { showToast(it.localizedMessage ?: "Stock update failed", isError = true) }
        }
    }

    fun deleteBarItem(item: BarItem) {
        viewModelScope.launch {
            repository.deleteBarItem(currentUserId, item.id)
                .onFailure { showToast(it.localizedMessage ?: "Delete failed", isError = true) }
        }
    }

    fun deleteSessionRecord(record: SessionRecord) {
        viewModelScope.launch {
            repository.deleteSessionRecord(currentUserId, record.id)
                .onFailure { showToast(it.localizedMessage ?: "Delete failed", isError = true) }
        }
    }

    /**
     * Generates a portable JSON integration manifest so Windows/Linux/macOS desktop companions
     * or an existing app codebase can seamlessly merge with the exact same Firestore collections.
     */
    fun buildCrossPlatformConfigJson(databaseId: String): String {
        val profile = currentProfile()
        return JSONObject().apply {
            put("app", "Crown Gaming Control")
            put("schemaVersion", 1)
            put("supportedClients", org.json.JSONArray(listOf("Android", "Windows", "Linux", "macOS")))
            put("firestoreDatabaseId", databaseId)
            put("ownerUid", currentUserId)
            put("venueName", profile.venueName)
            put("desktopBridgeUrl", profile.desktopBridgeUrl)
            put("collections", JSONObject().apply {
                put("profile", "users/$currentUserId")
                put("stations", "users/$currentUserId/stations")
                put("barItems", "users/$currentUserId/barItems")
                put("sessions", "users/$currentUserId/sessions")
            })
        }.toString(2)
    }

    companion object {
        private const val TAG = "LoungeVM"
    }
}
