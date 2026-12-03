package ai.jarvis.app.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.jarvis.app.data.profile.UserProfile
import ai.jarvis.app.data.profile.UserProfileManager
import ai.jarvis.app.gemini.GeminiKeyRotationManager
import ai.jarvis.app.ui.theme.AccentSilverCyan
import ai.jarvis.app.ui.theme.ObsidianBackground
import ai.jarvis.app.ui.theme.ObsidianBorder
import ai.jarvis.app.ui.theme.ObsidianElevated
import ai.jarvis.app.ui.theme.ObsidianSurface
import ai.jarvis.app.ui.theme.TelemetryActive
import ai.jarvis.app.ui.theme.TextMuted
import ai.jarvis.app.ui.theme.TextPrimary
import ai.jarvis.app.ui.theme.TextSecondary

@Composable
fun OnboardingScreen(
    profileManager: UserProfileManager,
    keyManager: GeminiKeyRotationManager,
    onOnboardingComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    var step by remember { mutableIntStateOf(1) }

    // User profile state
    var userName by remember { mutableStateOf("Sir") }
    var language by remember { mutableStateOf("Hinglish") }
    var speakingStyle by remember { mutableStateOf("Friendly Companion") }
    var voicePref by remember { mutableStateOf("Always Aloud") }
    var apiKeyInput by remember { mutableStateOf("") }
    var voiceEnrolled by remember { mutableStateOf(false) }

    // Permission tracking state
    var micGranted by remember { mutableStateOf(false) }
    var notifGranted by remember { mutableStateOf(false) }
    var cameraGranted by remember { mutableStateOf(false) }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> micGranted = granted }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> notifGranted = granted }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> cameraGranted = granted }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBackground)
            .padding(horizontal = 20.dp, vertical = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            // Header: Step Indicator & Title
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(AccentSilverCyan)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "JARVIS NEURAL ONBOARDING",
                        color = AccentSilverCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }

                Text(
                    text = "STEP $step / 5",
                    color = TextMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            AnimatedContent(
                targetState = step,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "onboardingStep"
            ) { currentStep ->
                when (currentStep) {
                    1 -> StepUserName(
                        name = userName,
                        onNameChange = { userName = it },
                        onNext = { step = 2 }
                    )
                    2 -> StepLanguageAndStyle(
                        selectedLanguage = language,
                        onLanguageSelect = { language = it },
                        selectedStyle = speakingStyle,
                        onStyleSelect = { speakingStyle = it },
                        onNext = { step = 3 }
                    )
                    3 -> StepVoicePreference(
                        selectedVoicePref = voicePref,
                        onVoicePrefSelect = { voicePref = it },
                        isVoiceEnrolled = voiceEnrolled,
                        onToggleVoiceEnroll = { voiceEnrolled = !voiceEnrolled },
                        onNext = { step = 4 }
                    )
                    4 -> StepPermissions(
                        micGranted = micGranted,
                        onReqMic = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        notifGranted = notifGranted,
                        onReqNotif = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        cameraGranted = cameraGranted,
                        onReqCamera = { cameraLauncher.launch(Manifest.permission.CAMERA) },
                        onReqAccessibility = {
                            try {
                                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                            } catch (_: Exception) {}
                        },
                        onNext = { step = 5 }
                    )
                    5 -> StepGeminiKey(
                        apiKey = apiKeyInput,
                        onApiKeyChange = { apiKeyInput = it },
                        onGetFreeKey = {
                            uriHandler.openUri("https://aistudio.google.com/app/apikey")
                        },
                        onComplete = {
                            if (apiKeyInput.isNotBlank()) {
                                keyManager.addKey(apiKeyInput.trim())
                            }
                            profileManager.saveProfile(
                                UserProfile(
                                    userName = userName.ifBlank { "Sir" },
                                    preferredLanguage = language,
                                    speakingStyle = speakingStyle,
                                    voiceResponsePreference = voicePref,
                                    isOnboardingCompleted = true,
                                    voiceEnrolled = voiceEnrolled
                                )
                            )
                            onOnboardingComplete()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun StepUserName(
    name: String,
    onNameChange: (String) -> Unit,
    onNext: () -> Unit
) {
    Column {
        Text(
            text = "Welcome to JARVIS 🌸",
            color = TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "I am your voice-first personal AI assistant and companion. What should I call you?",
            color = TextSecondary,
            fontSize = 13.sp,
            lineHeight = 18.sp
        )

        Spacer(modifier = Modifier.height(24.dp))

        OutlinedTextField(
            value = name,
            onValueChange = onNameChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Your Preferred Name or Title") },
            placeholder = { Text("e.g. Sir, Boss, or your Name") },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AccentSilverCyan,
                unfocusedBorderColor = ObsidianBorder,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                focusedContainerColor = ObsidianSurface,
                unfocusedContainerColor = ObsidianSurface
            ),
            shape = RoundedCornerShape(12.dp),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(14.dp))

        val presetTitles = listOf("Sir", "Boss", "Friend", "Sanjay")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presetTitles.forEach { title ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (name == title) ObsidianElevated else ObsidianSurface)
                        .border(1.dp, if (name == title) AccentSilverCyan else ObsidianBorder, RoundedCornerShape(8.dp))
                        .clickable { onNameChange(title) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = title,
                        color = if (name == title) AccentSilverCyan else TextSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        NextStepButton(text = "CONTINUE", onClick = onNext)
    }
}

@Composable
private fun StepLanguageAndStyle(
    selectedLanguage: String,
    onLanguageSelect: (String) -> Unit,
    selectedStyle: String,
    onStyleSelect: (String) -> Unit,
    onNext: () -> Unit
) {
    Column {
        Text(
            text = "Language & Tone 💬",
            color = TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Choose your preferred conversational language and speaking style.",
            color = TextSecondary,
            fontSize = 13.sp
        )

        Spacer(modifier = Modifier.height(18.dp))

        Text(text = "PREFERRED LANGUAGE", color = AccentSilverCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))

        val languages = listOf("Hinglish", "Hindi", "English")
        languages.forEach { lang ->
            val isSelected = selectedLanguage == lang
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) ObsidianElevated else ObsidianSurface)
                    .border(1.dp, if (isSelected) AccentSilverCyan else ObsidianBorder, RoundedCornerShape(10.dp))
                    .clickable { onLanguageSelect(lang) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when (lang) {
                        "Hinglish" -> "Hinglish (Natural conversational Hindi & English) 🌸"
                        "Hindi" -> "Hindi (शुद्ध हिंदी) 🇮🇳"
                        else -> "English (Global English) 🌐"
                    },
                    color = if (isSelected) AccentSilverCyan else TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                )
                if (isSelected) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(AccentSilverCyan))
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(text = "SPEAKING STYLE", color = AccentSilverCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))

        val styles = listOf(
            Pair("Friendly Companion", "Warm, sweet girl persona with empathy and affection 🌸"),
            Pair("Executive Assistant", "Concise, sharp, and highly efficient ⚡"),
            Pair("Casual", "Relaxed, witty, and easy-going 😎")
        )
        styles.forEach { (style, desc) ->
            val isSelected = selectedStyle == style
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) ObsidianElevated else ObsidianSurface)
                    .border(1.dp, if (isSelected) AccentSilverCyan else ObsidianBorder, RoundedCornerShape(10.dp))
                    .clickable { onStyleSelect(style) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = style,
                        color = if (isSelected) AccentSilverCyan else TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(text = desc, color = TextMuted, fontSize = 10.sp)
                }
                if (isSelected) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(AccentSilverCyan))
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        Spacer(modifier = Modifier.height(28.dp))

        NextStepButton(text = "CONTINUE", onClick = onNext)
    }
}

