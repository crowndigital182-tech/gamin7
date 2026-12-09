package com.example.hardware

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

private class ActiveXboxWebRtcRecord(
    val stationId: String,
    val gsToken: String,
    val serverId: String,
    val sessionPath: String,
    val peerConnection: PeerConnection,
    val controlChannel: DataChannel?,
    val inputChannel: DataChannel?,
    val messageChannel: DataChannel?,
    val chatChannel: DataChannel?,
    val latestController: AtomicReference<XboxControllerState> = AtomicReference(XboxControllerState()),
    val inputSequence: AtomicInteger = AtomicInteger(1),
    @Volatile var remoteVideoTrack: VideoTrack? = null,
    @Volatile var remoteAudioTrack: AudioTrack? = null,
    @Volatile var attachedRenderer: SurfaceViewRenderer? = null,
    @Volatile var isMuted: Boolean = false,
    var heartbeatJob: Job? = null,
    var icePollJob: Job? = null
)

/**
 * Full in-app Xbox xHome WebRTC streaming engine powered by `io.getstream:stream-webrtc-android`.
 * Handles SDP Offer/Answer negotiation, ICE candidate exchange, live VideoTrack rendering on
 * `SurfaceViewRenderer`, AudioTrack mute control, and binary Xbox gamepad/macro commands over
 * WebRTC DataChannels (`input`, `control`, `message`).
 */
object XboxWebRtcEngine {
    private const val TAG = "XboxWebRtcEngine"

    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessions = ConcurrentHashMap<String, ActiveXboxWebRtcRecord>()
    private val pendingRenderers = ConcurrentHashMap<String, SurfaceViewRenderer>()

    private val _stationStates = MutableStateFlow<Map<String, XboxStationStreamState>>(emptyMap())
    val stationStates: StateFlow<Map<String, XboxStationStreamState>> = _stationStates.asStateFlow()

    @Volatile
    private var eglBase: EglBase? = null

    @Volatile
    private var peerConnectionFactory: PeerConnectionFactory? = null

    @Synchronized
    fun ensureInitialized(context: Context): Pair<EglBase, PeerConnectionFactory> {
        val existingEgl = eglBase
        val existingFactory = peerConnectionFactory
        if (existingEgl != null && existingFactory != null) {
            return existingEgl to existingFactory
        }

        val appCtx = context.applicationContext
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(appCtx)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
        )
        val createdEgl = EglBase.create()
        val videoDecoderFactory = DefaultVideoDecoderFactory(createdEgl.eglBaseContext)
        val videoEncoderFactory = DefaultVideoEncoderFactory(createdEgl.eglBaseContext, true, true)
        val createdFactory = PeerConnectionFactory.builder()
            .setVideoDecoderFactory(videoDecoderFactory)
            .setVideoEncoderFactory(videoEncoderFactory)
            .createPeerConnectionFactory()

