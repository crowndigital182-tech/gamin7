package com.example.hardware

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberPause
import com.example.ui.theme.CrimsonStop
import com.example.ui.theme.PlatformPs5Blue
import com.example.ui.theme.PlatformXboxGreen
import com.example.ui.theme.TextPrimary
import kotlin.math.hypot

/**
 * Full Xbox Series X/S & Xbox One virtual controller overlay bound directly to `XboxWebRtcEngine`.
 * Sends real binary `XboxControllerState` reports over the open WebRTC `input` DataChannel and
 * resets cleanly to idle on dispose so no button or stick can ever get stuck.
 */
@Composable
fun XboxGamepadOverlay(
    onStateChanged: (XboxControllerState) -> Unit,
    modifier: Modifier = Modifier
) {
    var pressedMask by remember { mutableIntStateOf(0) }
    var ltVal by remember { mutableIntStateOf(0) }
    var rtVal by remember { mutableIntStateOf(0) }
    var leftStick by remember { mutableStateOf(Pair<Short, Short>(0, 0)) }
    var rightStick by remember { mutableStateOf(Pair<Short, Short>(0, 0)) }

    fun emitCurrentState() {
        onStateChanged(
            XboxControllerState(
                buttons = pressedMask,
                leftTrigger = ltVal,
                rightTrigger = rtVal,
                leftX = leftStick.first,
                leftY = leftStick.second,
                rightX = rightStick.first,
                rightY = rightStick.second
            )
        )
    }

    fun updateButton(bit: Int, down: Boolean) {
        pressedMask = if (down) (pressedMask or bit) else (pressedMask and bit.inv())
        emitCurrentState()
    }

    fun updateTrigger(isLeft: Boolean, down: Boolean) {
        if (isLeft) ltVal = if (down) 255 else 0 else rtVal = if (down) 255 else 0
        emitCurrentState()
    }

    DisposableEffect(Unit) {
        onDispose {
            onStateChanged(XboxControllerState())
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(6.dp)
            .testTag("xbox_gamepad_overlay")
    ) {
        val compact = maxHeight < 260.dp
        val circleSize = if (compact) 38.dp else 48.dp
        val stickSize = if (compact) 56.dp else 72.dp
        val dpadRowGap = if (compact) 14.dp else 22.dp
        val pillHeight = if (compact) 30.dp else 36.dp

        // Top Row: LT/LB — VIEW / XBOX / MENU — RB/RT
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                XboxPillButton("LT", ltVal > 0, "xbox_pad_lt", heightDp = pillHeight) { updateTrigger(true, it) }
                XboxPillButton("LB", (pressedMask and XboxButtons.LEFT_BUMPER) != 0, "xbox_pad_lb", heightDp = pillHeight) {
                    updateButton(XboxButtons.LEFT_BUMPER, it)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                XboxPillButton("VIEW", (pressedMask and XboxButtons.VIEW) != 0, "xbox_pad_view", heightDp = pillHeight) {
                    updateButton(XboxButtons.VIEW, it)
                }
                XboxPillButton(
                    label = "XBOX",
                    pressed = (pressedMask and XboxButtons.NEXUS) != 0,
                    tag = "xbox_pad_nexus",
                    accent = PlatformXboxGreen,
                    heightDp = pillHeight
                ) { updateButton(XboxButtons.NEXUS, it) }
                XboxPillButton("MENU", (pressedMask and XboxButtons.MENU) != 0, "xbox_pad_menu", heightDp = pillHeight) {
                    updateButton(XboxButtons.MENU, it)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                XboxPillButton("RB", (pressedMask and XboxButtons.RIGHT_BUMPER) != 0, "xbox_pad_rb", heightDp = pillHeight) {
                    updateButton(XboxButtons.RIGHT_BUMPER, it)
                }
                XboxPillButton("RT", rtVal > 0, "xbox_pad_rt", heightDp = pillHeight) { updateTrigger(false, it) }
            }
        }

        // Bottom Left: D-Pad + Left Analog Stick + L3
        Row(
            modifier = Modifier.align(Alignment.BottomStart),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                XboxCircleButton("▲", (pressedMask and XboxButtons.DPAD_UP) != 0, "xbox_pad_up", sizeDp = circleSize) {
                    updateButton(XboxButtons.DPAD_UP, it)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dpadRowGap)) {
                    XboxCircleButton("◀", (pressedMask and XboxButtons.DPAD_LEFT) != 0, "xbox_pad_left", sizeDp = circleSize) {
                        updateButton(XboxButtons.DPAD_LEFT, it)
                    }
                    XboxCircleButton("▶", (pressedMask and XboxButtons.DPAD_RIGHT) != 0, "xbox_pad_right", sizeDp = circleSize) {
                        updateButton(XboxButtons.DPAD_RIGHT, it)
                    }
                }
                XboxCircleButton("▼", (pressedMask and XboxButtons.DPAD_DOWN) != 0, "xbox_pad_down", sizeDp = circleSize) {
                    updateButton(XboxButtons.DPAD_DOWN, it)
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                XboxAnalogStick(
                    label = "LS",
                    accent = PlatformXboxGreen,
                    testTag = "xbox_pad_left_stick",
                    sizeDp = stickSize,
                    onAxisChanged = { x, y ->
                        leftStick = x to y
                        emitCurrentState()
                    }
                )
                XboxPillButton("L3", (pressedMask and XboxButtons.LEFT_THUMB) != 0, "xbox_pad_l3", heightDp = pillHeight) {
                    updateButton(XboxButtons.LEFT_THUMB, it)
                }
            }
        }

        // Bottom Right: Right Analog Stick + R3 + ABXY Face Buttons
        Row(
            modifier = Modifier.align(Alignment.BottomEnd),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                XboxAnalogStick(
                    label = "RS",
                    accent = PlatformXboxGreen,
                    testTag = "xbox_pad_right_stick",
                    sizeDp = stickSize,
                    onAxisChanged = { x, y ->
                        rightStick = x to y
                        emitCurrentState()
                    }
                )
                XboxPillButton("R3", (pressedMask and XboxButtons.RIGHT_THUMB) != 0, "xbox_pad_r3", heightDp = pillHeight) {
                    updateButton(XboxButtons.RIGHT_THUMB, it)
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                XboxCircleButton("Y", (pressedMask and XboxButtons.Y) != 0, "xbox_pad_y", accent = AmberPause, sizeDp = circleSize) {
                    updateButton(XboxButtons.Y, it)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dpadRowGap)) {
                    XboxCircleButton("X", (pressedMask and XboxButtons.X) != 0, "xbox_pad_x", accent = PlatformPs5Blue, sizeDp = circleSize) {
                        updateButton(XboxButtons.X, it)
                    }
                    XboxCircleButton("B", (pressedMask and XboxButtons.B) != 0, "xbox_pad_b", accent = CrimsonStop, sizeDp = circleSize) {
                        updateButton(XboxButtons.B, it)
                    }
                }
                XboxCircleButton("A", (pressedMask and XboxButtons.A) != 0, "xbox_pad_a", accent = PlatformXboxGreen, sizeDp = circleSize) {
                    updateButton(XboxButtons.A, it)
                }
            }
        }
    }
}

