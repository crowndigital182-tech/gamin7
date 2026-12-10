package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.i18n.LocalAppStrings
import com.example.core.model.ConsolePlatform
import com.example.ui.theme.AmberPause
import com.example.ui.theme.AmberPauseBg
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.EmeraldActiveBg
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.NeonVioletBright
import com.example.ui.theme.NeonVioletContainer
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.PlatformPs4Indigo
import com.example.ui.theme.PlatformPs5Blue
import com.example.ui.theme.PlatformXboxGreen
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private data class GuideStep(
    val number: Int,
    val title: String,
    val menuPath: String,
    val description: String
)

/**
 * Interactive bilingual (Arabic / French) Setup Guide Modal for PS5, PS4, and Xbox.
 * Explains exact TV console settings, 1-time pairing steps, and which fields are filled automatically.
 */
@Composable
fun ConsoleSetupGuideDialog(
    initialPlatform: ConsolePlatform = ConsolePlatform.PS5,
    showStartPairingAction: Boolean = false,
    onStartPairing: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isArabic = strings.isArabic
    var selectedPlatform by remember(initialPlatform) { mutableStateOf(initialPlatform) }

    val accentColor = when (selectedPlatform) {
        ConsolePlatform.PS5 -> PlatformPs5Blue
        ConsolePlatform.PS4 -> PlatformPs4Indigo
        ConsolePlatform.XBOX -> PlatformXboxGreen
    }

    val steps = remember(selectedPlatform, isArabic) {
        buildGuideSteps(selectedPlatform, isArabic)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = ObsidianBackground,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(accentColor.copy(alpha = 0.14f), ObsidianBackground, ObsidianBackground)
                        )
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                                contentDescription = null,
                                tint = accentColor
                            )
                        }
                        Column {
                            Text(
                                text = strings.setupGuideTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = strings.setupGuideSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("setup_guide_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = strings.close,
                            tint = TextPrimary
                        )
                    }
                }

                // Platform selector tabs: PS5 | PS4 | XBOX
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ConsolePlatform.entries.forEach { platform ->
                        val isSelected = selectedPlatform == platform
                        val tabColor = when (platform) {
                            ConsolePlatform.PS5 -> PlatformPs5Blue
                            ConsolePlatform.PS4 -> PlatformPs4Indigo
                            ConsolePlatform.XBOX -> PlatformXboxGreen
                        }
                        Surface(
                            onClick = { selectedPlatform = platform },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) tabColor.copy(alpha = 0.22f) else SurfaceCard,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) tabColor else SurfaceBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("setup_guide_tab_${platform.code.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = platform.code,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) tabColor else TextSecondary
                                )
                            }
                        }
                    }
                }

                // Scrollable body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Numbered Step Cards
                    steps.forEach { step ->
                        GuideStepCard(step = step, accentColor = accentColor)
                    }

                    // Helpful external links for getting PSN Account ID (Base64) in 1 minute on mobile
                    if (selectedPlatform == ConsolePlatform.PS5 || selectedPlatform == ConsolePlatform.PS4) {
                        HelpfulPsnLinksCard(isArabic = isArabic, accentColor = accentColor)
                    }

                    // What is automatic (zero manual technical codes!)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = EmeraldActiveBg,
                        border = BorderStroke(1.dp, EmeraldActive.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = EmeraldActive,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isArabic) "ما يجلبُه التطبيق تلقائياً (لا تكتبه يدوياً):" else "Rempli automatiquement (rien à saisir) :",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldActive
                                )
                            }
                            Text(
                                text = if (isArabic) {
                                    when (selectedPlatform) {
                                        ConsolePlatform.PS5, ConsolePlatform.PS4 ->
                                            "• عنوان IP و MAC عبر «بحث تلقائي في الشبكة».\n• معرّف PSN Account ID عبر زر تسجيل دخول PlayStation.\n• مفاتيح RP-Key و Credential تُحفظ تلقائياً بعد إدخال الـ PIN لمرة واحدة."
                                        ConsolePlatform.XBOX ->
                                            "• قائمة أجهزة Xbox ومعرّف Xbox Live ID تُجلب تلقائياً بعد تسجيل دخول Microsoft.\n• لا يوجد رمز PIN، وتُحفظ الجلسة مشفّرةً على هاتفك وتتجدد تلقائياً."
                                    }
                                } else {
                                    when (selectedPlatform) {
                                        ConsolePlatform.PS5, ConsolePlatform.PS4 ->
                                            "• IP et MAC via le Scan LAN automatique.\n• PSN Account ID via le bouton Connexion PlayStation.\n• Clés RP-Key et Credential enregistrées automatiquement après le PIN."
                                        ConsolePlatform.XBOX ->
                                            "• Liste des consoles Xbox et Xbox Live ID récupérés après connexion Microsoft.\n• Aucun PIN requis ; jeton chiffré et renouvelé automatiquement."
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                        }
                    }

                    // What works once paired
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SurfaceCard,
                        border = BorderStroke(1.dp, SurfaceBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (isArabic) "الوظائف التي تعمل مباشرة بعد الاقتران:" else "Fonctions actives après l'association :",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FeatureChip(
                                    icon = Icons.Default.Tv,
                                    label = if (isArabic) "مشاهدة الشاشة" else "Écran + Audio",
                                    tint = EmeraldActive,
                                    modifier = Modifier.weight(1f)
                                )
                                FeatureChip(
                                    icon = Icons.Default.SportsEsports,
                                    label = if (isArabic) "يد تحكم كاملة" else "Manette tactile",
                                    tint = NeonVioletBright,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FeatureChip(
                                    icon = Icons.Default.PowerSettingsNew,
                                    label = if (isArabic) "إشعال / إيقاظ" else "Réveil LAN",
                                    tint = PlatformPs5Blue,
                                    modifier = Modifier.weight(1f)
                                )
                                FeatureChip(
                                    icon = Icons.Default.Bedtime,
                                    label = if (isArabic) "وضع السكون" else "Mode Repos",
                                    tint = AmberPause,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Multi-console lounge tip
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ObsidianElevated,
                        border = BorderStroke(1.dp, NeonVioletBright.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isArabic) {
                                "نصيحة لأصحاب الصالات: يمكنك وضع نفس حساب PSN (أو Microsoft لأجهزة Xbox) كحساب إدارة ثانوي على جميع أجهزة الصالة، وبذلك تربط كل الأجهزة بسرعة من هاتفك. حقول القابس الذكي ورابط البث اختيارية تماماً واتركها فارغة."
                            } else {
                                "Astuce salle de jeu : utilisez un même compte PSN (ou Microsoft pour Xbox) comme profil secondaire sur vos consoles pour toutes les associer rapidement. Les URLs Prise TV et Flux externe sont entièrement optionnelles."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Bottom action bar
                if (showStartPairingAction && onStartPairing != null) {
                    Button(
                        onClick = {
                            onDismiss()
                            onStartPairing()
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = if (selectedPlatform == ConsolePlatform.XBOX) Color(0xFF042219) else Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("setup_guide_start_pairing_button")
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.setupGuideStartNow, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonViolet,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("setup_guide_done_button")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isArabic) "فهمت، لنبدأ" else "Compris, commencer",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact inline onboarding banner shown inside ScreenControlModal whenever a station is NOT yet paired/linked.
 * Disappears automatically once paired so daily operation stays uncluttered.
 */
@Composable
fun InlineSetupGuideCard(
    platform: ConsolePlatform,
    onOpenFullGuide: () -> Unit,
    onStartPairing: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isArabic = strings.isArabic
    val accent = when (platform) {
        ConsolePlatform.PS5 -> PlatformPs5Blue
        ConsolePlatform.PS4 -> PlatformPs4Indigo
        ConsolePlatform.XBOX -> PlatformXboxGreen
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AmberPauseBg,
        border = BorderStroke(1.dp, AmberPause.copy(alpha = 0.6f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                    contentDescription = null,
                    tint = AmberPause,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (isArabic) {
                        "خطوات تشغيل ${platform.code} (مرة واحدة فقط)"
                    } else {
                        "Configuration ${platform.code} (1 seule fois)"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = AmberPause
                )
            }

            Text(
                text = when (platform) {
                    ConsolePlatform.PS5 -> if (isArabic) {
                        "1. على PS5: الإعدادات ← النظام ← اللعب عن بُعد ← ربط جهاز (تظهر 8 أرقام PIN).\n2. اضغط «اقتران الآن» ← سجّل دخول PlayStation لجلب المعرّف تلقائياً ← أدخل الـ 8 أرقام.\n3. بعدها يعمل البث، اليد، الإيقاظ ووضع السكون مباشرة!"
                    } else {
                        "1. Sur PS5 : Paramètres → Système → Lecture à distance → Associer (code PIN 8 chiffres).\n2. Touchez « Associer » → Connexion PlayStation auto → saisissez le PIN.\n3. Écran, manette, réveil et mode repos fonctionnent aussitôt !"
                    }
                    ConsolePlatform.PS4 -> if (isArabic) {
                        "1. على PS4: الإعدادات ← إعدادات الاتصال باللعب عن بُعد ← إضافة جهاز (8 أرقام PIN).\n2. اضغط «اقتران الآن» ← سجّل دخول PlayStation ← أدخل الـ 8 أرقام.\n3. بعدها يعمل البث، اليد، الإيقاظ ووضع السكون مباشرة!"
                    } else {
                        "1. Sur PS4 : Paramètres → Paramètres de connexion Lecture à distance → Ajouter un périphérique.\n2. Touchez « Associer » → Connexion PlayStation auto → saisissez le PIN.\n3. Écran, manette, réveil et mode repos fonctionnent aussitôt !"
                    }
                    ConsolePlatform.XBOX -> if (isArabic) {
                        "1. على Xbox: الإعدادات ← الأجهزة والاتصالات ← الميزات عن بُعد ← فعّلها + اختر وضع السكون (Sleep).\n2. اضغط «ربط الآن» وسجّل بحساب Microsoft الموجود على Xbox ثم اختر جهازك.\n3. بعدها يعمل البث، اليد، الإيقاظ ووضع النوم مباشرة!"
                    } else {
                        "1. Sur Xbox : Paramètres → Appareils et connexions → Fonctionnalités à distance (activé + mode Veille).\n2. Touchez « Associer » et connectez le compte Microsoft de la Xbox.\n3. Écran, manette, réveil et veille fonctionnent aussitôt !"
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenFullGuide,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AmberPause.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("inline_open_setup_guide_button")
                ) {
                    Text(
                        text = strings.setupGuideAction,
                        color = AmberPause,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = onStartPairing,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = if (platform == ConsolePlatform.XBOX) Color(0xFF042219) else Color.White
                    ),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(48.dp)
                        .testTag("inline_start_pairing_button")
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.setupGuideStartNow,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun GuideStepCard(
    step: GuideStep,
    accentColor: Color
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SurfaceCard,
        border = BorderStroke(1.dp, SurfaceBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = step.number.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                }
                Text(
                    text = step.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            }

            if (step.menuPath.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ObsidianElevated,
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = step.menuPath,
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            Text(
                text = step.description,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun FeatureChip(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ObsidianElevated,
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HelpfulPsnLinksCard(
    isArabic: Boolean,
    accentColor: Color
) {
    val context = LocalContext.current

    fun openExternalHttps(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SurfaceCard,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.OpenInBrowser,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (isArabic) {
                        "روابط مفيدة لجلب PSN Account ID (Base64) بالهاتف في دقيقة"
                    } else {
                        "Liens utiles — Obtenir votre PSN Account ID (Base64) sur mobile"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            }

            // Method 1: FlipScreen Games (passwordless by Online ID)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ObsidianElevated,
                border = BorderStroke(1.dp, EmeraldActive.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isArabic) {
                            "الطريقة 1 (الأسرع — بدون كلمة مرور): FlipScreen Games"
                        } else {
                            "Méthode 1 (Sans mot de passe) : FlipScreen Games"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldActive
                    )
                    Text(
                        text = if (isArabic) {
                            "1. افتح الموقع واكتب اسم حسابك الظاهر في البلايستيشن (Online ID) واضغط Submit.\n2. انسخ الكود تحت «Encoded ID (for Chiaki)» وألصقه مباشرة في التطبيق.\nملاحظة: يجب أن يكون خيار البحث عن حسابك في خصوصية البلايستيشن مضبوطاً على Anyone."
                        } else {
                            "1. Ouvrez le site, saisissez votre pseudo PSN (Online ID) et cliquez sur Submit.\n2. Copiez le code « Encoded ID (for Chiaki) » et collez-le dans l'application.\nNote : la confidentialité de recherche PSN doit autoriser « Tout le monde »."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Button(
                        onClick = { openExternalHttps(PSN_FLIPSCREEN_URL) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldActive,
                            contentColor = Color(0xFF042219)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("guide_open_flipscreen_button")
                    ) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isArabic) "فتح FlipScreen PSN Finder (بدون باسورد)" else "Ouvrir FlipScreen PSN Finder",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Method 2: PyroSoft (if profile is private)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ObsidianElevated,
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isArabic) {
                            "الطريقة 2 (إذا كان الحساب خاصاً أو لم يظهر): PyroSoft"
                        } else {
                            "Méthode 2 (Si le profil est privé) : PyroSoft"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                    Text(
                        text = if (isArabic) {
                            "1. اضغط Sign in with PlayStation وسجّل دخولك في صفحة سوني الرسمية.\n2. ستظهر صفحة بيضاء مكتوب فيها redirect — انسخ رابطها الكامل من شريط العنوان.\n3. ارجع لموقع PyroSoft، الصق الرابط في الخانة الثانية واضغط Get my Account ID ليعطيك كود Base64 جاهزاً للنسخ."
                        } else {
                            "1. Touchez Sign in with PlayStation pour vous connecter sur le portail officiel Sony.\n2. Copiez l'URL complète de la page blanche « redirect ».\n3. Revenez sur PyroSoft, collez l'URL et touchez Get my Account ID pour copier le code Base64."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedButton(
                        onClick = { openExternalHttps(PSN_PYROSOFT_URL) },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, accentColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("guide_open_pyrosoft_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.OpenInBrowser,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isArabic) "فتح PyroSoft PSN Account ID Finder" else "Ouvrir PyroSoft PSN Finder",
                            color = accentColor,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

const val PSN_FLIPSCREEN_URL = "https://psn.flipscreen.games/"
const val PSN_PYROSOFT_URL = "https://pyrosoft.pro/psnid/"

private fun buildGuideSteps(platform: ConsolePlatform, isArabic: Boolean): List<GuideStep> {
    return when (platform) {
        ConsolePlatform.PS5 -> if (isArabic) {
            listOf(
                GuideStep(
                    number = 1,
                    title = "فعّل اللعب عن بُعد على PS5",
                    menuPath = "الإعدادات (Settings) ← النظام (System) ← اللعب عن بُعد (Remote Play)",
                    description = "فعّل خيار «تمكين اللعب عن بُعد (Enable Remote Play)». تأكد أن الهاتف و PS5 متصلان بنفس شبكة Wi-Fi."
                ),
                GuideStep(
                    number = 2,
                    title = "فعّل الإيقاظ من وضع السكون",
                    menuPath = "الإعدادات ← النظام ← توفير الطاقة (Power Saving) ← الميزات في وضع السكون",
                    description = "فعّل «البقاء متصلاً بالإنترنت» و«تمكين تشغيل PS5 من الشبكة» حتى يعمل زر الإشعال/الإيقاظ وهو في وضع السكون."
                ),
                GuideStep(
                    number = 3,
                    title = "أظهر رمز PIN واقرن داخل التطبيق",
                    menuPath = "الإعدادات ← النظام ← اللعب عن بُعد ← ربط جهاز (Link Device)",
                    description = "ستظهر 8 أرقام PIN على شاشة الـ PS5. داخل التطبيق افتح «الشاشة ← اقتران الجهاز»، اجلب معرّف PSN Account ID (عبر الروابط أسفله أو زر تسجيل الدخول) ثم أدخل الـ 8 أرقام."
                )
            )
        } else {
            listOf(
                GuideStep(
                    number = 1,
                    title = "Activer la Lecture à distance sur PS5",
                    menuPath = "Paramètres → Système → Lecture à distance (Remote Play)",
                    description = "Activez « Activer la Lecture à distance ». Vérifiez que le téléphone et la PS5 sont sur le même Wi-Fi."
                ),
                GuideStep(
                    number = 2,
                    title = "Autoriser le réveil en Mode Repos",
                    menuPath = "Paramètres → Système → Gestion de l'alimentation → Mode repos",
                    description = "Activez « Rester connecté à Internet » et « Autoriser l'activation de la PS5 depuis le réseau »."
                ),
                GuideStep(
                    number = 3,
                    title = "Afficher le PIN et associer dans l'app",
                    menuPath = "Paramètres → Système → Lecture à distance → Associer un appareil",
                    description = "Un code PIN à 8 chiffres s'affiche sur la PS5. Dans l'app : Écran → Associer → récupérez votre PSN Account ID (liens ci-dessous ou connexion auto) → saisissez les 8 chiffres."
                )
            )
        }

        ConsolePlatform.PS4 -> if (isArabic) {
            listOf(
                GuideStep(
                    number = 1,
                    title = "فعّل اللعب عن بُعد على PS4",
                    menuPath = "الإعدادات (Settings) ← إعدادات الاتصال باللعب عن بُعد (Remote Play)",
                    description = "فعّل «تمكين اللعب عن بُعد (Enable Remote Play)» وتأكد من اتصال الهاتف و PS4 بنفس شبكة Wi-Fi."
                ),
                GuideStep(
                    number = 2,
                    title = "فعّل الإيقاظ في وضع السكون",
                    menuPath = "الإعدادات ← إعدادات توفير الطاقة ← ضبط الميزات المتوفرة في وضع السكون",
                    description = "فعّل «البقاء متصلاً بالإنترنت» و«تمكين تشغيل PS4 من الشبكة»."
                ),
                GuideStep(
                    number = 3,
                    title = "أظهر رمز PIN (8 أرقام) واقرن",
                    menuPath = "إعدادات الاتصال باللعب عن بُعد ← إضافة جهاز (Add Device)",
                    description = "في التطبيق افتح «الشاشة ← اقتران الجهاز»، اجلب معرّف PSN Account ID (عبر الروابط أسفله أو تسجيل الدخول)، ثم اكتب الـ 8 أرقام الظاهرة على شاشة الـ PS4."
                )
            )
        } else {
            listOf(
                GuideStep(
                    number = 1,
                    title = "Activer la Lecture à distance sur PS4",
                    menuPath = "Paramètres → Paramètres de connexion de la Lecture à distance",
                    description = "Cochez « Activer la Lecture à distance » sur le même réseau Wi-Fi que votre téléphone."
                ),
                GuideStep(
                    number = 2,
                    title = "Autoriser le réveil depuis le Mode Repos",
                    menuPath = "Paramètres → Gestion de l'alimentation → Fonctions en mode repos",
                    description = "Cochez « Rester connecté à Internet » et « Autoriser l'allumage de la PS4 depuis le réseau »."
                ),
                GuideStep(
                    number = 3,
                    title = "Code PIN à 8 chiffres & association",
                    menuPath = "Paramètres de connexion Lecture à distance → Ajouter un périphérique",
                    description = "Dans l'app : Écran → Associer → récupérez votre PSN Account ID (liens ci-dessous ou connexion auto) → saisissez les 8 chiffres affichés."
                )
            )
        }

        ConsolePlatform.XBOX -> if (isArabic) {
            listOf(
                GuideStep(
                    number = 1,
                    title = "فعّل الميزات عن بُعد على Xbox",
                    menuPath = "الإعدادات (Settings) ← الأجهزة والاتصالات (Devices & connections) ← الميزات عن بُعد",
                    description = "فعّل «تمكين الميزات عن بُعد (Enable remote features)» — يعمل على Xbox One و Series S و Series X (لا يعمل على Xbox 360 القديم)."
                ),
                GuideStep(
                    number = 2,
                    title = "فعّل وضع السكون (Sleep)",
                    menuPath = "الإعدادات ← عام (General) ← خيارات الطاقة (Power options)",
                    description = "اختر «وضع السكون (Sleep)» بدلاً من إيقاف التشغيل الكامل ليتمكن التطبيق من إيقاظ Xbox عبر الشبكة."
                ),
                GuideStep(
                    number = 3,
                    title = "اربط حساب Microsoft داخل التطبيق",
                    menuPath = "الشاشة ← ربط حساب Xbox ← تسجيل الدخول بحساب Microsoft",
                    description = "سجّل بنفس حساب Microsoft الموجود على Xbox وستظهر أجهزتك تلقائياً لاختيارها بضغطة زر (بدون PIN)."
                )
            )
        } else {
            listOf(
                GuideStep(
                    number = 1,
                    title = "Activer les fonctionnalités à distance",
                    menuPath = "Paramètres → Appareils et connexions → Fonctionnalités à distance",
                    description = "Activez « Activer les fonctionnalités à distance » (compatible Xbox One, Series S et Series X ; non pris en charge sur Xbox 360)."
                ),
                GuideStep(
                    number = 2,
                    title = "Activer le mode Veille (Sleep)",
                    menuPath = "Paramètres → Général → Options d'alimentation",
                    description = "Sélectionnez « Veille (Sleep) » pour permettre le réveil à distance via le Wi-Fi."
                ),
                GuideStep(
                    number = 3,
                    title = "Connecter le compte Microsoft dans l'app",
                    menuPath = "Écran → Lier compte Xbox → Connexion Microsoft",
                    description = "Connectez le compte Microsoft de la console, puis sélectionnez votre Xbox en un clic (aucun PIN)."
                )
            )
        }
    }
}