        eglBase = createdEgl
        peerConnectionFactory = createdFactory
        return createdEgl to createdFactory
    }

    fun getEglContext(context: Context): EglBase.Context = ensureInitialized(context).first.eglBaseContext

    fun getStationState(stationId: String): XboxStationStreamState =
        _stationStates.value[stationId] ?: XboxStationStreamState(stationId = stationId)

    fun isStationStreaming(stationId: String): Boolean {
        val st = _stationStates.value[stationId]?.state
        return st == XboxStreamState.STREAMING ||
            st == XboxStreamState.CONNECTING ||
            st == XboxStreamState.AUTHENTICATING
    }

    suspend fun startSession(
        context: Context,
        client: XboxXHomeClient,
        stationId: String,
        gsToken: String,
        serverId: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (gsToken.isBlank() || serverId.isBlank()) {
            updateState(stationId) {
                it.copy(
                    state = XboxStreamState.ERROR,
                    lastError = "Xbox account sign-in and Server ID are required"
                )
            }
            return@withContext false
        }

        stopSession(client, stationId)

        updateState(stationId) {
            XboxStationStreamState(
                stationId = stationId,
                state = XboxStreamState.CONNECTING,
                serverId = serverId,
                statusDetail = "Initializing xHome session..."
            )
        }

        val startRes = client.startHomeSession(gsToken, serverId)
        if (!startRes.ok || startRes.sessionPath.isBlank()) {
            val err = startRes.detail.ifBlank { "Unable to start xHome session" }
            updateState(stationId) {
                it.copy(state = XboxStreamState.ERROR, lastError = err)
            }
            return@withContext false
        }

        val sessionPath = startRes.sessionPath
        updateState(stationId) {
            it.copy(sessionPath = sessionPath, statusDetail = "Waiting for Xbox console...")
        }

        // Poll /state until ReadyToConnect
        var ready = false
        var stateErr = "Timed out waiting for Xbox console to become ready"
        for (attempt in 0 until 25) {
            val polled = client.pollSessionState(gsToken, sessionPath)
            val st = polled.getOrNull()
            if (st != null) {
                updateState(stationId) { it.copy(statusDetail = "Xbox: ${st.state}") }
                when (st.state) {
                    "ReadyToConnect" -> {
                        ready = true
                        break
                    }
                    "Failed" -> {
                        stateErr = listOf(st.errorCode, st.errorMessage)
                            .filter { it.isNotBlank() }
                            .joinToString(": ")
                            .ifBlank { "Xbox session provisioning failed" }
                        break
                    }
                }
            } else {
                stateErr = polled.exceptionOrNull()?.localizedMessage ?: stateErr
            }
            delay(1000L)
        }

        if (!ready) {
            client.stopHomeSession(gsToken, sessionPath)
            updateState(stationId) {
                it.copy(state = XboxStreamState.ERROR, lastError = stateErr)
            }
            return@withContext false
        }

        try {
            val (_, factory) = ensureInitialized(context)
            val rtcConfig = PeerConnection.RTCConfiguration(
                listOf(
                    PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer()
                )
            ).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            }

            val recordRef = AtomicReference<ActiveXboxWebRtcRecord?>(null)
            val peerConnection = factory.createPeerConnection(
                rtcConfig,
                object : PeerConnection.Observer {
                    override fun onIceCandidate(candidate: IceCandidate) {
                        engineScope.launch {
                            client.submitIceCandidate(
                                gsToken = gsToken,
                                sessionPath = sessionPath,
                                candidate = XboxIceCandidateDto(
                                    candidate = candidate.sdp,
                                    sdpMid = candidate.sdpMid ?: "0",
                                    sdpMLineIndex = candidate.sdpMLineIndex
                                )
                            )
                        }
                    }

                    override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) {
                        if (state == PeerConnection.IceGatheringState.COMPLETE) {
                            engineScope.launch {
                                client.submitIceCandidate(gsToken, sessionPath, null)
                            }
                        }
                    }

                    override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState) {
                        when (newState) {
                            PeerConnection.IceConnectionState.CONNECTED,
                            PeerConnection.IceConnectionState.COMPLETED -> {
                                updateState(stationId) {
                                    it.copy(
                                        state = XboxStreamState.STREAMING,
                                        statusDetail = "Xbox xHome WebRTC Live",
                                        lastError = null
                                    )
                                }
                            }
                            PeerConnection.IceConnectionState.FAILED -> {
                                updateState(stationId) {
                                    it.copy(
                                        state = XboxStreamState.ERROR,
                                        lastError = "WebRTC ICE connection failed (check Wi-Fi/NAT)"
                                    )
                                }
                            }
                            PeerConnection.IceConnectionState.DISCONNECTED,
                            PeerConnection.IceConnectionState.CLOSED -> {
                                if (sessions.containsKey(stationId)) {
                                    updateState(stationId) {
                                        it.copy(
                                            state = XboxStreamState.DISCONNECTED,
                                            lastError = "Xbox stream disconnected"
                                        )
                                    }
                                }
                            }
                            else -> Unit
                        }
                    }

                    override fun onTrack(transceiver: RtpTransceiver?) {
                        val track = transceiver?.receiver?.track() ?: return
                        val rec = recordRef.get() ?: sessions[stationId] ?: return
                        when (track) {
                            is VideoTrack -> {
                                rec.remoteVideoTrack = track
                                track.setEnabled(true)
                                val renderer = rec.attachedRenderer ?: pendingRenderers[stationId]
                                if (renderer != null) {
                                    rec.attachedRenderer = renderer
                                    runCatching { track.addSink(renderer) }
                                }
                                updateState(stationId) {
                                    it.copy(
                                        state = XboxStreamState.STREAMING,
                                        videoTrackReady = true,
                                        lastError = null
                                    )
                                }
                            }
                            is AudioTrack -> {
                                rec.remoteAudioTrack = track
                                track.setEnabled(!rec.isMuted)
                            }
                        }
                    }

                    override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) = Unit
                    override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
                    override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
                    override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
                    override fun onAddStream(stream: MediaStream?) = Unit
                    override fun onRemoveStream(stream: MediaStream?) = Unit
                    override fun onDataChannel(channel: DataChannel?) = Unit
                    override fun onRenegotiationNeeded() = Unit
                }
            ) ?: run {
                client.stopHomeSession(gsToken, sessionPath)
                updateState(stationId) {
                    it.copy(state = XboxStreamState.ERROR, lastError = "PeerConnection creation failed")
                }
                return@withContext false
            }

            // Receive-only video + audio transceivers
            peerConnection.addTransceiver(
                MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
                RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY)
            )
            peerConnection.addTransceiver(
                MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO,
                RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY)
            )

            // Xbox xHome DataChannels: control, input, message, chat
            val controlChannel = peerConnection.createDataChannel("control", DataChannel.Init())
            val inputChannel = peerConnection.createDataChannel("input", DataChannel.Init().apply {
                ordered = false
                maxRetransmits = 0
            })
            val messageChannel = peerConnection.createDataChannel("message", DataChannel.Init())
            val chatChannel = peerConnection.createDataChannel("chat", DataChannel.Init())

            val record = ActiveXboxWebRtcRecord(
                stationId = stationId,
                gsToken = gsToken,
                serverId = serverId,
                sessionPath = sessionPath,
                peerConnection = peerConnection,
                controlChannel = controlChannel,
                inputChannel = inputChannel,
                messageChannel = messageChannel,
                chatChannel = chatChannel
            )
            recordRef.set(record)
            sessions[stationId] = record

            attachDataChannelObservers(record)

            // Create SDP Offer
            val offerConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            }
            val offerSdp = peerConnection.createOfferAwait(offerConstraints)
                ?: throw IllegalStateException("Failed to create WebRTC SDP Offer")

            if (!peerConnection.setLocalDescriptionAwait(offerSdp)) {
                throw IllegalStateException("Failed to apply local SDP Offer")
            }

            updateState(stationId) { it.copy(statusDetail = "Exchanging SDP with Xbox...") }
            client.submitSdpOffer(gsToken, sessionPath, offerSdp.description)
                .getOrElse { throw it }

            // Poll for remote SDP Answer
            var answer: XboxSdpAnswer? = null
            for (attempt in 0 until 20) {
                val polled = client.pollSdpAnswer(gsToken, sessionPath)
                answer = polled.getOrNull()
                if (answer != null && answer.sdp.isNotBlank()) break
                delay(600L)
            }
            if (answer == null || answer.sdp.isBlank()) {
                throw IllegalStateException("Xbox did not return an SDP answer in time")
            }

            val remoteDesc = SessionDescription(SessionDescription.Type.ANSWER, answer.sdp)
            if (!peerConnection.setRemoteDescriptionAwait(remoteDesc)) {
                throw IllegalStateException("Failed to apply Xbox remote SDP answer")
            }

            // Poll remote ICE candidates asynchronously
            record.icePollJob = engineScope.launch {
                val appliedCandidates = HashSet<String>()
                repeat(15) {
                    if (!isActive || sessions[stationId] !== record) return@launch
                    val candidates = client.pollIceCandidates(gsToken, sessionPath).getOrDefault(emptyList())
                    candidates.forEach { dto ->
                        if (appliedCandidates.add(dto.candidate)) {
                            peerConnection.addIceCandidate(
                                IceCandidate(dto.sdpMid, dto.sdpMLineIndex, dto.candidate)
                            )
                        }
                    }
                    if (appliedCandidates.isNotEmpty() && it >= 4) return@launch
                    delay(700L)
                }
            }

            // Periodic input heartbeat loop so controller input stays synchronized without drift
            record.heartbeatJob = engineScope.launch {
                while (isActive && sessions[stationId] === record) {
                    if (record.inputChannel?.state() == DataChannel.State.OPEN) {
                        sendBinaryGamepadPacket(record, record.latestController.get())
                    }
                    delay(120L)
                }
            }

            true
        } catch (e: Exception) {
            Log.w(TAG, "Xbox WebRTC startSession failed for $stationId: ${e.message}")
            stopSession(client, stationId)
            updateState(stationId) {
                it.copy(
                    state = XboxStreamState.ERROR,
                    lastError = e.localizedMessage ?: "Xbox WebRTC negotiation failed"
                )
            }
            false
        }
    }

    private fun attachDataChannelObservers(record: ActiveXboxWebRtcRecord) {
        record.controlChannel?.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) = Unit
            override fun onMessage(buffer: DataChannel.Buffer) = Unit
            override fun onStateChange() {
                val isOpen = record.controlChannel.state() == DataChannel.State.OPEN
                updateState(record.stationId) { it.copy(controlChannelOpen = isOpen) }
                if (isOpen) {
                    sendTextOnChannel(record.controlChannel, XboxInputPacketEncoder.encodeControlAuthRequest())
                    sendTextOnChannel(record.controlChannel, XboxInputPacketEncoder.encodeControlVideoKeyframeRequest())
                }
            }
        })

        record.messageChannel?.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) = Unit
            override fun onMessage(buffer: DataChannel.Buffer) = Unit
            override fun onStateChange() {
                if (record.messageChannel.state() == DataChannel.State.OPEN) {
                    sendTextOnChannel(record.messageChannel, XboxInputPacketEncoder.encodeMessageHandshake())
                }
            }
        })

        record.inputChannel?.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) = Unit
            override fun onMessage(buffer: DataChannel.Buffer) = Unit
            override fun onStateChange() {
                val isOpen = record.inputChannel.state() == DataChannel.State.OPEN
                updateState(record.stationId) { it.copy(inputChannelOpen = isOpen) }
                if (isOpen) {
                    val seq = record.inputSequence.getAndIncrement()
                    val meta = XboxInputPacketEncoder.encodeClientMetadata(
                        sequence = seq,
                        timestampMs = System.currentTimeMillis().toDouble()
                    )
                    record.inputChannel.send(DataChannel.Buffer(ByteBuffer.wrap(meta), true))
                }
            }
        })
    }

    private fun sendTextOnChannel(channel: DataChannel?, json: String) {
        if (channel == null || channel.state() != DataChannel.State.OPEN) return
        runCatching {
            val bytes = json.toByteArray(Charsets.UTF_8)
            channel.send(DataChannel.Buffer(ByteBuffer.wrap(bytes), false))
        }
    }

    private fun sendBinaryGamepadPacket(record: ActiveXboxWebRtcRecord, state: XboxControllerState) {
        val ch = record.inputChannel ?: return
        if (ch.state() != DataChannel.State.OPEN) return
        runCatching {
            val seq = record.inputSequence.getAndIncrement()
            val payload = XboxInputPacketEncoder.encodeGamepadReport(
                sequence = seq,
                timestampMs = System.currentTimeMillis().toDouble(),
                state = state
            )
            ch.send(DataChannel.Buffer(ByteBuffer.wrap(payload), true))
        }
    }

    fun attachRenderer(stationId: String, renderer: SurfaceViewRenderer?) {
        if (renderer == null) {
            pendingRenderers.remove(stationId)
            val rec = sessions[stationId] ?: return
            val prev = rec.attachedRenderer
            if (prev != null) {
                runCatching { rec.remoteVideoTrack?.removeSink(prev) }
                rec.attachedRenderer = null
            }
            return
        }
        pendingRenderers[stationId] = renderer
        val rec = sessions[stationId] ?: return
        val prev = rec.attachedRenderer
        if (prev != null && prev !== renderer) {
            runCatching { rec.remoteVideoTrack?.removeSink(prev) }
        }
        rec.attachedRenderer = renderer
        runCatching { rec.remoteVideoTrack?.addSink(renderer) }
    }

    fun sendControllerState(stationId: String, state: XboxControllerState) {
        val rec = sessions[stationId] ?: return
        val normalized = state.normalized()
        rec.latestController.set(normalized)
        sendBinaryGamepadPacket(rec, normalized)
    }

    fun setAudioMuted(stationId: String, muted: Boolean) {
        val rec = sessions[stationId]
        if (rec != null) {
            rec.isMuted = muted
            runCatching { rec.remoteAudioTrack?.setEnabled(!muted) }
        }
        updateState(stationId) { it.copy(isMuted = muted) }
    }

    /**
     * Executes controlled, real Xbox button macros over the open WebRTC `input` DataChannel.
     */
    suspend fun executeQuickMacro(
        client: XboxXHomeClient,
        stationId: String,
        macro: ConsoleQuickMacro
    ): Boolean = withContext(Dispatchers.IO) {
        val rec = sessions[stationId] ?: return@withContext false
        if (rec.inputChannel?.state() != DataChannel.State.OPEN) return@withContext false

        suspend fun pulse(buttonMask: Int, holdMs: Long = 140L, afterMs: Long = 260L) {
            sendControllerState(stationId, XboxControllerState(buttons = buttonMask))
            delay(holdMs)
            sendControllerState(stationId, XboxControllerState())
            delay(afterMs)
        }

        when (macro) {
            ConsoleQuickMacro.HOME_BUTTON, ConsoleQuickMacro.SWITCH_GAME -> {
                pulse(XboxButtons.NEXUS, holdMs = 150L, afterMs = 350L)
                pulse(XboxButtons.A, holdMs = 120L, afterMs = 180L)
            }
            ConsoleQuickMacro.CLOSE_CURRENT_GAME -> {
                // Opens Xbox Guide -> opens Menu on active game -> Quit
                pulse(XboxButtons.NEXUS, holdMs = 150L, afterMs = 600L)
                pulse(XboxButtons.MENU, holdMs = 140L, afterMs = 450L)
                pulse(XboxButtons.DPAD_DOWN, holdMs = 110L, afterMs = 200L)
                pulse(XboxButtons.DPAD_DOWN, holdMs = 110L, afterMs = 200L)
                pulse(XboxButtons.DPAD_DOWN, holdMs = 110L, afterMs = 220L)
                pulse(XboxButtons.A, holdMs = 140L, afterMs = 200L)
            }
            ConsoleQuickMacro.SLEEP_CONSOLE -> {
                // Hold Xbox Nexus button to open Power Menu -> Select Turn Off / Sleep
                pulse(XboxButtons.NEXUS, holdMs = 1200L, afterMs = 650L)
                pulse(XboxButtons.A, holdMs = 140L, afterMs = 400L)
                pulse(XboxButtons.A, holdMs = 140L, afterMs = 300L)
                stopSession(client, stationId)
            }
        }
        true
    }

    fun stopSession(client: XboxXHomeClient, stationId: String) {
        val rec = sessions.remove(stationId)
        pendingRenderers.remove(stationId)
        if (rec != null) {
            rec.heartbeatJob?.cancel()
            rec.icePollJob?.cancel()
            runCatching { sendBinaryGamepadPacket(rec, XboxControllerState()) }
            runCatching {
                rec.attachedRenderer?.let { rec.remoteVideoTrack?.removeSink(it) }
                rec.attachedRenderer = null
            }
            runCatching { rec.inputChannel?.close() }
            runCatching { rec.controlChannel?.close() }
            runCatching { rec.messageChannel?.close() }
            runCatching { rec.chatChannel?.close() }
            runCatching { rec.peerConnection.close() }
            runCatching { rec.peerConnection.dispose() }
            engineScope.launch {
                client.stopHomeSession(rec.gsToken, rec.sessionPath)
            }
        }
        updateState(stationId) {
            XboxStationStreamState(stationId = stationId, state = XboxStreamState.IDLE)
        }
    }

    fun stopAllSessions(client: XboxXHomeClient) {
        sessions.keys.toList().forEach { stopSession(client, it) }
    }

    private fun updateState(
        stationId: String,
        transform: (XboxStationStreamState) -> XboxStationStreamState
    ) {
        _stationStates.update { map ->
            val current = map[stationId] ?: XboxStationStreamState(stationId = stationId)
            map + (stationId to transform(current))
        }
    }
}

