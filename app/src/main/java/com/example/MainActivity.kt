package com.example

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.firebase.authStateFlow
import com.example.core.firebase.signOutUser
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.ArabicStrings
import com.example.core.i18n.FrenchStrings
import com.example.core.i18n.LocalAppStrings
import com.example.hardware.ChiakiNativeBridge
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CrownGamingApp
import com.example.ui.theme.AmberPause
import com.example.ui.theme.CrownGamingTheme
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            CrownGamingTheme {
                AppRoot()
            }
        }
    }
}

@Composable
private fun AppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var preAuthLanguage by remember { mutableStateOf(AppLanguage.ARABIC) }

    // Safely resolve FirebaseAuth without crashing if this APK was built in CI without google-services.json
    val firebaseAuth = remember(context) {
        runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            if (FirebaseApp.getApps(context).isNotEmpty()) {
                Firebase.auth
            } else {
                null
            }
        }.getOrNull()
    }

    if (firebaseAuth == null) {
        val strings = if (preAuthLanguage == AppLanguage.FRENCH) FrenchStrings else ArabicStrings
        CompositionLocalProvider(
            LocalAppStrings provides strings,
            LocalLayoutDirection provides preAuthLanguage.layoutDirection
        ) {
            FirebaseConfigMissingScreen(
                language = preAuthLanguage,
                onToggleLanguage = {
                    preAuthLanguage = if (preAuthLanguage == AppLanguage.ARABIC) {
                        AppLanguage.FRENCH
                    } else {
                        AppLanguage.ARABIC
                    }
                }
            )
        }
        return
    }

    val currentUser by firebaseAuth.authStateFlow().collectAsStateWithLifecycle(initialValue = firebaseAuth.currentUser)
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val user = currentUser
    if (user == null) {
        val strings = if (preAuthLanguage == AppLanguage.FRENCH) FrenchStrings else ArabicStrings
        CompositionLocalProvider(
            LocalAppStrings provides strings,
            LocalLayoutDirection provides preAuthLanguage.layoutDirection
        ) {
            AuthScreen(
                language = preAuthLanguage,
                onToggleLanguage = {
                    preAuthLanguage = if (preAuthLanguage == AppLanguage.ARABIC) {
                        AppLanguage.FRENCH
                    } else {
                        AppLanguage.ARABIC
                    }
                },
                onAuthSuccess = { /* AuthStateListener drives navigation reactively */ }
            )
        }
    } else {
        key(user.uid) {
            CrownGamingApp(
                currentUserId = user.uid,
                userEmail = user.email,
                onSignOut = {
                    signOutUser(credentialManager = credentialManager, scope = scope)
                }
            )
        }
    }
}

@Composable
private fun FirebaseConfigMissingScreen(
    language: AppLanguage,
    onToggleLanguage: () -> Unit
) {
    val isFrench = language == AppLanguage.FRENCH
    val nativeLoaded = remember { ChiakiNativeBridge.isNativeLibraryLoaded }
    val nativeError = remember { ChiakiNativeBridge.nativeLoadError }
    val abis = remember { Build.SUPPORTED_ABIS.joinToString(", ") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        ComposeColor(0xFF1A1038),
                        ObsidianBackground,
                        ObsidianBackground
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        OutlinedButton(
            onClick = onToggleLanguage,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, SurfaceBorder),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = SurfaceCard.copy(alpha = 0.8f),
                contentColor = TextPrimary
            ),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
                .testTag("missing_firebase_language_button")
        ) {
            Icon(
                imageVector = Icons.Default.Language,
                contentDescription = "Language",
                modifier = Modifier.size(18.dp),
                tint = NeonViolet
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isFrench) "AR" else "FR",
                style = MaterialTheme.typography.labelLarge
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 72.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = Icons.Default.CloudOff,
                contentDescription = null,
                tint = AmberPause,
                modifier = Modifier.size(56.dp)
            )

            Text(
                text = "CROWN GAMING",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )

            Text(
                text = if (isFrench) {
                    "Configuration Firebase manquante dans cet APK"
                } else {
                    "ملف إعداد Firebase غير مدمج في نسخة الـ APK هذه"
                },
                style = MaterialTheme.typography.titleMedium,
                color = AmberPause,
                textAlign = TextAlign.Center
            )

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SurfaceCard,
                border = BorderStroke(1.dp, SurfaceBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (isFrench) {
                            "Cet APK a été compilé sur GitHub Actions sans le fichier app/google-services.json. Pour activer Google Sign-In et Firestore :"
                        } else {
                            "تم بناء هذا التطبيق على GitHub Actions بدون ملف app/google-services.json، لذلك لم يتمكن التطبيق من تشغيل تسجيل الدخول وقاعدة البيانات. للحل:"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )

                    Text(
                        text = if (isFrench) {
                            "1. Ajoutez le secret GOOGLE_SERVICES_JSON_BASE64 dans GitHub (Settings → Secrets → Actions) ou placez app/google-services.json dans le dépôt.\n2. Relancez le workflow GitHub Actions et installez le nouvel APK."
                        } else {
                            "1. أضف ملف app/google-services.json داخل المستودع أو أضف محتواه مشفراً بصيغة Base64 في GitHub Secrets باسم GOOGLE_SERVICES_JSON_BASE64.\n2. أعد تشغيل البناء في GitHub Actions ثم ثبّت ملف APK الجديد."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                }
            }

            // Native engine diagnostic card so user immediately sees libchiaki_jni.so health on their device
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceCard,
                border = BorderStroke(
                    1.dp,
                    if (nativeLoaded) EmeraldActive.copy(alpha = 0.5f) else AmberPause.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (nativeLoaded) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = if (nativeLoaded) EmeraldActive else AmberPause,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (nativeLoaded) {
                                if (isFrench) "Moteur natif Chiaki (PS4/PS5) chargé ✓" else "محرك Chiaki الأصلي (PS4/PS5) يعمل بنجاح ✓"
                            } else {
                                if (isFrench) "Moteur natif Chiaki non chargé" else "محرك Chiaki الأصلي غير محمّل"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = if (nativeLoaded) EmeraldActive else AmberPause
                        )
                    }
                    Text(
                        text = "CPU ABIs: $abis",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextMuted
                    )
                    if (!nativeLoaded && !nativeError.isNullOrBlank()) {
                        Text(
                            text = nativeError,
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}
