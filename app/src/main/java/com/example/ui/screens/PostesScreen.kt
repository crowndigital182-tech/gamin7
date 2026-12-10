package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerOff
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.i18n.LocalAppStrings
import com.example.core.model.ConsolePlatform
import com.example.core.model.GamingStation
import com.example.core.model.StationStatus
import com.example.core.model.VenueProfile
import com.example.core.model.formatElapsedHms
import com.example.hardware.ConsoleLiveTelemetry
import com.example.hardware.ConsolePowerState
import com.example.hardware.PingStatus
import com.example.ui.theme.AmberPause
import com.example.ui.theme.AmberPauseBg
import com.example.ui.theme.CrimsonStop
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.EmeraldActiveBg
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonPink
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.NeonVioletBright
import com.example.ui.theme.NeonVioletContainer
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.StationFilter
import com.example.ui.viewmodel.UiState

// Exact Stadium Glass & Dark Obsidian Palette Tokens matching the custom design
private val ViewportBg = Color(0xFF0B0714)
private val ViewportRadialGlow = Color(0x388B5CF6)
private val InputSurfaceBg = Color(0xFF161124)
private val PillSurfaceBg = Color(0xFF171226)
private val PillActiveBg = Color(0x597C3AED)
private val AccentPurple = Color(0xFF9333EA)
private val AccentPurpleLight = Color(0xFFA855F7)
private val MutedLavender = Color(0xFF8C85A1)
private val SoftPillText = Color(0xFFA49EB8)
private val TotalRose = Color(0xFFF43F5E)
private val RatePinkText = Color(0xFFF472B6)
private val RatePinkBg = Color(0x2EEC4899)
private val RatePinkBorder = Color(0x59EC4899)
private val TimerGlassBg = Color(0xB8061C16)
private val EmeraldBright = Color(0xFF34D399)
private val AmberBright = Color(0xFFFBBF24)

