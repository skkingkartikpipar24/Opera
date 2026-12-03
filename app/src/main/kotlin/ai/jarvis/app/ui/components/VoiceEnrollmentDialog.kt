package ai.jarvis.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ai.jarvis.app.ui.theme.AccentSilverCyan
import ai.jarvis.app.ui.theme.AccentSilverCyanGlow
import ai.jarvis.app.ui.theme.ObsidianBackground
import ai.jarvis.app.ui.theme.ObsidianBorder
import ai.jarvis.app.ui.theme.ObsidianElevated
import ai.jarvis.app.ui.theme.ObsidianSurface
import ai.jarvis.app.ui.theme.TelemetryActive
import ai.jarvis.app.ui.theme.TelemetryAlert
import ai.jarvis.app.ui.theme.TextMuted
import ai.jarvis.app.ui.theme.TextPrimary
import ai.jarvis.app.ui.theme.TextSecondary
import ai.jarvis.app.voice.TextToSpeechManager
import ai.jarvis.app.voice.VoiceRecorder
import ai.jarvis.app.voice.multispeaker.MultiVoiceEnrollmentManager
import ai.jarvis.app.voice.multispeaker.SpeakerRole
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun VoiceEnrollmentDialog(
    isOpen: Boolean,
    initialSpeakerName: String = "Primary User",
    initialRole: SpeakerRole = SpeakerRole.PRIMARY_USER,
    onDismiss: () -> Unit,
    onEnrollmentComplete: () -> Unit
) {
    if (!isOpen) return

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val enrollmentManager = remember { MultiVoiceEnrollmentManager(context) }
    val voiceRecorder = remember { VoiceRecorder(context) }
    val ttsManager = remember { TextToSpeechManager(context) }

    var speakerName by remember { mutableStateOf(initialSpeakerName) }
    var selectedRole by remember { mutableStateOf(initialRole) }
    var consentChecked by remember { mutableStateOf(true) }

    var currentStep by remember { mutableIntStateOf(0) }
    var isRecording by remember { mutableStateOf(false) }
    var liveRms by remember { mutableFloatStateOf(0f) }
    var statusMessage by remember { mutableStateOf("Record button dabaiye aur screen par likha sentence boliye.") }
    var isEnrollmentFinished by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val infiniteTransition = rememberInfiniteTransition(label = "micPulse")
    val micPulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isRecording) 1.25f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "micScale"
    )

    Dialog(
        onDismissRequest = {
            if (!isRecording) {
                voiceRecorder.stopRecording()
                enrollmentManager.cancelEnrollment()
                onDismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .clip(RoundedCornerShape(20.dp))
                .background(ObsidianBackground)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp))
                .padding(20.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {

                // Top Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(ObsidianElevated)
                                .border(1.dp, AccentSilverCyan.copy(alpha = 0.5f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.RecordVoiceOver,
                                contentDescription = null,
                                tint = AccentSilverCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "ENROLL VOICE PROFILE",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = "Multi-Speaker Biometric Profile",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(ObsidianElevated)
                            .clickable {
                                voiceRecorder.stopRecording()
                                enrollmentManager.cancelEnrollment()
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close",
                            tint = TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (isEnrollmentFinished) {
                    // Success Screen
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(vertical = 24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = "Success",
                            tint = TelemetryActive,
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "VOICE PROFILE ENROLLED!",
                            color = TelemetryActive,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Speaker '$speakerName' ($selectedRole) is now recognized and stored securely.",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(AccentSilverCyan)
                                .clickable {
                                    onEnrollmentComplete()
                                    onDismiss()
                                }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "DONE",
                                color = ObsidianBackground,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    // Speaker Name and Role configuration if step == 0
                    if (currentStep == 0 && !isRecording) {
                        OutlinedTextField(
                            value = speakerName,
                            onValueChange = { speakerName = it },
                            label = { Text("Speaker Name", color = TextSecondary, fontSize = 11.sp) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedBorderColor = AccentSilverCyan,
                                unfocusedBorderColor = ObsidianBorder
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Role Selector Pills
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(SpeakerRole.PRIMARY_USER, SpeakerRole.FAMILY, SpeakerRole.FRIEND).forEach { role ->
                                val isSel = (selectedRole == role)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSel) AccentSilverCyan.copy(alpha = 0.2f) else ObsidianElevated)
                                        .border(1.dp, if (isSel) AccentSilverCyan else ObsidianBorder, RoundedCornerShape(8.dp))
                                        .clickable { selectedRole = role }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = role.name.replace("_", " "),
                                        color = if (isSel) AccentSilverCyan else TextSecondary,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Consent Checkbox
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(ObsidianElevated)
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = consentChecked,
                                onCheckedChange = { consentChecked = it },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = AccentSilverCyan,
                                    uncheckedColor = TextMuted,
                                    checkmarkColor = ObsidianBackground
                                )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "I have this person's knowledge and consent to enroll their voice profile.",
                                color = TextSecondary,
                                fontSize = 10.sp,
                                lineHeight = 13.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    // Step Indicator
                    val totalSteps = enrollmentManager.getTotalSteps()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (i in 0 until totalSteps) {
                            val isCompleted = i < currentStep
                            val isCurrent = i == currentStep
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        when {
                                            isCompleted -> TelemetryActive
                                            isCurrent -> AccentSilverCyan
                                            else -> ObsidianBorder
                                        }
                                    )
                            )
                            if (i < totalSteps - 1) Spacer(modifier = Modifier.width(6.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Sentence Card
                    val currentPrompt = enrollmentManager.getCurrentPrompt()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(ObsidianElevated)
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                            .padding(16.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "STEP ${currentStep + 1} OF $totalSteps",
                                color = AccentSilverCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "\"${currentPrompt?.promptText ?: ""}\"",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = currentPrompt?.hindiGuide ?: "",
                                color = AccentSilverCyan,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Audio Meter Visualizer
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val barCount = 18
                        for (b in 0 until barCount) {
                            val heightRatio = if (isRecording) {
                                (liveRms * (1f + (b % 5) * 0.25f)).coerceIn(0.15f, 1f)
                            } else {
                                0.12f
                            }
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height((24 * heightRatio).dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (isRecording) AccentSilverCyan else ObsidianBorder)
                            )
                            if (b < barCount - 1) Spacer(modifier = Modifier.width(4.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = statusMessage,
                        color = if (errorMessage != null) TelemetryAlert else TextSecondary,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 15.sp
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Big Mic Button
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .scale(if (isRecording) micPulseScale else 1f)
                            .clip(CircleShape)
                            .background(if (isRecording) TelemetryAlert else AccentSilverCyan)
                            .clickable(enabled = !isRecording && consentChecked) {
                                errorMessage = null
                                isRecording = true
                                statusMessage = "Listening... Kripya saaf aawaz mein boliye 🎙️"

                                if (currentStep == 0) {
                                    enrollmentManager.startEnrollment(speakerName, selectedRole, consentChecked)
                                }

                                voiceRecorder.startRecording(
                                    scope = coroutineScope,
                                    durationMs = 3800L,
                                    onRmsUpdate = { rms -> liveRms = rms },
                                    onComplete = { pcmSamples ->
                                        isRecording = false
                                        liveRms = 0f
                                        val isDone = enrollmentManager.submitAudioSample(pcmSamples)
                                        if (isDone) {
                                            isEnrollmentFinished = true
                                            statusMessage = "Voice profile created successfully!"
                                            coroutineScope.launch {
                                                ttsManager.speak("Speaker $speakerName ki aawaz successfully enroll ho gayi hai!")
                                            }
                                        } else {
                                            currentStep = enrollmentManager.getCurrentStepIndex()
                                            statusMessage = "Sentence ${currentStep} record ho gaya! Ab agla sentence boliye."
                                        }
                                    },
                                    onError = { err ->
                                        isRecording = false
                                        liveRms = 0f
                                        errorMessage = err
                                        statusMessage = "Error: $err"
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Mic,
                            contentDescription = "Record Voice",
                            tint = ObsidianBackground,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = if (isRecording) "RECORDING... (BOLIYE)" else "TAP TO RECORD (रिकॉर्ड करें)",
                        color = if (isRecording) TelemetryAlert else AccentSilverCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}
