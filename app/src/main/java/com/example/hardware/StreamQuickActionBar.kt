package com.example.hardware

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.i18n.LocalAppStrings
import com.example.core.model.ConsolePlatform
import com.example.ui.theme.AmberPause
import com.example.ui.theme.AmberPauseBg
import com.example.ui.theme.CrimsonStop
import com.example.ui.theme.CrimsonStopBg
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.EmeraldActiveBg
import com.example.ui.theme.NeonVioletBright
import com.example.ui.theme.NeonVioletContainer
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.PlatformPs5Blue
import com.example.ui.theme.PlatformXboxGreen
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.TextPrimary

/**
 * Unified Quick-Action Shortcut Bar for both PlayStation (PS4/PS5) and Xbox (Series X/S & One)
 * live streams. Guarantees minimum 48.dp touch targets and distinct platform accents.
 */
@Composable
fun StreamQuickActionBar(
    platform: ConsolePlatform,
    streamActive: Boolean,
    gamepadVisible: Boolean,
    onQuickMacro: (ConsoleQuickMacro) -> Unit,
    onWakeConsole: () -> Unit,
    onToggleGamepad: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val homeAccent = if (platform == ConsolePlatform.XBOX) PlatformXboxGreen else PlatformPs5Blue
    val homeLabel = if (platform == ConsolePlatform.XBOX) "${strings.quickHomeAction} (Xbox)" else "${strings.quickHomeAction} (PS)"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("stream_quick_action_bar"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (streamActive) {
            QuickShortcutChip(
                label = homeLabel,
                icon = Icons.Default.Home,
                accent = homeAccent,
                containerColor = ObsidianElevated,
                testTag = "quick_action_home",
                onClick = { onQuickMacro(ConsoleQuickMacro.HOME_BUTTON) }
            )
            QuickShortcutChip(
                label = strings.quickCloseGameAction,
                icon = Icons.Default.Close,
                accent = CrimsonStop,
                containerColor = CrimsonStopBg,
                testTag = "quick_action_close_game",
                onClick = { onQuickMacro(ConsoleQuickMacro.CLOSE_CURRENT_GAME) }
            )
            QuickShortcutChip(
                label = strings.quickSwitchGameAction,
                icon = Icons.Default.SwapHoriz,
                accent = NeonVioletBright,
                containerColor = NeonVioletContainer,
                testTag = "quick_action_switch_game",
                onClick = {
                    onQuickMacro(ConsoleQuickMacro.SWITCH_GAME)
                    if (!gamepadVisible) onToggleGamepad()
                }
            )
            QuickShortcutChip(
                label = strings.toggleGamepadLabel,
                icon = Icons.Default.SportsEsports,
                accent = if (gamepadVisible) EmeraldActive else TextPrimary,
                containerColor = if (gamepadVisible) EmeraldActiveBg else ObsidianElevated,
                testTag = "quick_action_gamepad",
                onClick = onToggleGamepad
            )
            QuickShortcutChip(
                label = strings.quickSleepAction,
                icon = Icons.Default.Bedtime,
                accent = AmberPause,
                containerColor = AmberPauseBg,
                testTag = "quick_action_sleep",
                onClick = { onQuickMacro(ConsoleQuickMacro.SLEEP_CONSOLE) }
            )
        }

        QuickShortcutChip(
            label = strings.quickWakeAction,
            icon = Icons.Default.PowerSettingsNew,
            accent = EmeraldActive,
            containerColor = EmeraldActiveBg,
            testTag = "quick_action_wake",
            onClick = onWakeConsole
        )
    }
}

@Composable
private fun QuickShortcutChip(
    label: String,
    icon: ImageVector,
    accent: Color,
    containerColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f).takeIf { accent != TextPrimary } ?: SurfaceBorder),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