@Composable
private fun XboxAnalogStick(
    label: String,
    accent: Color,
    testTag: String,
    sizeDp: Dp = 72.dp,
    onAxisChanged: (Short, Short) -> Unit
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(sizeDp)
            .testTag(testTag)
            .onSizeChanged { boxSize = it }
            .pointerInput(testTag) {
                detectDragGestures(
                    onDragStart = { startPos ->
                        val radius = (minOf(boxSize.width, boxSize.height) / 2f).coerceAtLeast(1f)
                        val center = Offset(boxSize.width / 2f, boxSize.height / 2f)
                        val delta = startPos - center
                        val dist = hypot(delta.x, delta.y)
                        val clamped = if (dist > radius) delta * (radius / dist) else delta
                        knobOffset = clamped
                        onAxisChanged(
                            normalizedAxisToShort(clamped.x / radius),
                            normalizedAxisToShort(clamped.y / radius)
                        )
                    },
                    onDragEnd = {
                        knobOffset = Offset.Zero
                        onAxisChanged(0, 0)
                    },
                    onDragCancel = {
                        knobOffset = Offset.Zero
                        onAxisChanged(0, 0)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val radius = (minOf(boxSize.width, boxSize.height) / 2f).coerceAtLeast(1f)
                        val candidate = knobOffset + dragAmount
                        val dist = hypot(candidate.x, candidate.y)
                        val clamped = if (dist > radius) candidate * (radius / dist) else candidate
                        knobOffset = clamped
                        onAxisChanged(
                            normalizedAxisToShort(clamped.x / radius),
                            normalizedAxisToShort(clamped.y / radius)
                        )
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = size.minDimension / 2f - 2.dp.toPx()
            drawCircle(color = Color.Black.copy(alpha = 0.55f), radius = outerRadius, center = center)
            drawCircle(
                color = accent.copy(alpha = 0.7f),
                radius = outerRadius,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )
            drawCircle(
                color = accent.copy(alpha = 0.82f),
                radius = outerRadius * 0.42f,
                center = center + knobOffset
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )
    }
}

@Composable
private fun XboxCircleButton(
    label: String,
    pressed: Boolean,
    tag: String,
    accent: Color = TextPrimary,
    sizeDp: Dp = 48.dp,
    onPressChange: (Boolean) -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (pressed) accent.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.56f),
        border = BorderStroke(1.2.dp, accent.copy(alpha = if (pressed) 1f else 0.75f)),
        modifier = Modifier
            .size(sizeDp)
            .testTag(tag)
            .pointerInput(tag) {
                detectTapGestures(
                    onPress = {
                        onPressChange(true)
                        tryAwaitRelease()
                        onPressChange(false)
                    }
                )
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = accent,
                fontSize = if (sizeDp < 42.dp) 14.sp else 17.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun XboxPillButton(
    label: String,
    pressed: Boolean,
    tag: String,
    accent: Color = TextPrimary,
    heightDp: Dp = 36.dp,
    onPressChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (pressed) accent.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.62f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.75f)),
        modifier = Modifier
            .height(heightDp)
            .testTag(tag)
            .pointerInput(tag) {
                detectTapGestures(
                    onPress = {
                        onPressChange(true)
                        tryAwaitRelease()
                        onPressChange(false)
                    }
                )
            }
    ) {
        Box(
            modifier = Modifier
                .background(Color.Transparent)
                .padding(horizontal = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = accent
            )
        }
    }
}