@Composable
private fun StepVoicePreference(
    selectedVoicePref: String,
    onVoicePrefSelect: (String) -> Unit,
    isVoiceEnrolled: Boolean,
    onToggleVoiceEnroll: () -> Unit,
    onNext: () -> Unit
) {
    Column {
        Text(
            text = "Voice & Acoustic Response 🎙️",
            color = TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Define how JARVIS vocalizes responses to you.",
            color = TextSecondary,
            fontSize = 13.sp
        )

        Spacer(modifier = Modifier.height(18.dp))

        val prefs = listOf(
            Pair("Always Aloud", "Speaks responses aloud for all interactions 🔊"),
            Pair("Voice Input Only", "Only vocalizes when you speak via microphone 🎙️"),
            Pair("Text Only", "Silent responses for quiet environments 💬")
        )
        prefs.forEach { (pref, desc) ->
            val isSelected = selectedVoicePref == pref
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) ObsidianElevated else ObsidianSurface)
                    .border(1.dp, if (isSelected) AccentSilverCyan else ObsidianBorder, RoundedCornerShape(10.dp))
                    .clickable { onVoicePrefSelect(pref) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = pref, color = if (isSelected) AccentSilverCyan else TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(text = desc, color = TextMuted, fontSize = 10.sp)
                }
                if (isSelected) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(AccentSilverCyan))
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Optional Voice Enrollment Card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ObsidianElevated)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
                .clickable { onToggleVoiceEnroll() }
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Voice Profile Enrollment (Optional)", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(2.dp))
                Text(text = "Calibrate acoustic profile for your voice", color = TextSecondary, fontSize = 10.sp)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isVoiceEnrolled) TelemetryActive else ObsidianSurface)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (isVoiceEnrolled) "ENROLLED" else "ENABLE",
                    color = if (isVoiceEnrolled) ObsidianBackground else AccentSilverCyan,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        NextStepButton(text = "CONTINUE", onClick = onNext)
    }
}

