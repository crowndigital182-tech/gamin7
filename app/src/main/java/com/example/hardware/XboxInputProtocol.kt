package com.example.hardware

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Xbox xHome WebRTC binary `input` DataChannel button bitmask (little-endian uint16).
 */
object XboxButtons {
    const val SYNC = 1 shl 0
    const val NEXUS = 1 shl 1       // Xbox Guide / Home button
    const val MENU = 1 shl 2        // Start / Menu
    const val VIEW = 1 shl 3        // Back / View
    const val A = 1 shl 4
    const val B = 1 shl 5
    const val X = 1 shl 6
    const val Y = 1 shl 7
    const val DPAD_UP = 1 shl 8
    const val DPAD_DOWN = 1 shl 9
    const val DPAD_LEFT = 1 shl 10
    const val DPAD_RIGHT = 1 shl 11
    const val LEFT_BUMPER = 1 shl 12
    const val RIGHT_BUMPER = 1 shl 13
    const val LEFT_THUMB = 1 shl 14
    const val RIGHT_THUMB = 1 shl 15
}

/**
 * Unified virtual controller state for Xbox Series X/S & Xbox One xHome streaming.
 */
data class XboxControllerState(
    val buttons: Int = 0,
    val leftTrigger: Int = 0,   // 0..255
    val rightTrigger: Int = 0,  // 0..255
    val leftX: Short = 0,       // -32767..32767
    val leftY: Short = 0,       // -32767..32767
    val rightX: Short = 0,      // -32767..32767
    val rightY: Short = 0       // -32767..32767
) {
    fun normalized(): XboxControllerState = copy(
        buttons = buttons and 0xFFFF,
        leftTrigger = leftTrigger.coerceIn(0, 255),
        rightTrigger = rightTrigger.coerceIn(0, 255)
    )
}

enum class XboxStreamState {
    IDLE,
    AUTHENTICATING,
    CONNECTING,
    STREAMING,
    DISCONNECTED,
    ERROR
}

data class XboxStationStreamState(
    val stationId: String,
    val state: XboxStreamState = XboxStreamState.IDLE,
    val isMuted: Boolean = false,
    val videoTrackReady: Boolean = false,
    val inputChannelOpen: Boolean = false,
    val controlChannelOpen: Boolean = false,
    val serverId: String = "",
    val sessionPath: String = "",
    val statusDetail: String = "",
    val lastError: String? = null
)

/**
 * Quick-action macro commands executable during any active PlayStation or Xbox live stream.
 */
enum class ConsoleQuickMacro {
    HOME_BUTTON,
    CLOSE_CURRENT_GAME,
    SWITCH_GAME,
    SLEEP_CONSOLE
}

/**
 * Pure-Kotlin binary packet encoder for Microsoft Xbox xHome WebRTC DataChannels (`input`, `control`, `message`).
 * Kept Android-free so every byte layout can be verified by JVM unit tests.
 */
object XboxInputPacketEncoder {
    const val REPORT_TYPE_METADATA: Int = 0x01
    const val REPORT_TYPE_GAMEPAD: Int = 0x02
    const val REPORT_TYPE_CLIENT_METADATA: Int = 0x08

    /**
     * Encodes the initial ClientMetadata handshake sent when the `input` DataChannel opens.
     * Layout (15 bytes, little-endian):
     * - uint16 reportType (0x0008)
     * - uint32 sequence
     * - float64 timestampMs
     * - uint8 maxTouchPoints (0)
     */
    fun encodeClientMetadata(sequence: Int, timestampMs: Double): ByteArray {
        val buf = ByteBuffer.allocate(15).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(REPORT_TYPE_CLIENT_METADATA.toShort())
        buf.putInt(sequence)
        buf.putDouble(timestampMs)
        buf.put(0.toByte())
        return buf.array()
    }

    /**
     * Encodes an Xbox xHome binary GamepadReport frame for the `input` DataChannel.
     * Layout (34 bytes, little-endian):
     * - uint16 reportType (0x0002)
     * - uint32 sequence
     * - float64 timestampMs
     * - uint8 gamepadCount (1)
     * - uint8 gamepadIndex (0)
     * - uint16 buttonsMask
     * - int16 leftThumbX
     * - int16 leftThumbY (Xbox Y-up convention: inverted from screen Y-down)
     * - int16 rightThumbX
     * - int16 rightThumbY
     * - uint16 leftTrigger (0..65535)
     * - uint16 rightTrigger (0..65535)
     * - uint32 physicality (0)
     */
    fun encodeGamepadReport(
        sequence: Int,
        timestampMs: Double,
        state: XboxControllerState,
        gamepadIndex: Int = 0
    ): ByteArray {
        val n = state.normalized()
        val lt16 = ((n.leftTrigger * 65535) / 255).coerceIn(0, 65535)
        val rt16 = ((n.rightTrigger * 65535) / 255).coerceIn(0, 65535)

        val buf = ByteBuffer.allocate(34).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(REPORT_TYPE_GAMEPAD.toShort())
        buf.putInt(sequence)
        buf.putDouble(timestampMs)
        buf.put(1.toByte()) // gamepadCount
        buf.put(gamepadIndex.toByte())
        buf.putShort(n.buttons.toShort())
        buf.putShort(n.leftX)
        buf.putShort(invertAxisY(n.leftY))
        buf.putShort(n.rightX)
        buf.putShort(invertAxisY(n.rightY))
        buf.putShort(lt16.toShort())
        buf.putShort(rt16.toShort())
        buf.putInt(0) // physicality
        return buf.array()
    }

    private fun invertAxisY(screenY: Short): Short {
        val inverted = -screenY.toInt()
        return inverted.coerceIn(-32767, 32767).toShort()
    }

    fun encodeControlAuthRequest(): String =
        """{"message":"authorizationRequest","accessKey":"4BDB3609-C1F1-4195-9B37-FEFF45DA8B8E"}"""

    fun encodeControlVideoKeyframeRequest(): String =
        """{"message":"videoKeyframeRequested","ifrRequested":true}"""

    fun encodeMessageHandshake(): String =
        """{"type":"Handshake","version":"messageV1","id":"crown-gaming-msg-1","cv":""}"""
}
