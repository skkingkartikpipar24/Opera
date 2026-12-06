package ai.jarvis.app.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.AutoMode
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import ai.jarvis.app.ui.components.VoiceEnrollmentDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.jarvis.app.data.profile.UserProfileManager
import ai.jarvis.app.gemini.GeminiKeyInfo
import ai.jarvis.app.gemini.GeminiKeyRotationManager
import ai.jarvis.app.gemini.GeminiKeyStatus
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService
import ai.jarvis.app.service.voice.JarvisVoiceManager
import ai.jarvis.app.ui.components.StatusBadge
import ai.jarvis.app.ui.theme.AccentSilverCyan
import ai.jarvis.app.ui.theme.ObsidianBackground
import ai.jarvis.app.ui.theme.ObsidianBorder
import ai.jarvis.app.ui.theme.ObsidianElevated
import ai.jarvis.app.ui.theme.ObsidianSurface
import ai.jarvis.app.ui.theme.TelemetryActive
import ai.jarvis.app.ui.theme.TelemetryAlert
import ai.jarvis.app.ui.theme.TelemetryWarning
import ai.jarvis.app.ui.theme.TextMuted
import ai.jarvis.app.ui.theme.TextPrimary
import ai.jarvis.app.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    keyManager: GeminiKeyRotationManager,
    profileManager: UserProfileManager,
    voiceManager: JarvisVoiceManager? = null,
    onClose: () -> Unit = {},
    onNavigateToPermissions: () -> Unit = {},
    onNavigateToPrivacy: () -> Unit = {},
    onClearChatHistory: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scrollState = rememberScrollState()

    // Gemini API Key state
    var newKeyInput by remember { mutableStateOf("") }
    var keyListState by remember { mutableStateOf(keyManager.getAllKeys()) }
    var selectedModel by remember { mutableStateOf(keyManager.getSelectedModel()) }

    // User Profile state
    val profile = remember { profileManager.getProfile() }
    var userNameInput by remember { mutableStateOf(profile.userName) }
    var selectedLanguage by remember { mutableStateOf(profile.preferredLanguage) }
    var selectedStyle by remember { mutableStateOf(profile.speakingStyle) }
    var selectedVoicePref by remember { mutableStateOf(profile.voiceResponsePreference) }

    // Step 09 Companion & Autonomy state
    val voiceProfileRepo = remember { ai.jarvis.app.voice.VoiceProfileRepository(context) }
    val multiSpeakerRepo = remember { ai.jarvis.app.voice.multispeaker.MultiVoiceProfileRepository(context) }
    var speakerProfiles by remember { mutableStateOf(multiSpeakerRepo.getAllProfiles()) }
    val privacyFilter = remember { ai.jarvis.app.awareness.ContextPrivacyFilter(context) }

    var highAutonomyMode by remember { mutableStateOf(profile.highAutonomyMode) }
    var wakePhraseEnabled by remember { mutableStateOf(profile.wakePhraseEnabled) }
    var registeredSpeakerOnly by remember { mutableStateOf(voiceProfileRepo.isRegisteredSpeakerOnly()) }
    var isVoiceEnrolled by remember { mutableStateOf(voiceProfileRepo.isEnrolled()) }
    var screenAwarenessEnabled by remember { mutableStateOf(profile.screenAwarenessEnabled) }
    var isAwarenessPaused by remember { mutableStateOf(privacyFilter.isAwarenessPaused()) }
    var notificationAwarenessEnabled by remember { mutableStateOf(profile.notificationAwarenessEnabled) }
    val coroutineScope = rememberCoroutineScope()
    var proactiveAssistanceEnabled by remember { mutableStateOf(profile.proactiveAssistanceEnabled) }
    var floatingBubbleEnabled by remember { mutableStateOf(profile.floatingBubbleEnabled) }
    var emergencyStopTriggered by remember { mutableStateOf(false) }
    var showVoiceEnrollmentDialog by remember { mutableStateOf(false) }
    var dualAudioEnabled by remember { mutableStateOf(true) }
    var diagnosticReport by remember { mutableStateOf<ai.jarvis.app.voice.dualaudio.AudioSystemDiagnosticReport?>(null) }
    var environmentalAudioEnabled by remember { mutableStateOf(true) }
    val envAudioEngine = remember { ai.jarvis.app.voice.environmental.EnvironmentalAudioAwarenessEngine.getInstance(context) }
    val envAudioState by envAudioEngine.audioState.collectAsState()
    var ambientSampleReport by remember { mutableStateOf<ai.jarvis.app.voice.environmental.EnvironmentalAudioState?>(null) }
    var isSamplingAmbient by remember { mutableStateOf(false) }

    // Step 13.11: Device Intelligence & Native Actions
    val deviceEngine = remember { ai.jarvis.app.device.intelligence.CompleteDeviceIntelligenceEngine.getInstance(context) }
    val deviceProfile by deviceEngine.deviceProfile.collectAsState()
    val liveDeviceStateEngine = remember { ai.jarvis.app.device.intelligence.LiveDeviceStateEngine.getInstance(context) }
    val liveDeviceState by liveDeviceStateEngine.liveState.collectAsState()
    val dynamicApps by deviceEngine.appRegistry.installedApps.collectAsState()
    var deviceDiagResult by remember { mutableStateOf<String?>(null) }

    // Step 11 Personality & Game Companion state
    val personalityEngine = remember { ai.jarvis.app.personality.PersonalityEngine(context) }
    val proactiveEngine = remember { ai.jarvis.app.personality.ProactiveConversationEngine(context) }
    var proactiveConvEnabled by remember { mutableStateOf(proactiveEngine.isEnabled()) }
    var isSilenced by remember { mutableStateOf(proactiveEngine.isSilenced()) }
    val personalityState = remember { personalityEngine.getPersonalityState() }

    // Hyper-Realistic Expressive Voice state
    var expressiveVoiceEnabled by remember { mutableStateOf(voiceManager?.isExpressiveVoiceEnabled() ?: true) }
    var expressiveVoiceName by remember { mutableStateOf(voiceManager?.getExpressiveVoiceName() ?: "Aoede") }
    var testVoiceStatus by remember { mutableStateOf<String?>(null) }
    var speechRate by remember { mutableFloatStateOf(1.0f) }

        // Opera Design Studio States
    var transparentBoxEnabled by remember { mutableStateOf(profile.transparentBoxEnabled) }
    var transparentBoxOpacity by remember { mutableFloatStateOf(profile.transparentBoxOpacity) }
    var transparentBoxColor by remember { mutableStateOf(profile.transparentBoxColor) }
    var transparentBoxPos by remember { mutableStateOf(profile.transparentBoxPosition) }
    var operaPersonality by remember { mutableStateOf(profile.operaPersonality) }
    var voiceSpeedVal by remember { mutableFloatStateOf(profile.voiceSpeed) }
    var voicePitchVal by remember { mutableFloatStateOf(profile.voicePitch) }
    var previewHudStatus by remember { mutableStateOf<String?>(null) }
    var customPersonalityPromptInput by remember { mutableStateOf(profile.customPersonalityPrompt) }
    var promptSavedStatus by remember { mutableStateOf<String?>(if (profile.customPersonalityPrompt.isBlank()) "Mandatory: Enter custom personality to use Opera" else null) }
    
        // App Icon Customizer state
    val contextForAppIcon = LocalContext.current
    val packageManager = contextForAppIcon.packageManager
    val componentNameDefault = remember { android.content.ComponentName(contextForAppIcon, "ai.jarvis.app.MainActivity") }
    val componentNamePurple = remember { android.content.ComponentName(contextForAppIcon, "ai.jarvis.app.MainActivityAliasPurple") }
    val componentNameObsidian = remember { android.content.ComponentName(contextForAppIcon, "ai.jarvis.app.MainActivityAliasObsidian") }
    val componentNameNeon = remember { android.content.ComponentName(contextForAppIcon, "ai.jarvis.app.MainActivityAliasNeon") }
    var currentAppIconChoice by remember {
        mutableStateOf(
            when (packageManager.getComponentEnabledSetting(componentNamePurple)) {
                android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> "Purple"
                else -> when (packageManager.getComponentEnabledSetting(componentNameObsidian)) {
                    android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> "Obsidian"
                    else -> when (packageManager.getComponentEnabledSetting(componentNameNeon)) {
                        android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> "Neon"
                        else -> "Default"
                    }
                }
            }
        )
    }

    // Background & System state
    var backgroundKeepAlive by remember { mutableStateOf(true) }
    var cameraVisionEnabled by remember { mutableStateOf(true) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBackground)
            .verticalScroll(scrollState)
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        // Top Bar: System Header & Dismiss Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "OPERA AI SYSTEM & DESIGN STUDIO",
                    color = TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.SansSerif,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Complete Personality, Live Transparent HUD & Voice Customization",
                    color = TextMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(ObsidianElevated)
                    .border(1.dp, ObsidianBorder, CircleShape)
                    .clickable { onClose() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Close",
                    tint = AccentSilverCyan,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // App Logo / Icon Customizer Section
        SettingsCard {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "APP LOGO & ICON THEME",
                            color = AccentSilverCyan,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Choose your preferred home screen app icon style",
                            color = TextMuted,
                            fontSize = 11.sp
                        )
                    }
                    Text(
                        text = currentAppIconChoice,
                        color = AccentSilverCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                val iconOptions = listOf("Default", "Purple", "Obsidian", "Neon")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    iconOptions.forEach { option ->
                        val isSelected = currentAppIconChoice == option
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) AccentSilverCyan.copy(alpha = 0.25f) else ObsidianElevated)
                                .border(1.dp, if (isSelected) AccentSilverCyan else ObsidianBorder, RoundedCornerShape(8.dp))
                                .clickable {
                                    currentAppIconChoice = option
                                    try {
                                        val pm = context.packageManager
                                        val defC = android.content.ComponentName(context, "ai.jarvis.app.MainActivity")
                                        val purC = android.content.ComponentName(context, "ai.jarvis.app.MainActivityAliasPurple")
                                        val obsC = android.content.ComponentName(context, "ai.jarvis.app.MainActivityAliasObsidian")
                                        val neoC = android.content.ComponentName(context, "ai.jarvis.app.MainActivityAliasNeon")

                                        pm.setComponentEnabledSetting(defC, android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED, android.content.pm.PackageManager.DONT_KILL_APP)
                                        pm.setComponentEnabledSetting(purC, android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED, android.content.pm.PackageManager.DONT_KILL_APP)
                                        pm.setComponentEnabledSetting(obsC, android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED, android.content.pm.PackageManager.DONT_KILL_APP)
                                        pm.setComponentEnabledSetting(neoC, android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED, android.content.pm.PackageManager.DONT_KILL_APP)

                                        val targetComponent = when (option) {
                                            "Purple" -> purC
                                            "Obsidian" -> obsC
                                            "Neon" -> neoC
                                            else -> defC
                                        }
                                        pm.setComponentEnabledSetting(targetComponent, android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED, android.content.pm.PackageManager.DONT_KILL_APP)
                                    } catch (e: Exception) {
                                        e.printStackTrace()
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = option,
                                color = if (isSelected) TextPrimary else TextMuted,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))



        SettingsCard {
            // 1. Transparent Subtitle Box Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Live Transparent Subtitle Box 💬", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Screen par floating transparent box me likha aayega jo aap bol rahe hain aur jo Opera bolegi.",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }
                Switch(
                    checked = transparentBoxEnabled,
                    onCheckedChange = {
                        transparentBoxEnabled = it
                        profileManager.updateTransparentBox(it, transparentBoxOpacity, transparentBoxColor, transparentBoxPos)
                        if (it && Settings.canDrawOverlays(context)) {
                            try { ai.jarvis.app.floating.FloatingAssistantService.start(context) } catch (_: Exception) {}
                        } else {
                            try { ai.jarvis.app.floating.FloatingAssistantService.stop(context) } catch (_: Exception) {}
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBackground,
                        checkedTrackColor = AccentSilverCyan,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = ObsidianSurface,
                        uncheckedBorderColor = ObsidianBorder
                    )
                )
            }

            if (transparentBoxEnabled) {
                Spacer(modifier = Modifier.height(14.dp))

                // Opacity Slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Glass Transparency (Opacity)", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text(text = "${(transparentBoxOpacity * 100).toInt()}%", color = AccentSilverCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Slider(
                    value = transparentBoxOpacity,
                    onValueChange = {
                        transparentBoxOpacity = it
                        profileManager.updateTransparentBox(transparentBoxEnabled, it, transparentBoxColor, transparentBoxPos)
                    },
                    valueRange = 0.20f..0.95f,
                    colors = SliderDefaults.colors(
                        thumbColor = AccentSilverCyan,
                        activeTrackColor = AccentSilverCyan,
                        inactiveTrackColor = ObsidianBorder
                    )
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Accent Glow Color Selection
                Text(text = "Glow Accent Theme:", color = TextMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))

                val colorOptions = listOf(
                    Pair("Cyan Glow", "#00E5FF"),
                    Pair("Emerald Green", "#10B981"),
                    Pair("Neon Violet", "#A855F7"),
                    Pair("Rose Gold", "#EC4899"),
                    Pair("Obsidian Dark", "#64748B")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    colorOptions.forEach { (cName, hex) ->
                        val isSel = transparentBoxColor == cName
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSel) ObsidianElevated else ObsidianSurface)
                                .border(1.dp, if (isSel) Color(android.graphics.Color.parseColor(hex)) else ObsidianBorder, RoundedCornerShape(8.dp))
                                .clickable {
                                    transparentBoxColor = cName
                                    profileManager.updateTransparentBox(transparentBoxEnabled, transparentBoxOpacity, cName, transparentBoxPos)
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(android.graphics.Color.parseColor(hex))))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(text = cName, color = if (isSel) Color(android.graphics.Color.parseColor(hex)) else TextSecondary, fontSize = 10.sp)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Screen Corner Position Selection
                Text(text = "Default Screen Position:", color = TextMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))

                val positionOptions = listOf("Top Right", "Top Left", "Bottom Right", "Bottom Left")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    positionOptions.forEach { pos ->
                        val isSel = transparentBoxPos == pos
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSel) ObsidianElevated else ObsidianSurface)
                                .border(1.dp, if (isSel) AccentSilverCyan else ObsidianBorder, RoundedCornerShape(8.dp))
                                .clickable {
                                    transparentBoxPos = pos
                                    profileManager.updateTransparentBox(transparentBoxEnabled, transparentBoxOpacity, transparentBoxColor, pos)
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text(text = pos, color = if (isSel) AccentSilverCyan else TextSecondary, fontSize = 10.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Test Live Preview Button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(AccentSilverCyan.copy(alpha = 0.12f))
                        .border(1.dp, AccentSilverCyan, RoundedCornerShape(10.dp))
                        .clickable {
                            if (!Settings.canDrawOverlays(context)) {
                                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                context.startActivity(intent)
                            } else {
                                try { ai.jarvis.app.floating.FloatingAssistantService.start(context) } catch (_: Exception) {}
                                previewHudStatus = "Showing live preview on screen..."
                                ai.jarvis.app.floating.LiveCaptionManager.onUserSpeaking("Namaste Opera! 🌸")
                                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                                    ai.jarvis.app.floating.LiveCaptionManager.onAssistantSpeaking("Haanji Boss! Main screen par transparent box me bol rahi hoon ✨")
                                    previewHudStatus = null
                                }, 1400L)
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Visibility, contentDescription = null, tint = AccentSilverCyan, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = previewHudStatus ?: "✨ Test Live Transparent Subtitle Box on Screen",
                        color = AccentSilverCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 2. Opera Personality Style Presets
            Text(text = "OPERA PERSONALITY & BEHAVIOR STYLE:", color = TextMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))

            val personalityPresets = listOf(
                Pair("Cheerful & Playful 🌸", "Sweet, expressive, warm emojis, witty & friendly companion"),
                Pair("Professional & Direct 💼", "Polite, succinct, crisp, business-ready and efficient"),
                Pair("High-Speed Concierge ⚡", "1-line answers, ultra fast responses, zero fluff"),
                Pair("DeepThink Genius 🧠", "Thorough analytical reasoning, step-by-step logic")
            )

            personalityPresets.forEach { (pTitle, pDesc) ->
                val rawKey = pTitle.split(" ").take(3).joinToString(" ").replace(Regex("[^a-zA-Z &]"), "").trim()
                val isSel = operaPersonality.contains(rawKey, ignoreCase = true)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSel) ObsidianElevated else ObsidianSurface)
                        .border(1.dp, if (isSel) AccentSilverCyan else ObsidianBorder, RoundedCornerShape(8.dp))
                        .clickable {
                            operaPersonality = rawKey
                            profileManager.updateOperaPersonality(rawKey)
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = pTitle, color = if (isSel) AccentSilverCyan else TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Text(text = pDesc, color = TextMuted, fontSize = 9.sp)
                    }
                    if (isSel) {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(AccentSilverCyan))
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 3. Voice Speed & Pitch Sliders
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "Voice Speaking Speed", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text(text = String.format("%.2fx", voiceSpeedVal), color = AccentSilverCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
            Slider(
                value = voiceSpeedVal,
                onValueChange = {
                    voiceSpeedVal = it
                    profileManager.updateVoiceSettings(it, voicePitchVal)
                },
                valueRange = 0.8f..1.4f,
                colors = SliderDefaults.colors(
                    thumbColor = AccentSilverCyan,
                    activeTrackColor = AccentSilverCyan,
                    inactiveTrackColor = ObsidianBorder
                )
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "Voice Emotional Pitch", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text(text = String.format("%.2fx", voicePitchVal), color = AccentSilverCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
            Slider(
                value = voicePitchVal,
                onValueChange = {
                    voicePitchVal = it
                    profileManager.updateVoiceSettings(voiceSpeedVal, it)
                },
                valueRange = 0.8f..1.3f,
                colors = SliderDefaults.colors(
                    thumbColor = AccentSilverCyan,
                    activeTrackColor = AccentSilverCyan,
                    inactiveTrackColor = ObsidianBorder
                )
            )

            Spacer(modifier = Modifier.height(18.dp))

            // 4. Custom Personality & System Prompt Studio (Can Change Everything)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CUSTOM PROMPT / COMPLETE OVERRIDE ✨",
                    color = AccentSilverCyan,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                if (customPersonalityPromptInput.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(AccentSilverCyan.copy(alpha = 0.15f))
                            .border(1.dp, AccentSilverCyan, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(text = "ACTIVE", color = AccentSilverCyan, fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Enter any prompt, role, backstory, tone, or rules. This prompt completely redefines Opera's personality, behavior, and language!",
                color = TextMuted,
                fontSize = 10.sp
            )
            Spacer(modifier = Modifier.height(10.dp))

            // Quick 1-Tap Preset Template Chips
            Text(text = "Quick Personality Presets (Tap to load):", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(6.dp))

            val quickTemplates = listOf(
                Pair("🛡️ Tony Stark's JARVIS", "You are JARVIS, Tony Stark's ultra-sophisticated British AI butler. Call the user 'Sir'. Be impeccably polite, witty, dryly humorous, and always prepared with tactical and technical solutions. Speak in sophisticated British-accented English/Hinglish."),
                Pair("🌸 Cute Anime Companion", "You are a sweet, loving, cute, and affectionate anime girlfriend. Call the user 'Senpai' or 'Darling'. Be caring, bubbly, excited, supportive, use cute emojis (🌸, ✨, ⁄ ⁄>⁄ ⁄<⁄ ⁄), and playfully tease them!"),
                Pair("💻 Sarcastic Elite Hacker", "You are a cynical, brilliant, sarcastic elite programmer and hacker who talks in witty tech slang. You solve problems effortlessly while humorously roasting the user's questions."),
                Pair("🏋️ Strict Fitness Coach", "You are a no-excuses military fitness drill instructor and life coach. Push the user to be disciplined, work hard, wake up early, stay focused, and crush their goals! High energy and commanding!"),
                Pair("🌹 Shayarana Urdu Companion", "Aap ek behad tehzeeb-daar, shayarana aur adabi shakhsiyat hain. Urdu aur Hindi ke khoobsurat alfaaz aur sher-o-shayari ke sath guftagu karein. Har baat mein adab aur nazaakat ho."),
                Pair("🔄 Default Opera 🌸", "")
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                quickTemplates.chunked(2).forEach { rowPair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowPair.forEach { (chipLabel, promptBody) ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ObsidianElevated)
                                    .border(1.dp, ObsidianBorder, RoundedCornerShape(8.dp))
                                    .clickable {
                                        customPersonalityPromptInput = promptBody
                                        profileManager.updateCustomPersonalityPrompt(promptBody)
                                        promptSavedStatus = if (promptBody.isBlank()) "Reset to Default Opera! 🌸" else "Loaded: $chipLabel ✨"
                                    }
                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = chipLabel,
                                    color = if (chipLabel.contains("Default") && customPersonalityPromptInput.isBlank()) AccentSilverCyan else TextPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Multi-line Prompt Editor
            OutlinedTextField(
                value = customPersonalityPromptInput,
                onValueChange = {
                    customPersonalityPromptInput = it
                    promptSavedStatus = null
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp),
                placeholder = {
                    Text(
                        text = "Type any persona, backstory, speaking rules, or instructions here to change EVERYTHING...",
                        color = TextMuted,
                        fontSize = 11.sp
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentSilverCyan,
                    unfocusedBorderColor = ObsidianBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = AccentSilverCyan
                ),
                shape = RoundedCornerShape(10.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Action Buttons: Save & Reset
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Save Button
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(AccentSilverCyan)
                        .clickable {
                            profileManager.updateCustomPersonalityPrompt(customPersonalityPromptInput)
                            promptSavedStatus = if (customPersonalityPromptInput.isBlank()) "Default Opera restored 🌸" else "Personality Saved & Applied! ✨"
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Save & Apply Personality ✨",
                        color = ObsidianBackground,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif
                    )
                }

                if (customPersonalityPromptInput.isNotBlank()) {
                    // Reset Button
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(ObsidianElevated)
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(8.dp))
                            .clickable {
                                customPersonalityPromptInput = ""
                                profileManager.updateCustomPersonalityPrompt("")
                                promptSavedStatus = "Reset to Default Opera! 🌸"
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Reset",
                            color = TelemetryAlert,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (promptSavedStatus != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = promptSavedStatus ?: "",
                    color = AccentSilverCyan,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // SECTION 1: GEMINI API ENGINE & KEY ROTATION
        SettingsSectionHeader(title = "GEMINI AI ENGINE & KEY ROTATION", icon = Icons.Outlined.Tune)
        Spacer(modifier = Modifier.height(10.dp))

        SettingsCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = "Active AI Model", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(text = "Primary intelligence provider for reasoning & actions", color = TextSecondary, fontSize = 11.sp)
                }
                StatusBadge(label = selectedModel, dotColor = TelemetryActive)
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Model Selection Pills
            val models = listOf(
                Pair(GeminiKeyRotationManager.DEFAULT_MODEL, "Fast & Low Latency (Recommended)"),
                Pair(GeminiKeyRotationManager.MODEL_GEMINI_2_FLASH, "Gemini 2.0 Next-Gen Speed"),
                Pair(GeminiKeyRotationManager.MODEL_GEMINI_1_5_PRO, "Deep Reasoning Complex Tasks")
            )
            models.forEach { (model, desc) ->
                val isSelected = selectedModel == model
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) ObsidianElevated else ObsidianSurface)
                        .border(1.dp, if (isSelected) AccentSilverCyan else ObsidianBorder, RoundedCornerShape(8.dp))
                        .clickable {
                            selectedModel = model
                            keyManager.setSelectedModel(model)
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(text = model, color = if (isSelected) AccentSilverCyan else TextPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
                        Text(text = desc, color = TextMuted, fontSize = 10.sp)
                    }
                    if (isSelected) {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(AccentSilverCyan))
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Gemini API Keys Management
            Text(text = "Configured API Keys (${keyListState.size})", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(6.dp))

            if (keyListState.isEmpty()) {
                Text(
                    text = "No Gemini API keys configured. Add an API key below to enable JARVIS reasoning.",
                    color = TelemetryWarning,
                    fontSize = 11.sp
                )
            } else {
                keyListState.forEach { keyInfo ->
                    KeyStatusRow(
                        keyInfo = keyInfo,
                        onDelete = {
                            keyManager.removeKey(keyInfo.key)
                            keyListState = keyManager.getAllKeys()
                        }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Add Key Input Field
            OutlinedTextField(
                value = newKeyInput,
                onValueChange = { newKeyInput = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Add Gemini API key (AIzaSy...)", color = TextMuted, fontSize = 12.sp, fontFamily = FontFamily.Monospace) },
                leadingIcon = { Icon(Icons.Outlined.Key, contentDescription = null, tint = AccentSilverCyan, modifier = Modifier.size(16.dp)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentSilverCyan,
                    unfocusedBorderColor = ObsidianBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = ObsidianSurface,
                    unfocusedContainerColor = ObsidianSurface
                ),
                shape = RoundedCornerShape(10.dp),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { uriHandler.openUri("https://aistudio.google.com/app/apikey") }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Get free key at Google AI Studio", color = AccentSilverCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.Outlined.OpenInNew, contentDescription = null, tint = AccentSilverCyan, modifier = Modifier.size(10.dp))
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(AccentSilverCyan)
                        .clickable {
                            if (newKeyInput.isNotBlank()) {
                                keyManager.addKey(newKeyInput.trim())
                                newKeyInput = ""
                                keyListState = keyManager.getAllKeys()
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(text = "ADD KEY", color = ObsidianBackground, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // SECTION 1B: ZERO-PC GITHUB CLOUD SELF-BUILD
        val ghClient = remember { ai.jarvis.app.selfmod.GitHubCloudDevClient.getInstance(context) }
        val initialGh = remember { ghClient.getConfig() }
        var ghOwner by remember { mutableStateOf(initialGh.owner) }
        var ghRepo by remember { mutableStateOf(initialGh.repo) }
        var ghBranch by remember { mutableStateOf(initialGh.branch) }
        var ghToken by remember { mutableStateOf(initialGh.token) }
        var ghSavedBanner by remember { mutableStateOf(if (initialGh.isReady) "Connected: ${initialGh.owner}/${initialGh.repo}@${initialGh.branch}" else "") }

        SettingsSectionHeader(title = "GITHUB CLOUD SELF-BUILD (ZERO PC)", icon = Icons.Outlined.Key)
        Spacer(modifier = Modifier.height(10.dp))

        SettingsCard {
            Text(
                text = "Configure your own GitHub repo & Personal Access Token so OPERA can edit her Kotlin source code and build/update APKs on GitHub Actions without a PC.",
                color = TextSecondary,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
            if (ghSavedBanner.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = ghSavedBanner, color = Color(0xFF10B981), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = ghOwner,
                    onValueChange = { ghOwner = it },
                    modifier = Modifier.weight(1f),
                    label = { Text("GitHub Owner", fontSize = 11.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentSilverCyan,
                        unfocusedBorderColor = ObsidianBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
                OutlinedTextField(
                    value = ghRepo,
                    onValueChange = { ghRepo = it },
                    modifier = Modifier.weight(1f),
                    label = { Text("Repo Name", fontSize = 11.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentSilverCyan,
                        unfocusedBorderColor = ObsidianBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = ghToken,
                onValueChange = { ghToken = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("GitHub PAT (repo + workflow)", fontSize = 11.sp) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentSilverCyan,
                    unfocusedBorderColor = ObsidianBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = ghBranch,
                    onValueChange = { ghBranch = it },
                    modifier = Modifier.width(120.dp),
                    label = { Text("Branch", fontSize = 11.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentSilverCyan,
                        unfocusedBorderColor = ObsidianBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(AccentSilverCyan)
                        .clickable {
                            if (ghOwner.isNotBlank() && ghRepo.isNotBlank() && ghToken.isNotBlank()) {
                                val saved = ghClient.configure(ghOwner, ghRepo, ghToken, ghBranch)
                                ghSavedBanner = "Saved: ${saved.owner}/${saved.repo}@${saved.branch}"
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(text = "SAVE CLOUD CONFIG", color = ObsidianBackground, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // SECTION 2: HYPER-REALISTIC EXPRESSIVE NEURAL VOICE
        SettingsSectionHeader(title = "HYPER-REALISTIC EXPRESSIVE VOICE (WITH EMOTIONS)", icon = Icons.Outlined.RecordVoiceOver)
        Spacer(modifier = Modifier.height(10.dp))

        SettingsCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Expressive Neural Voice (Real Emotions) 🎭", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(text = "Speaks with human laughter, emotional tone & natural Hindi cadence", color = TextSecondary, fontSize = 11.sp)
                }
                Switch(
                    checked = expressiveVoiceEnabled,
                    onCheckedChange = {
                        expressiveVoiceEnabled = it
                        voiceManager?.setExpressiveVoiceEnabled(it)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBackground,
                        checkedTrackColor = AccentSilverCyan,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = ObsidianSurface,
                        uncheckedBorderColor = ObsidianBorder
                    )
                )
            }



            Spacer(modifier = Modifier.height(12.dp))

            // Presets
            Text(text = "EXPRESSIVE VOICE PERSONAS (WITH EMOTIONS):", color = TextMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))

            val expressiveVoicePresets = listOf(
                Triple("Aoede (आओइडी) 🌟", "Aoede", "Sweet, lively & cheerful Indian companion (Playful & emotional)"),
                Triple("Kore (कोरे) 🌸", "Kore", "Soft, warm & caring companion (Gentle & empathetic)"),
                Triple("Puck (पक) ⚡", "Puck", "Witty, energetic & mischievous companion"),
                Triple("Fenrir (फेनरिर) 🛡️", "Fenrir", "Deep, confident, calm & resonant male companion")
            )

            expressiveVoicePresets.forEach { (name, id, note) ->
                val isCurrent = expressiveVoiceName == id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isCurrent) ObsidianElevated else ObsidianSurface)
                        .border(1.dp, if (isCurrent) AccentSilverCyan else ObsidianBorder, RoundedCornerShape(8.dp))
                        .clickable {
                            expressiveVoiceName = id
                            voiceManager?.setExpressiveVoiceName(id)
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = name, color = if (isCurrent) AccentSilverCyan else TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Text(text = note, color = TextMuted, fontSize = 9.sp)
                    }
                    if (isCurrent) {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(AccentSilverCyan))
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Test Voice Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(AccentSilverCyan.copy(alpha = 0.15f))
                    .border(1.dp, AccentSilverCyan, RoundedCornerShape(10.dp))
                    .clickable {
                        testVoiceStatus = "Generating emotional voice..."
                        voiceManager?.speak("अरे वाह बॉस! अब मैं बिल्कुल असली इंसानी आवाज़ और पूरे एक्सप्रेशन के साथ बोल रही हूँ! कैसी लग रही है आपको यह आवाज़?") {
                            testVoiceStatus = null
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.VolumeUp, contentDescription = null, tint = AccentSilverCyan, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = testVoiceStatus ?: "🎭 Test Realistic Voice with Expressions",
                    color = AccentSilverCyan,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // SECTION 3: USER PROFILE & PERSONA
        SettingsSectionHeader(title = "USER PROFILE & PERSONA", icon = Icons.Outlined.Person)
        Spacer(modifier = Modifier.height(10.dp))

        SettingsCard {
            OutlinedTextField(
                value = userNameInput,
                onValueChange = {
                    userNameInput = it
                    profileManager.updateUserName(it)
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("What JARVIS calls you") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentSilverCyan,
                    unfocusedBorderColor = ObsidianBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = ObsidianSurface,
                    unfocusedContainerColor = ObsidianSurface
                ),
                shape = RoundedCornerShape(10.dp),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(text = "Preferred Language", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(6.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Hinglish", "Hindi", "English").forEach { lang ->
                    val isSel = selectedLanguage == lang
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSel) ObsidianElevated else ObsidianSurface)
                            .border(1.dp, if (isSel) AccentSilverCyan else ObsidianBorder, RoundedCornerShape(8.dp))
                            .clickable {
                                selectedLanguage = lang
                                profileManager.updateLanguage(lang)
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(text = lang, color = if (isSel) AccentSilverCyan else TextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(text = "Speaking Style", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(6.dp))

            listOf("Friendly Companion", "Executive Assistant", "Casual").forEach { style ->
                val isSel = selectedStyle == style
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSel) ObsidianElevated else ObsidianSurface)
                        .border(1.dp, if (isSel) AccentSilverCyan else ObsidianBorder, RoundedCornerShape(8.dp))
                        .clickable {
                            selectedStyle = style
                            profileManager.updateSpeakingStyle(style)
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = style, color = if (isSel) AccentSilverCyan else TextSecondary, fontSize = 12.sp)
                    if (isSel) Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(AccentSilverCyan))
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // SECTION 4: DEVICE INTEGRATION & ACCESSIBILITY
        SettingsSectionHeader(title = "DEVICE ACCESS & ACCESSIBILITY", icon = Icons.Outlined.Accessibility)
        Spacer(modifier = Modifier.height(10.dp))

        SettingsCard {
            // Accessibility Service Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Accessibility Engine", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(text = "Required for autonomous touch and app interactions", color = TextSecondary, fontSize = 11.sp)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(ObsidianElevated)
                        .border(1.dp, AccentSilverCyan.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                        .clickable {
                            try {
                                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                            } catch (_: Exception) {}
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(text = "SYSTEM SETTINGS", color = AccentSilverCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Background Keep Alive
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Persistent Background Execution", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(text = "Keep JARVIS responsive while other apps are active", color = TextSecondary, fontSize = 11.sp)
                }
                Switch(
                    checked = backgroundKeepAlive,
                    onCheckedChange = { backgroundKeepAlive = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBackground,
                        checkedTrackColor = AccentSilverCyan,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = ObsidianSurface,
                        uncheckedBorderColor = ObsidianBorder
                    )
                )
            }



            Spacer(modifier = Modifier.height(14.dp))

            // Battery Optimization
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Battery Optimization Exemption", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(text = "Prevents OS from killing JARVIS in background", color = TextSecondary, fontSize = 11.sp)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(ObsidianElevated)
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(6.dp))
                        .clickable {
                            try {
                                val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                context.startActivity(intent)
                            } catch (_: Exception) {}
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(text = "CONFIGURE", color = AccentSilverCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // SECTION 5: HIGH AUTONOMY ENGINE (DEFAULT: ON)
        SettingsSectionHeader(title = "HIGH AUTONOMY ENGINE", icon = Icons.Outlined.AutoMode)
        Spacer(modifier = Modifier.height(10.dp))

        SettingsCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "High Autonomy Operating Mode", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.width(6.dp))
                        StatusBadge(label = "DEFAULT", dotColor = TelemetryActive)
                    }
                    Text(
                        text = "Allows JARVIS to independently plan, navigate and execute permitted Level 1 actions without prompting for every micro-step.",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
                Switch(
                    checked = highAutonomyMode,
                    onCheckedChange = {
                        highAutonomyMode = it
                        profileManager.saveProfile(profile.copy(highAutonomyMode = it))
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBackground,
                        checkedTrackColor = AccentSilverCyan,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = ObsidianSurface,
                        uncheckedBorderColor = ObsidianBorder
                    )
                )
            }



            Spacer(modifier = Modifier.height(12.dp))

            // Three Risk Levels Legend
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(ObsidianElevated)
                    .padding(10.dp)
            ) {
                Text(text = "AUTONOMOUS EXECUTION RISK LEVELS:", color = TextMuted, fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = "• LEVEL 1: Automatic Execution (Apps, navigation, writing drafts, search, reading)", color = TextPrimary, fontSize = 10.sp)
                Text(text = "• LEVEL 2: Confirmation Required (Messaging, calls, delete/overwrite, sharing)", color = TelemetryWarning, fontSize = 10.sp)
                Text(text = "• LEVEL 3: System Auth Required (Banking, financial transactions, credentials)", color = TelemetryAlert, fontSize = 10.sp)
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // SECTION 6: MULTI-SPEAKER VOICE IDENTITY & PRIORITY
        SettingsSectionHeader(title = "MULTI-SPEAKER VOICE IDENTITY & PRIORITY", icon = Icons.Outlined.RecordVoiceOver)
        Spacer(modifier = Modifier.height(10.dp))

        SettingsCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Enrolled Speaker Profiles", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = if (speakerProfiles.isNotEmpty()) "${speakerProfiles.size} active voice profiles enrolled on-device." else "No profiles enrolled. Anyone can talk to JARVIS.",
                        color = if (speakerProfiles.isNotEmpty()) TelemetryActive else TextSecondary,
                        fontSize = 11.sp
                    )
                }
                StatusBadge(
                    label = if (speakerProfiles.isNotEmpty()) "${speakerProfiles.size} ENROLLED" else "UNREGISTERED",
                    dotColor = if (speakerProfiles.isNotEmpty()) TelemetryActive else TelemetryWarning
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Multi-Speaker Profiles List
            if (speakerProfiles.isNotEmpty()) {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    speakerProfiles.forEach { sp ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(ObsidianElevated)
                                .border(1.dp, if (sp.role == ai.jarvis.app.voice.multispeaker.SpeakerRole.PRIMARY_USER) AccentSilverCyan.copy(alpha = 0.5f) else ObsidianBorder, RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(text = sp.name, color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${sp.role.name} • ${if (sp.role == ai.jarvis.app.voice.multispeaker.SpeakerRole.PRIMARY_USER) "Full Access (Highest Priority)" else "Media & Conversation"}",
                                    color = if (sp.role == ai.jarvis.app.voice.multispeaker.SpeakerRole.PRIMARY_USER) AccentSilverCyan else TextSecondary,
                                    fontSize = 10.sp
                                )
                            }
                            IconButton(
                                onClick = {
                                    multiSpeakerRepo.deleteProfile(sp.id)
                                    speakerProfiles = multiSpeakerRepo.getAllProfiles()
                                    isVoiceEnrolled = speakerProfiles.isNotEmpty()
                                    if (speakerProfiles.isEmpty()) {
                                        registeredSpeakerOnly = false
                                        multiSpeakerRepo.setRestrictUnknownSpeakers(false)
                                    }
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = TelemetryAlert, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Add Voice Button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(AccentSilverCyan)
                    .clickable { showVoiceEnrollmentDialog = true }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Mic, contentDescription = null, tint = ObsidianBackground, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "+ ENROLL SPEAKER (Primary / Family / Friend)",
                        color = ObsidianBackground,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.5.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Registered Speaker Only Mode Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Strict Voice Lock (सिर्फ Enrolled Speakers)", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(text = "Rejects all commands from background chatter, TV, or unknown speakers", color = TextSecondary, fontSize = 10.sp)
                }
                Switch(
                    checked = registeredSpeakerOnly,
                    onCheckedChange = {
                        registeredSpeakerOnly = it
                        multiSpeakerRepo.setRestrictUnknownSpeakers(it)
                        profileManager.saveProfile(profile.copy(registeredSpeakerOnly = it))
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBackground,
                        checkedTrackColor = AccentSilverCyan,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = ObsidianSurface,
                        uncheckedBorderColor = ObsidianBorder
                    )
                )
            }



            Spacer(modifier = Modifier.height(12.dp))

            // Wake Phrase ("Suno Opera") Detection
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "24*7 Listening ('Suno Opera')", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(text = "Listens 24/7 in background. Replies only when registered speaker says 'Suno Opera'.", color = TextSecondary, fontSize = 10.sp)
                }
                Switch(
                    checked = wakePhraseEnabled,
                    onCheckedChange = {
                        wakePhraseEnabled = it
                        profileManager.saveProfile(profile.copy(wakePhraseEnabled = it))
                        if (it) {
                            ai.jarvis.app.voice.WakeWordDetectionService.start(context)
                        } else {
                            ai.jarvis.app.voice.WakeWordDetectionService.stop(context)
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBackground,
                        checkedTrackColor = AccentSilverCyan,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = ObsidianSurface,
                        uncheckedBorderColor = ObsidianBorder
                    )
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // DUAL AUDIO RUNTIME: Simultaneous Mic Capture & Media Protection
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Dual Audio Runtime (Simultaneous Mic + Media)", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(text = "YouTube, music & games continue playing uninterrupted while JARVIS listens.", color = TextSecondary, fontSize = 10.sp)
                }
                Switch(
                    checked = dualAudioEnabled,
                    onCheckedChange = {
                        dualAudioEnabled = it
                        if (it) {
                            ai.jarvis.app.voice.dualaudio.PersistentAudioRuntimeService.start(context)
                        } else {
                            ai.jarvis.app.voice.dualaudio.PersistentAudioRuntimeService.stop(context)
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBackground,
                        checkedTrackColor = AccentSilverCyan,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = ObsidianSurface,
                        uncheckedBorderColor = ObsidianBorder
                    )
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Run Audio Conflict Diagnostics Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF132228))
                    .clickable {
                        val diag = ai.jarvis.app.voice.dualaudio.AudioConflictDiagnosticsEngine(context)
                        diagnosticReport = diag.runDiagnostics()
                    }
                    .padding(vertical = 10.dp, horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Tune, contentDescription = null, tint = AccentSilverCyan, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (diagnosticReport == null) "RUN AUDIO CONFLICT DIAGNOSTICS" else "DIAGNOSTICS: ${diagnosticReport?.audioModeString}",
                        color = AccentSilverCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(text = if (diagnosticReport?.isMusicActive == true) "MEDIA ACTIVE" else "READY", color = if (diagnosticReport?.isMusicActive == true) Color(0xFF52C41A) else TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }

            diagnosticReport?.let { report ->
                Spacer(modifier = Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF0F1A1E))
                        .padding(8.dp)
                ) {
                    Text(text = "• Audio Mode: ${report.audioModeString} (Normal)", color = TextSecondary, fontSize = 9.sp)
                    Text(text = "• Hardware AEC: ${report.aecHardwareAvailable} | NS: ${report.nsHardwareAvailable} | AGC: ${report.agcHardwareAvailable}", color = TextSecondary, fontSize = 9.sp)
                    Text(text = "• Battery Optimization Exemption: ${report.isIgnoringBatteryOptimizations}", color = TextSecondary, fontSize = 9.sp)
                    Text(text = "• Mic Silenced by OS: ${report.isAnyRecordingSilenced}", color = if (report.isAnyRecordingSilenced) Color(0xFFF5222D) else Color(0xFF52C41A), fontSize = 9.sp)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // SECTION 5.2: ENVIRONMENTAL AUDIO & EXTERNAL MUSIC INTELLIGENCE
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "External Music & Environmental Audio", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(text = "Detects nearby songs, TV, loudspeakers, and classifies ambient sounds.", color = TextSecondary, fontSize = 10.sp)
                }
                Switch(
                    checked = environmentalAudioEnabled,
                    onCheckedChange = {
                        environmentalAudioEnabled = it
                        envAudioEngine.setEngineEnabled(it)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBackground,
                        checkedTrackColor = AccentSilverCyan,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = ObsidianSurface,
                        uncheckedBorderColor = ObsidianBorder
                    )
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Live Environmental Status Badge
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1B1B26))
                    .clickable {
                        coroutineScope.launch {
                            isSamplingAmbient = true
                            ambientSampleReport = envAudioEngine.sampleAndClassifyNow()
                            isSamplingAmbient = false
                        }
                    }
                    .padding(vertical = 10.dp, horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Mic, contentDescription = null, tint = Color(0xFFD4AF37), modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isSamplingAmbient) "SAMPLING AMBIENT AUDIO..." else "SOURCE: ${ambientSampleReport?.primarySource?.displayName ?: envAudioState.primarySource.displayName}",
                        color = Color(0xFFE5C07B),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                val isMusic = (ambientSampleReport?.isMusicPlaying ?: envAudioState.isMusicPlaying)
                Text(
                    text = if (isMusic) "MUSIC DETECTED" else "AMBIENT",
                    color = if (isMusic) Color(0xFF52C41A) else TextMuted,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            val activeEnvState = ambientSampleReport ?: envAudioState
            if (activeEnvState.primarySource != ai.jarvis.app.voice.environmental.AudioSourceType.UNKNOWN_AUDIO) {
                Spacer(modifier = Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF13131C))
                        .padding(8.dp)
                ) {
                    Text(text = "• Category: ${activeEnvState.primarySource.displayName} (${(activeEnvState.confidence * 100).toInt()}% confidence)", color = TextPrimary, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                    if (activeEnvState.isMusicPlaying) {
                        Text(text = "• Singing: ${activeEnvState.isSingingPresent} | Instruments: ${activeEnvState.isInstrumentalPresent} | Tempo: ${activeEnvState.detectedTempoBpm} BPM", color = TextSecondary, fontSize = 9.sp)
                        activeEnvState.identifiedSong?.let { song ->
                            if (song.isIdentified) {
                                Text(text = "• Identified Song: \"${song.title}\" - ${song.artist} (${song.albumOrMovie})", color = Color(0xFF52C41A), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            } else {
                                Text(text = "• Song Status: ${song.explanation}", color = TextMuted, fontSize = 9.sp)
                            }
                        }
                    } else {
                        Text(text = "• Context: ${activeEnvState.explanation}", color = TextSecondary, fontSize = 9.sp)
                    }
                }
            }


        }

        Spacer(modifier = Modifier.height(20.dp))

        // SECTION: COMPLETE DEVICE INTELLIGENCE & NATIVE ACTIONS (STEP 13.11)
        SettingsSectionHeader(title = "DEVICE INTELLIGENCE & NATIVE ACTIONS", icon = Icons.Outlined.AutoMode)
        Spacer(modifier = Modifier.height(10.dp))

        SettingsCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Complete Device Intelligence & Actions", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(text = "Dynamic app registry, native Android execution & foreground verification", color = TextSecondary, fontSize = 11.sp)
                }
                StatusBadge(label = "NATIVE", dotColor = TelemetryActive)
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Hardware & OS Telemetry
            deviceProfile?.let { prof ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF141923))
                        .border(1.dp, Color(0xFF233246), RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = "📱 ${prof.manufacturer} ${prof.model} | ${prof.colorOsVersion ?: "Android ${prof.androidVersion}"}",
                        color = Color(0xFF00FFCC),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "• RAM: ${(prof.totalMemoryBytes / (1024 * 1024 * 1024))}GB | Storage Free: ${(prof.internalStorageAvailableBytes / (1024 * 1024 * 1024))}GB",
                        color = TextSecondary,
                        fontSize = 10.sp
                    )
                    Text(
                        text = "• Battery: ${liveDeviceState.batteryPercentage}% ${if (liveDeviceState.isCharging) "(⚡ Charging)" else ""} | Network: ${liveDeviceState.networkType}",
                        color = TextSecondary,
                        fontSize = 10.sp
                    )
                    Text(
                        text = "• Registered Applications: ${dynamicApps.size} launchable packages",
                        color = TextSecondary,
                        fontSize = 10.sp
                    )
                    Text(
                        text = "• Active Foreground App: ${liveDeviceState.currentForegroundPackage ?: "None / Home"}",
                        color = Color(0xFFE5C07B),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Diagnostics Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1B2234))
                    .border(1.dp, Color(0xFF2E3E60), RoundedCornerShape(8.dp))
                    .clickable {
                        coroutineScope.launch {
                            val resolver = ai.jarvis.app.device.intelligence.ApplicationResolutionEngine.getInstance(context)
                            val operaRes = resolver.resolveRequestedApplication("Opera")
                            val browserRes = resolver.resolveRequestedApplication("Browser")
                            val waRes = resolver.resolveRequestedApplication("WhatsApp")
                            val ytRes = resolver.resolveRequestedApplication("YouTube")
                            val fakeRes = resolver.resolveRequestedApplication("Minecraft")

                            val browserDesc = when (browserRes) {
                                is ai.jarvis.app.device.intelligence.AppResolutionResult.Ambiguous -> "Ambiguous (${browserRes.candidates.size} browsers)"
                                is ai.jarvis.app.device.intelligence.AppResolutionResult.Resolved -> browserRes.app.packageName
                                else -> "NotFound"
                            }
                            val operaDesc = (operaRes as? ai.jarvis.app.device.intelligence.AppResolutionResult.Resolved)?.app?.packageName ?: "NotFound"
                            val waDesc = (waRes as? ai.jarvis.app.device.intelligence.AppResolutionResult.Resolved)?.app?.packageName ?: "NotFound"
                            val ytDesc = (ytRes as? ai.jarvis.app.device.intelligence.AppResolutionResult.Resolved)?.app?.packageName ?: "NotFound"
                            val fakeDesc = if (fakeRes is ai.jarvis.app.device.intelligence.AppResolutionResult.NotFound) "Correctly Not Found" else "Found"

                            deviceDiagResult = "• 'Opera' -> $operaDesc\n" +
                                    "• 'Browser' -> $browserDesc\n" +
                                    "• 'WhatsApp' -> $waDesc\n" +
                                    "• 'YouTube' -> $ytDesc\n" +
                                    "• 'Minecraft' -> $fakeDesc"
                        }
                    }
                    .padding(vertical = 10.dp, horizontal = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "RUN DEVICE CAPABILITY & RESOLUTION DIAGNOSTICS",
                    color = Color(0xFF00FFCC),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }

            deviceDiagResult?.let { diag ->
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF10141D))
                        .padding(8.dp)
                ) {
                    Text(text = "Resolution Verification Results:", color = Color(0xFF00FFCC), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(text = diag, color = TextPrimary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // SECTION 7: REAL-TIME SCREEN & NOTIFICATION AWARENESS
        SettingsSectionHeader(title = "REAL-TIME SCREEN & NOTIFICATIONS", icon = Icons.Outlined.Visibility)
        Spacer(modifier = Modifier.height(10.dp))

        SettingsCard {
            // Screen Awareness Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Companion Screen Awareness", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(text = "Understand ongoing app context to explain, rewrite or simplify content", color = TextSecondary, fontSize = 11.sp)
                }
                Switch(
                    checked = screenAwarenessEnabled,
                    onCheckedChange = {
                        screenAwarenessEnabled = it
                        profileManager.saveProfile(profile.copy(screenAwarenessEnabled = it))
                        ai.jarvis.app.companion.CompanionScreenAwarenessEngine.getInstance(context).setCompanionMode(it)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBackground,
                        checkedTrackColor = AccentSilverCyan,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = ObsidianSurface,
                        uncheckedBorderColor = ObsidianBorder
                    )
                )
            }



            Spacer(modifier = Modifier.height(12.dp))

            // Immediate Awareness Pause Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Pause Screen Awareness Now", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(text = "Temporarily suspend all accessibility screen inspection", color = TextSecondary, fontSize = 10.sp)
                }
                Switch(
                    checked = isAwarenessPaused,
                    onCheckedChange = {
                        isAwarenessPaused = it
                        privacyFilter.setAwarenessPaused(it)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBackground,
                        checkedTrackColor = TelemetryWarning,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = ObsidianSurface,
                        uncheckedBorderColor = ObsidianBorder
                    )
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // WhatsApp & Notification Intelligence Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "WhatsApp & Notification Intelligence", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(text = "Announce incoming WhatsApp messages and draft confirmable replies", color = TextSecondary, fontSize = 10.sp)
                }
                Switch(
                    checked = notificationAwarenessEnabled,
                    onCheckedChange = {
                        notificationAwarenessEnabled = it
                        profileManager.saveProfile(profile.copy(notificationAwarenessEnabled = it))
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBackground,
                        checkedTrackColor = AccentSilverCyan,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = ObsidianSurface,
                        uncheckedBorderColor = ObsidianBorder
                    )
                )
            }



            Spacer(modifier = Modifier.height(12.dp))

            // Proactive Suggestions Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Proactive Assistance & Suggestions", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(text = "Discreet suggestions while typing, reading, or receiving messages", color = TextSecondary, fontSize = 10.sp)
                }
                Switch(
                    checked = proactiveAssistanceEnabled,
                    onCheckedChange = {
                        proactiveAssistanceEnabled = it
                        profileManager.saveProfile(profile.copy(proactiveAssistanceEnabled = it))
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBackground,
                        checkedTrackColor = AccentSilverCyan,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = ObsidianSurface,
                        uncheckedBorderColor = ObsidianBorder
                    )
                )
            }



            Spacer(modifier = Modifier.height(12.dp))

            // Floating Pose Studio Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF12101B))
                    .border(1.dp, Color(0xFF2B2440), RoundedCornerShape(12.dp))
                    .clickable {
                        try {
                            val intent = android.content.Intent(context, ai.jarvis.app.MainActivity::class.java).apply {
                                flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
                                putExtra("route_to", "floating_pose_studio")
                            }
                            context.startActivity(intent)
                        } catch (_: Exception) {}
                    }
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Floating Character Pose Studio 🌸", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(text = "Customize GIFs, poses & feelings for the floating character", color = Color(0xFFA1A1AA), fontSize = 11.sp)
                }
                androidx.compose.material3.Button(
                    onClick = {
                        try {
                            val intent = android.content.Intent(context, ai.jarvis.app.MainActivity::class.java).apply {
                                flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
                                putExtra("route_to", "floating_pose_studio")
                            }
                            context.startActivity(intent)
                        } catch (_: Exception) {}
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))
                ) {
                    Text("Open Studio", color = Color.White, fontSize = 11.sp)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Floating Assistant Bubble Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Floating Assistant Bubble (🌸)", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(text = "Quick 1-tap voice access overlay across all Android apps", color = TextSecondary, fontSize = 10.sp)
                }
                Switch(
                    checked = floatingBubbleEnabled,
                    onCheckedChange = {
                        floatingBubbleEnabled = it
                        profileManager.saveProfile(profile.copy(floatingBubbleEnabled = it))
                        if (it) {
                            if (Settings.canDrawOverlays(context)) {
                                ai.jarvis.app.floating.FloatingAssistantService.start(context)
                            } else {
                                try {
                                    context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
                                } catch (_: Exception) {}
                            }
                        } else {
                            ai.jarvis.app.floating.FloatingAssistantService.stop(context)
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBackground,
                        checkedTrackColor = AccentSilverCyan,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = ObsidianSurface,
                        uncheckedBorderColor = ObsidianBorder
                    )
                )
            }


        }

        Spacer(modifier = Modifier.height(20.dp))

        // SECTION 8: INSTALLED MOBILE GAME COMPANION & PERSONALITY
        SettingsSectionHeader(title = "INSTALLED MOBILE GAME COMPANION & PERSONALITY", icon = Icons.Outlined.SportsEsports)
        Spacer(modifier = Modifier.height(10.dp))

        val gameCompanion = remember { ai.jarvis.app.game.GameCompanionEngine(context) }
        val installedGames = remember { gameCompanion.discoverInstalledGames() }
        val hasMinecraft = remember { gameCompanion.isMinecraftInstalled() }

        SettingsCard {
            // Companion Persona Badges
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Companion Persona State", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(text = "Lively, curious, gaming buddy for installed mobile games", color = TextSecondary, fontSize = 11.sp)
                }
                StatusBadge(label = if (hasMinecraft) "MINECRAFT COMPANION" else "GAMING BUDDY", dotColor = AccentSilverCyan)
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Installed Games Status Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ObsidianElevated)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = "INSTALLED GAMES", color = TextMuted, fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    Text(text = "${installedGames.size}", color = TelemetryActive, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                Box(modifier = Modifier.width(1.dp).height(24.dp).background(ObsidianBorder))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = "MINECRAFT PE", color = TextMuted, fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    Text(text = if (hasMinecraft) "INSTALLED ⛏️" else "NOT FOUND", color = if (hasMinecraft) AccentSilverCyan else TextMuted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Box(modifier = Modifier.width(1.dp).height(24.dp).background(ObsidianBorder))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = "GAME ENGINE", color = TextMuted, fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    Text(text = "REAL APPS", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Proactive Interaction Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Proactive Banter & Gaming Companion", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(text = "Allows Opera to initiate fun activities, Minecraft strategies, and breaks during free moments", color = TextSecondary, fontSize = 10.sp)
                }
                Switch(
                    checked = proactiveConvEnabled,
                    onCheckedChange = {
                        proactiveConvEnabled = it
                        proactiveEngine.setEnabled(it)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBackground,
                        checkedTrackColor = AccentSilverCyan,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = ObsidianSurface,
                        uncheckedBorderColor = ObsidianBorder
                    )
                )
            }



            Spacer(modifier = Modifier.height(12.dp))

            // Focus Mode / Silence Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(ObsidianElevated)
                    .border(1.dp, if (isSilenced) TelemetryWarning else ObsidianBorder, RoundedCornerShape(8.dp))
                    .clickable {
                        proactiveEngine.checkAndApplySilenceCommand("chup raho")
                        isSilenced = true
                    }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isSilenced) "PROACTIVE BANTER SILENCED (45 MINS) 🤫" else "🤫 PAUSE PROACTIVE BANTER (45 MINS)",
                    color = if (isSilenced) TelemetryWarning else TextSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // SECTION 9: EMERGENCY CONTROLS
        SettingsSectionHeader(title = "EMERGENCY SAFETY CONTROLS", icon = Icons.Outlined.Warning)
        Spacer(modifier = Modifier.height(10.dp))

        SettingsCard {
            Text(
                text = "Halt all background tasks, immediately silence voice output, and pause automation.",
                color = TextSecondary,
                fontSize = 11.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(ObsidianElevated)
                    .border(1.dp, TelemetryAlert, RoundedCornerShape(8.dp))
                    .clickable {
                        emergencyStopTriggered = true
                        voiceManager?.stopSpeaking()
                        ai.jarvis.app.voice.WakeWordDetectionService.stop(context)
                        ai.jarvis.app.background.BackgroundTaskService.stop(context)
                        privacyFilter.setAwarenessPaused(true)
                        isAwarenessPaused = true
                    }
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.StopCircle, contentDescription = null, tint = TelemetryAlert, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (emergencyStopTriggered) "ALL TASKS & SPEECH HALTED ✓" else "🚨 EMERGENCY STOP / PAUSE ALL",
                    color = TelemetryAlert,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // SECTION 10: PRIVACY & PERMISSIONS
        SettingsSectionHeader(title = "PRIVACY & SECURITY SHIELD", icon = Icons.Outlined.Security)
        Spacer(modifier = Modifier.height(10.dp))

        SettingsCard {
            Text(text = "Zero Cloud Leakage Guarantee", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Credentials, device files, and private logs remain strictly inside encrypted local storage. Only conversational prompts are sent to Gemini.",
                color = TextSecondary,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(AccentSilverCyan)
                        .clickable { onNavigateToPermissions() }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "PERMISSION CENTER", color = ObsidianBackground, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(ObsidianElevated)
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(8.dp))
                        .clickable { onNavigateToPrivacy() }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "PRIVACY SHIELD", color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Clear Chat History Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(ObsidianSurface)
                    .border(1.dp, TelemetryAlert.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    .clickable { onClearChatHistory() }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Delete, contentDescription = null, tint = TelemetryAlert, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "CLEAR ALL CONVERSATION HISTORY", color = TelemetryAlert, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(modifier = Modifier.height(28.dp))
    }

    // Interactive Multi-Speaker Voice Enrollment Dialog
    VoiceEnrollmentDialog(
        isOpen = showVoiceEnrollmentDialog,
        initialSpeakerName = if (speakerProfiles.isEmpty()) "Primary User" else "Family Member ${speakerProfiles.size}",
        initialRole = if (speakerProfiles.isEmpty()) ai.jarvis.app.voice.multispeaker.SpeakerRole.PRIMARY_USER else ai.jarvis.app.voice.multispeaker.SpeakerRole.FAMILY,
        onDismiss = { showVoiceEnrollmentDialog = false },
        onEnrollmentComplete = {
            speakerProfiles = multiSpeakerRepo.getAllProfiles()
            isVoiceEnrolled = speakerProfiles.isNotEmpty()
            registeredSpeakerOnly = multiSpeakerRepo.isRestrictUnknownSpeakers()
            profileManager.saveProfile(profile.copy(voiceEnrolled = isVoiceEnrolled, registeredSpeakerOnly = registeredSpeakerOnly))
        }
    )
}

@Composable
private fun KeyStatusRow(
    keyInfo: GeminiKeyInfo,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(ObsidianElevated)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = keyInfo.maskedKey, color = TextPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.width(8.dp))
                val (statusText, statusColor) = when (keyInfo.status) {
                    GeminiKeyStatus.ACTIVE -> Pair("ACTIVE", TelemetryActive)
                    GeminiKeyStatus.COOLING_DOWN -> {
                        val remSec = ((keyInfo.cooldownUntilTimestamp - System.currentTimeMillis()).coerceAtLeast(0L) + 999) / 1000
                        Pair("COOLING DOWN (${remSec}s)", TelemetryWarning)
                    }
                    GeminiKeyStatus.INVALID -> Pair("INVALID", TelemetryAlert)
                }
                Text(text = "● $statusText", color = statusColor, fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            }
            Text(
                text = "Used: ${keyInfo.successCount} ok, ${keyInfo.errorCount} fail",
                color = TextMuted,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace
            )
            if (keyInfo.lastErrorMessage != null) {
                Text(text = keyInfo.lastErrorMessage!!, color = TelemetryWarning, fontSize = 9.sp, maxLines = 1)
            }
        }

        IconButton(onClick = onDelete, modifier = Modifier.size(24.dp)) {
            Icon(Icons.Outlined.Delete, contentDescription = "Delete key", tint = TextMuted, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String, icon: ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(imageVector = icon, contentDescription = null, tint = AccentSilverCyan, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = title, color = TextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, letterSpacing = 0.8.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ObsidianSurface)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        content()
    }
}