@Composable
private fun StepPermissions(
    micGranted: Boolean,
    onReqMic: () -> Unit,
    notifGranted: Boolean,
    onReqNotif: () -> Unit,
    cameraGranted: Boolean,
    onReqCamera: () -> Unit,
    onReqAccessibility: () -> Unit,
    onNext: () -> Unit
) {
    Column {
        Text(
            text = "Permissions & Privacy 🛡️",
            color = TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "JARVIS requests permissions individually with clear explanations. You remain in complete control.",
            color = TextSecondary,
            fontSize = 12.sp,
            lineHeight = 16.sp
        )

        Spacer(modifier = Modifier.height(18.dp))

        // 1. Microphone
        PermissionRow(
            title = "Microphone Access",
            description = "Required to speak to JARVIS hands-free via real-time speech recognition.",
            icon = Icons.Outlined.Mic,
            isGranted = micGranted,
            onRequest = onReqMic
        )
        Spacer(modifier = Modifier.height(8.dp))

        // 2. Notifications
        PermissionRow(
            title = "Notification Services",
            description = "Required to notify you when autonomous actions or background tasks complete.",
            icon = Icons.Outlined.Notifications,
            isGranted = notifGranted,
            onRequest = onReqNotif
        )
        Spacer(modifier = Modifier.height(8.dp))

        // 3. Camera (Optional)
        PermissionRow(
            title = "Camera Vision (Optional)",
            description = "Allows JARVIS to inspect photos, view surroundings, or assist visually.",
            icon = Icons.Outlined.Videocam,
            isGranted = cameraGranted,
            onRequest = onReqCamera
        )
        Spacer(modifier = Modifier.height(8.dp))

        // 4. Accessibility (Optional)
        PermissionRow(
            title = "Accessibility Engine (Optional)",
            description = "Permits autonomous clicks, navigation, and typing inside apps on your command.",
            icon = Icons.Outlined.Security,
            isGranted = false,
            buttonText = "CONFIGURE",
            onRequest = onReqAccessibility
        )

        Spacer(modifier = Modifier.height(28.dp))

        NextStepButton(text = "CONTINUE", onClick = onNext)
    }
}

@Composable
private fun StepGeminiKey(
    apiKey: String,
    onApiKeyChange: (String) -> Unit,
    onGetFreeKey: () -> Unit,
    onComplete: () -> Unit
) {
    Column {
        Text(
            text = "Gemini AI Connection ⚡",
            color = TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "JARVIS is powered by Google Gemini. Enter your Gemini API key below. You can also add or rotate multiple keys anytime in hidden settings.",
            color = TextSecondary,
            fontSize = 12.sp,
            lineHeight = 16.sp
        )

        Spacer(modifier = Modifier.height(18.dp))

        OutlinedTextField(
            value = apiKey,
            onValueChange = onApiKeyChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Gemini API Key (AIzaSy...)") },
            placeholder = { Text("Paste your API key...") },
            leadingIcon = {
                Icon(imageVector = Icons.Outlined.Key, contentDescription = null, tint = AccentSilverCyan, modifier = Modifier.size(16.dp))
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AccentSilverCyan,
                unfocusedBorderColor = ObsidianBorder,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                focusedContainerColor = ObsidianSurface,
                unfocusedContainerColor = ObsidianSurface
            ),
            shape = RoundedCornerShape(12.dp),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(ObsidianElevated)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(8.dp))
                .clickable { onGetFreeKey() }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Get Free Key at Google AI Studio",
                color = AccentSilverCyan,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(imageVector = Icons.Outlined.OpenInNew, contentDescription = null, tint = AccentSilverCyan, modifier = Modifier.size(12.dp))
        }

        Spacer(modifier = Modifier.height(32.dp))

        NextStepButton(
            text = if (apiKey.isNotBlank()) "COMPLETE SETUP & START 🌸" else "SKIP FOR NOW & START",
            onClick = onComplete
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    description: String,
    icon: ImageVector,
    isGranted: Boolean,
    buttonText: String = if (isGranted) "GRANTED" else "ALLOW",
    onRequest: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianSurface)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
            .padding(12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Icon(imageVector = icon, contentDescription = null, tint = AccentSilverCyan, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(text = title, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(2.dp))
                Text(text = description, color = TextMuted, fontSize = 10.sp, lineHeight = 13.sp)
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (isGranted) TelemetryActive else ObsidianElevated)
                .border(1.dp, if (isGranted) TelemetryActive else AccentSilverCyan.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                .clickable(enabled = !isGranted) { onRequest() }
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = buttonText,
                color = if (isGranted) ObsidianBackground else AccentSilverCyan,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun NextStepButton(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AccentSilverCyan)
            .clickable { onClick() }
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = text,
                color = ObsidianBackground,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(imageVector = Icons.Outlined.ArrowForward, contentDescription = null, tint = ObsidianBackground, modifier = Modifier.size(16.dp))
        }
    }
}