private suspend fun PeerConnection.createOfferAwait(constraints: MediaConstraints): SessionDescription? =
    suspendCancellableCoroutine { cont ->
        createOffer(object : SdpObserver {
            override fun onCreateSuccess(desc: SessionDescription?) {
                if (cont.isActive) cont.resume(desc)
            }
            override fun onCreateFailure(error: String?) {
                if (cont.isActive) cont.resume(null)
            }
            override fun onSetSuccess() = Unit
            override fun onSetFailure(error: String?) = Unit
        }, constraints)
    }

private suspend fun PeerConnection.setLocalDescriptionAwait(desc: SessionDescription): Boolean =
    suspendCancellableCoroutine { cont ->
        setLocalDescription(object : SdpObserver {
            override fun onSetSuccess() {
                if (cont.isActive) cont.resume(true)
            }
            override fun onSetFailure(error: String?) {
                if (cont.isActive) cont.resume(false)
            }
            override fun onCreateSuccess(desc: SessionDescription?) = Unit
            override fun onCreateFailure(error: String?) = Unit
        }, desc)
    }

private suspend fun PeerConnection.setRemoteDescriptionAwait(desc: SessionDescription): Boolean =
    suspendCancellableCoroutine { cont ->
        setRemoteDescription(object : SdpObserver {
            override fun onSetSuccess() {
                if (cont.isActive) cont.resume(true)
            }
            override fun onSetFailure(error: String?) {
                if (cont.isActive) cont.resume(false)
            }
            override fun onCreateSuccess(desc: SessionDescription?) = Unit
            override fun onCreateFailure(error: String?) = Unit
        }, desc)
    }