@Composable
fun PostesScreen(
    profile: VenueProfile,
    stationsState: UiState<List<GamingStation>>,
    nowEpochMs: Long,
    searchQuery: String,
    selectedFilter: StationFilter,
    compactGridMode: Boolean,
    pingStatuses: Map<String, PingStatus>,
    consoleTelemetry: Map<String, ConsoleLiveTelemetry> = emptyMap(),
    isXboxSignedIn: Boolean = false,
    onSearchChange: (String) -> Unit,
    onFilterChange: (StationFilter) -> Unit,
    onToggleCompactGrid: () -> Unit,
    onToggleLanguage: () -> Unit,
    onAddStationClick: () -> Unit,
    onQuickStartClick: () -> Unit,
    onStartStationSession: (GamingStation) -> Unit,
    onEditStation: (GamingStation) -> Unit,
    onOpenBarOrder: (GamingStation) -> Unit,
    onOpenScreenMonitor: (GamingStation) -> Unit,
    onPowerOnStation: (GamingStation) -> Unit,
    onPowerOffStation: (GamingStation) -> Unit,
    onTogglePause: (GamingStation) -> Unit,
    onOpenTransfer: (GamingStation) -> Unit,
    onOpenCheckout: (GamingStation) -> Unit,
    onOpenSetupGuide: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val allStations = (stationsState as? UiState.Success)?.data.orEmpty()

    val filteredStations = remember(allStations, searchQuery, selectedFilter) {
        val q = searchQuery.trim().lowercase()
        allStations.filter { st ->
            val matchesFilter = when (selectedFilter) {
                StationFilter.ALL -> true
                StationFilter.AVAILABLE -> st.statusEnum == StationStatus.AVAILABLE
                StationFilter.ACTIVE -> st.statusEnum == StationStatus.ACTIVE
                StationFilter.PAUSED -> st.statusEnum == StationStatus.PAUSED
            }
            val matchesQuery = q.isBlank() ||
                st.name.lowercase().contains(q) ||
                st.label.lowercase().contains(q) ||
                st.platform.lowercase().contains(q) ||
                st.currentGame.lowercase().contains(q) ||
                st.customerName.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ViewportBg)
    ) {
        // Top ambient radial purple glow matching `.app-viewport`
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ViewportRadialGlow, Color.Transparent),
                    center = Offset(size.width * 0.5f, 0f),
                    radius = size.width * 0.95f
                ),
                center = Offset(size.width * 0.5f, 0f),
                radius = size.width * 0.95f
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            // 2. TOP HEADER BAR: Circular Glass Language Toggle | Crown Gaming Crest | Bright Purple '+' FAB
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left: Circular Dark Glass Button (48.dp touch target)
                Surface(
                    onClick = onToggleLanguage,
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("top_language_toggle")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.Language,
                                contentDescription = "Language",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (strings.isArabic) "FR" else "AR",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = Color(0xFF93C5FD),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Center: Stylized CROWN GAMING Crest
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_launcher_crown_1796492784422),
                        contentDescription = strings.appBrand,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "CROWN",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            letterSpacing = 1.2.sp,
                            color = Color.White
                        )
                        Text(
                            text = "GAMING",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.5.sp,
                            letterSpacing = 2.8.sp,
                            color = Color(0xFF93C5FD)
                        )
                    }
                }

                // Right: Bright Purple Circular '+' Button
                Surface(
                    onClick = onAddStationClick,
                    shape = CircleShape,
                    color = AccentPurple,
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("add_station_fab")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = strings.addStationTitle,
                            tint = ViewportBg,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 3. Title, Venue Subtitle & Compact Setup Guide Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.postesTitle,
                        fontSize = 27.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.4).sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = profile.venueName,
                        fontSize = 13.5.sp,
                        color = MutedLavender,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    onClick = onOpenSetupGuide,
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, AccentPurpleLight.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("postes_setup_guide_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = strings.setupGuideAction,
                            tint = AccentPurpleLight,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = strings.setupGuideAction,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 4. Search Input (height 52dp, radius 15dp, #161124)
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                singleLine = true,
                placeholder = {
                    Text(
                        text = strings.searchPlaceholder,
                        color = MutedLavender,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = MutedLavender,
                        modifier = Modifier.size(20.dp)
                    )
                },
                shape = RoundedCornerShape(15.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = InputSurfaceBg,
                    unfocusedContainerColor = InputSurfaceBg,
                    focusedBorderColor = AccentPurple.copy(alpha = 0.75f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.09f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("stations_search_input")
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 5. Filter Pills Row (rounded-full, active purple glass + checkmark)
            val filterItems = listOf(
                StationFilter.ALL to strings.filterAll,
                StationFilter.AVAILABLE to strings.filterAvailable,
                StationFilter.ACTIVE to strings.filterActive,
                StationFilter.PAUSED to strings.filterPaused
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(filterItems) { (filter, label) ->
                    val selected = selectedFilter == filter
                    Surface(
                        onClick = { onFilterChange(filter) },
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) PillActiveBg else PillSurfaceBg,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) AccentPurple else Color.White.copy(alpha = 0.08f)
                        ),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("filter_chip_${filter.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                text = label,
                                fontSize = 13.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) Color.White else SoftPillText
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 6. List Meta Row ("1 / 1 poste" + Grid toggle + "+ Démarrer")
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.stationCountFormat(filteredStations.size, allStations.size),
                    fontSize = 13.5.sp,
                    color = MutedLavender
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = onToggleCompactGrid,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("toggle_grid_mode_button")
                    ) {
                        Icon(
                            imageVector = if (compactGridMode) Icons.Default.ViewAgenda else Icons.Default.GridView,
                            contentDescription = "Toggle layout",
                            tint = AccentPurpleLight,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    TextButton(
                        onClick = onQuickStartClick,
                        modifier = Modifier.testTag("quick_start_session_button")
                    ) {
                        Text(
                            text = "+ ${strings.startAction}",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AccentPurple
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Main Station List / Grid Content
            when (stationsState) {
                is UiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = AccentPurple)
                    }
                }

                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stationsState.message,
                            color = CrimsonStop,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                is UiState.Success -> {
                    if (filteredStations.isEmpty()) {
                        EmptyStationsCard(
                            onAddStation = onAddStationClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    } else if (compactGridMode) {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 165.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(bottom = 112.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(filteredStations, key = { it.id }) { station ->
                                CompactStationCard(
                                    station = station,
                                    nowEpochMs = nowEpochMs,
                                    roundingStepDa = profile.roundingStepDa,
                                    onStart = { onStartStationSession(station) },
                                    onOpenMonitor = { onOpenScreenMonitor(station) },
                                    onPowerOn = { onPowerOnStation(station) },
                                    onPowerOff = { onPowerOffStation(station) },
                                    onCheckout = { onOpenCheckout(station) }
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            contentPadding = PaddingValues(bottom = 112.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(filteredStations, key = { it.id }) { station ->
                                StadiumStationCard(
                                    station = station,
                                    nowEpochMs = nowEpochMs,
                                    roundingStepDa = profile.roundingStepDa,
                                    pingStatus = pingStatuses[station.id],
                                    telemetry = consoleTelemetry[station.id],
                                    isXboxSignedIn = isXboxSignedIn,
                                    onStart = { onStartStationSession(station) },
                                    onEdit = { onEditStation(station) },
                                    onOpenBar = { onOpenBarOrder(station) },
                                    onOpenMonitor = { onOpenScreenMonitor(station) },
                                    onPowerOn = { onPowerOnStation(station) },
                                    onPowerOff = { onPowerOffStation(station) },
                                    onTogglePause = { onTogglePause(station) },
                                    onTransfer = { onOpenTransfer(station) },
                                    onCheckout = { onOpenCheckout(station) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 7 & 8. Stadium Glass Station Card with Giant Watermark, 52dp Squircle Buttons,
 * and Hidden Expandable Hardware Drawer (swipe down or tap translucent pull-handle).
 */
@Composable
private fun StadiumStationCard(
    station: GamingStation,
    nowEpochMs: Long,
    roundingStepDa: Long,
    pingStatus: PingStatus?,
    telemetry: ConsoleLiveTelemetry?,
    isXboxSignedIn: Boolean,
    onStart: () -> Unit,
    onEdit: () -> Unit,
    onOpenBar: () -> Unit,
    onOpenMonitor: () -> Unit,
    onPowerOn: () -> Unit,
    onPowerOff: () -> Unit,
    onTogglePause: () -> Unit,
    onTransfer: () -> Unit,
    onCheckout: () -> Unit
) {
    val strings = LocalAppStrings.current
    val status = station.statusEnum
    val isRunning = status == StationStatus.ACTIVE || status == StationStatus.PAUSED
    val elapsedMs = station.effectiveElapsedMs(nowEpochMs)
    val playCostDa = station.calculatePlayCostDa(nowEpochMs, roundingStepDa)
    val totalCostDa = playCostDa + station.barTotalDa
    val durationMin = station.calculateDurationMinutes(nowEpochMs)

    var drawerExpanded by rememberSaveable(station.id) { mutableStateOf(false) }
    var dragAccumulated by remember { mutableFloatStateOf(0f) }

    val cardBorderColor = when (status) {
        StationStatus.ACTIVE -> Color.White.copy(alpha = 0.24f)
        StationStatus.PAUSED -> AmberPause.copy(alpha = 0.55f)
        StationStatus.AVAILABLE -> Color.White.copy(alpha = 0.14f)
    }

    val backdropRes = if (station.platformEnum == ConsolePlatform.XBOX) {
        R.drawable.img_backdrop_xbox_1796492787681
    } else {
        R.drawable.img_backdrop_ps5_1796492786470
    }

    val watermarkText = remember(station.currentGame, station.platform) {
        val g = station.currentGame.trim()
        if (g.isNotBlank()) g.replace(" ", "").uppercase().take(6) else station.platform.uppercase()
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF1A1626),
        border = BorderStroke(1.5.dp, cardBorderColor),
        shadowElevation = 14.dp,
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(station.id) {
                detectVerticalDragGestures(
                    onDragStart = { dragAccumulated = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        dragAccumulated += dragAmount
                    },
                    onDragEnd = {
                        if (dragAccumulated > 40f && !drawerExpanded) {
                            drawerExpanded = true
                        } else if (dragAccumulated < -40f && drawerExpanded) {
                            drawerExpanded = false
                        }
                        dragAccumulated = 0f
                    }
                )
            }
            .testTag("station_card_${station.id}")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Subtle backdrop image
            Image(
                painter = painterResource(id = backdropRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = if (isRunning) 0.26f else 0.14f,
                modifier = Modifier.matchParentSize()
            )

            // Stadium multi-radial spotlight & bokeh canvas matching `.post-card`
            Canvas(modifier = Modifier.matchParentSize()) {
                // Base dark vertical gradient
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0x990C0A12),
                            Color(0xAD0C0A12),
                            Color(0xE60A080F)
                        )
                    )
                )
                // Warm stadium gold glow near center
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x3DEAB308), Color.Transparent),
                        center = Offset(size.width * 0.54f, size.height * 0.62f),
                        radius = size.width * 0.55f
                    ),
                    center = Offset(size.width * 0.54f, size.height * 0.62f),
                    radius = size.width * 0.55f
                )
                // Cyan corner spotlight
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x2938BDF8), Color.Transparent),
                        center = Offset(size.width * 0.20f, size.height * 0.20f),
                        radius = size.width * 0.45f
                    ),
                    center = Offset(size.width * 0.20f, size.height * 0.20f),
                    radius = size.width * 0.45f
                )
                // Violet right spotlight
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x339333EA), Color.Transparent),
                        center = Offset(size.width * 0.84f, size.height * 0.26f),
                        radius = size.width * 0.5f
                    ),
                    center = Offset(size.width * 0.84f, size.height * 0.26f),
                    radius = size.width * 0.5f
                )
            }

            // Giant Subtle Italic Watermark in top-end corner (`FC27` / `FC25` / `PS5`)
            Text(
                text = watermarkText,
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 84.sp,
                fontWeight = FontWeight.ExtraBold,
                fontStyle = FontStyle.Italic,
                letterSpacing = (-3).sp,
                color = Color.White.copy(alpha = 0.085f),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 6.dp, y = (-8).dp)
            )

            // Foreground Content
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
            ) {
                // Row 1: Card Header (40dp Glass Icon + POST 1 + PS5 · Poste 1 | ACTIVE Badge + Settings)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xB3141020),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.SportsEsports,
                                    contentDescription = station.platform,
                                    tint = AccentPurpleLight,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = station.name,
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(station.platform)
                                    if (station.label.isNotBlank()) {
                                        append(" · ")
                                        append(station.label)
                                    }
                                },
                                fontSize = 12.5.sp,
                                color = Color.White.copy(alpha = 0.55f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StatusBadgePill(status = status)
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("station_edit_${station.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = strings.editStationTitle,
                                tint = Color.White.copy(alpha = 0.6f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (isRunning) {
                    Spacer(modifier = Modifier.height(26.dp))

                    // Row 2: Game · Customer + Pink Rate Pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${station.currentGame.ifBlank { "Session" }} · ${station.customerName.ifBlank { strings.walkInCustomer }}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = RatePinkBg,
                            border = BorderStroke(1.dp, RatePinkBorder)
                        ) {
                            Text(
                                text = "${station.hourlyRateDa} ${strings.perHourSuffix}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = RatePinkText,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    // Row 3: Centered Glowing Timer Pill
                    val timerAccent = if (status == StationStatus.PAUSED) AmberPause else EmeraldActive
                    val timerPillBg = if (status == StationStatus.PAUSED) Color(0xB8291A06) else TimerGlassBg

                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = timerPillBg,
                            border = BorderStroke(1.5.dp, timerAccent),
                            shadowElevation = 6.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Timer,
                                    contentDescription = strings.realTimeLabel,
                                    tint = timerAccent,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = "${formatElapsedHms(elapsedMs)} · $durationMin ${strings.minutesShort}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(28.dp))

                    // Row 4: Prices Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${strings.gamesLabel}: $playCostDa ${strings.currency} · ${strings.barLabel}: ${station.barTotalDa} ${strings.currency}",
                            fontSize = 12.5.sp,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        Text(
                            text = "${strings.totalLabel}: $totalCostDa ${strings.currency}",
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TotalRose
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Row 5: 5 Exact 52dp x 52dp Glass Squircle Action Buttons
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 1. Bar / Cart+
                        StadiumSquircleButton(
                            icon = Icons.Default.AddShoppingCart,
                            contentDescription = strings.addBarOrderTitle,
                            tint = Color.White,
                            containerColor = Color.White.copy(alpha = 0.12f),
                            borderColor = Color.White.copy(alpha = 0.22f),
                            testTag = "station_bar_${station.id}",
                            onClick = onOpenBar
                        )
                        // 2. Gamepad / Live Screen Control
                        StadiumSquircleButton(
                            icon = Icons.Default.SportsEsports,
                            contentDescription = strings.monitorTitle,
                            tint = AccentPurpleLight,
                            containerColor = Color(0x3D9333EA),
                            borderColor = Color(0xA6A855F7),
                            testTag = "station_monitor_${station.id}",
                            onClick = onOpenMonitor
                        )
                        // 3. Pause / Resume
                        StadiumSquircleButton(
                            icon = if (status == StationStatus.PAUSED) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = strings.statusPaused,
                            tint = AmberPause,
                            containerColor = Color(0x33D97706),
                            borderColor = Color(0xA6F59E0B),
                            testTag = "station_pause_${station.id}",
                            onClick = onTogglePause
                        )
                        // 4. Transfer
                        StadiumSquircleButton(
                            icon = Icons.Default.SwapHoriz,
                            contentDescription = strings.transferTitle,
                            tint = Color.White,
                            containerColor = Color.White.copy(alpha = 0.12f),
                            borderColor = Color.White.copy(alpha = 0.22f),
                            testTag = "station_transfer_${station.id}",
                            onClick = onTransfer
                        )
                        // 5. Stop / Checkout
                        StadiumSquircleButton(
                            icon = Icons.Default.Stop,
                            contentDescription = strings.checkoutTitle,
                            tint = Color(0xFFEF4444),
                            containerColor = Color(0x40DC2626),
                            borderColor = Color(0xB3EF4444),
                            testTag = "station_stop_${station.id}",
                            onClick = onCheckout
                        )
                    }
                } else {
                    // Available State: Clean Rate Row + Prominent Start Session Button
                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (station.ipAddress.isNotBlank()) {
                                "${strings.readyToPlay} · ${station.ipAddress}"
                            } else {
                                strings.readyToPlay
                            },
                            fontSize = 13.5.sp,
                            color = Color.White.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = RatePinkBg,
                            border = BorderStroke(1.dp, RatePinkBorder)
                        ) {
                            Text(
                                text = "${station.hourlyRateDa} ${strings.perHourSuffix}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = RatePinkText,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onStart,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AccentPurple,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("station_start_${station.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.confirmStart,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        StadiumSquircleButton(
                            icon = Icons.Default.SportsEsports,
                            contentDescription = strings.monitorTitle,
                            tint = AccentPurpleLight,
                            containerColor = Color(0x3D9333EA),
                            borderColor = Color(0xA6A855F7),
                            testTag = "station_monitor_${station.id}",
                            onClick = onOpenMonitor
                        )
                    }
                }

                // 8. HIDDEN EXPANDABLE HARDWARE DRAWER (Zero height impact when collapsed!)
                AnimatedVisibility(
                    visible = drawerExpanded,
                    enter = expandVertically(
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                    ) + fadeIn(),
                    exit = shrinkVertically(
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                    ) + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        HorizontalDivider(color = Color.White.copy(alpha = 0.10f))

                        // Micro-Status Row: IP · Live Power State (Latency) | Pairing Status Pill
                        val isPs = station.platformEnum == ConsolePlatform.PS5 || station.platformEnum == ConsolePlatform.PS4
                        val isPaired = if (isPs) {
                            station.hasPlayStationPairingKeys()
                        } else {
                            isXboxSignedIn && station.xboxLiveId.isNotBlank()
                        }
                        val statusDotColor = when {
                            telemetry?.powerState == ConsolePowerState.AWAKE || pingStatus?.reachable == true -> EmeraldActive
                            telemetry?.powerState == ConsolePowerState.STANDBY -> AmberPause
                            else -> Color(0xFFEF4444)
                        }
                        val powerText = when (telemetry?.powerState) {
                            ConsolePowerState.AWAKE -> "Awake"
                            ConsolePowerState.STANDBY -> "Rest Mode"
                            ConsolePowerState.OFFLINE -> strings.offlineLabel
                            else -> if (pingStatus?.reachable == true) strings.onlineLabel else strings.offlineLabel
                        }
                        val latencySuffix = if (pingStatus?.reachable == true && pingStatus.latencyMs > 0) {
                            " (${pingStatus.latencyMs}ms)"
                        } else ""

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(statusDotColor)
                                )
                                Text(
                                    text = "${station.ipAddress.ifBlank { "IP --" }} · $powerText$latencySuffix",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.5.sp,
                                    color = Color(0xFFE2E8F0),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isPaired) Color(0x2910B981) else Color(0x29F59E0B),
                                border = BorderStroke(
                                    1.dp,
                                    if (isPaired) Color(0x8010B981) else Color(0x73F59E0B)
                                )
                            ) {
                                Text(
                                    text = if (isPaired) strings.pairedStatusBadge else strings.unpairedStatusBadge,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isPaired) EmeraldBright else AmberBright,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }

                        // 3 Sleek Glassmorphic Hardware Control Buttons (Écran / Éteindre / Allumer)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // 1. Écran / الشاشة
                            Surface(
                                onClick = onOpenMonitor,
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0x389333EA),
                                border = BorderStroke(1.dp, Color(0x99A855F7)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("station_view_screen_${station.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Tv,
                                        contentDescription = strings.viewScreenAction,
                                        tint = Color(0xFFC084FC),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = strings.viewScreenAction,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFFF3E8FF),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // 2. Éteindre / إطفاء
                            Surface(
                                onClick = onPowerOff,
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0x33EF4444),
                                border = BorderStroke(1.dp, Color(0x8CEF4444)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("station_power_off_${station.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PowerOff,
                                        contentDescription = strings.powerOff,
                                        tint = Color(0xFFF87171),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = strings.powerOff,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFFFEE2E2),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // 3. Allumer / إشعال
                            Surface(
                                onClick = onPowerOn,
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0x3310B981),
                                border = BorderStroke(1.dp, Color(0x8C10B981)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("station_power_on_${station.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PowerSettingsNew,
                                        contentDescription = strings.powerOn,
                                        tint = EmeraldBright,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = strings.powerOn,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFFD1FAE5),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Minimal 36dp x 4dp Translucent Pull-Handle Indicator (tap to toggle drawer)
                val drawerDesc = if (strings.isArabic) "توسيع أزرار التحكم بالكونسول" else "Étendre les contrôles du poste"
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { drawerExpanded = !drawerExpanded }
                        .semantics { contentDescription = drawerDesc }
                        .testTag("station_drawer_handle_${station.id}")
                ) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                Color.White.copy(alpha = if (drawerExpanded) 0.6f else 0.35f)
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun StadiumSquircleButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    containerColor: Color,
    borderColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.5.dp, borderColor),
        modifier = Modifier
            .size(52.dp)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
private fun CompactStationCard(
    station: GamingStation,
    nowEpochMs: Long,
    roundingStepDa: Long,
    onStart: () -> Unit,
    onOpenMonitor: () -> Unit,
    onPowerOn: () -> Unit,
    onPowerOff: () -> Unit,
    onCheckout: () -> Unit
) {
    val strings = LocalAppStrings.current
    val status = station.statusEnum
    val isRunning = status != StationStatus.AVAILABLE
    val elapsed = station.effectiveElapsedMs(nowEpochMs)
    val total = station.calculatePlayCostDa(nowEpochMs, roundingStepDa) + station.barTotalDa

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = InputSurfaceBg,
        border = BorderStroke(
            1.2.dp,
            when (status) {
                StationStatus.ACTIVE -> EmeraldActive.copy(alpha = 0.7f)
                StationStatus.PAUSED -> AmberPause.copy(alpha = 0.7f)
                StationStatus.AVAILABLE -> Color.White.copy(alpha = 0.12f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { if (isRunning) onOpenMonitor() else onStart() }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = station.name,
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                StatusBadgePill(status = status)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${station.platform} · ${station.hourlyRateDa} ${strings.perHourSuffix}",
                style = MaterialTheme.typography.labelSmall,
                color = MutedLavender
            )
            Spacer(modifier = Modifier.height(10.dp))
            if (isRunning) {
                Text(
                    text = formatElapsedHms(elapsed),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = if (status == StationStatus.PAUSED) AmberPause else EmeraldBright,
                    fontSize = 15.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$total ${strings.currency}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = TotalRose,
                        fontSize = 13.sp
                    )
                    IconButton(onClick = onCheckout, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = strings.checkoutTitle,
                            tint = CrimsonStop,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else {
                Text(
                    text = strings.readyToPlay,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onPowerOn,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("compact_power_on_${station.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.PowerSettingsNew,
                        contentDescription = strings.powerOn,
                        tint = EmeraldBright,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onPowerOff,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("compact_power_off_${station.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.PowerOff,
                        contentDescription = strings.powerOff,
                        tint = Color(0xFFF87171),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onOpenMonitor,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("compact_view_screen_${station.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Tv,
                        contentDescription = strings.viewScreenAction,
                        tint = AccentPurpleLight,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun StatusBadgePill(status: StationStatus) {
    val strings = LocalAppStrings.current
    val (label, color, bg) = when (status) {
        StationStatus.ACTIVE -> Triple(strings.statusActive, EmeraldBright, Color(0x2910B981))
        StationStatus.PAUSED -> Triple(strings.statusPaused, AmberBright, Color(0x2EF59E0B))
        StationStatus.AVAILABLE -> Triple(strings.statusAvailable, SoftPillText, ObsidianElevated)
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, color.copy(alpha = 0.65f))
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            color = color,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun EmptyStationsCard(
    onAddStation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, SurfaceBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.SportsEsports,
                    contentDescription = null,
                    tint = AccentPurpleLight,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = strings.emptyStationsTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = strings.emptyStationsDesc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = onAddStation,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPurple),
                    modifier = Modifier.testTag("empty_add_station_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.addStationTitle)
                }
            }
        }
    }
}
