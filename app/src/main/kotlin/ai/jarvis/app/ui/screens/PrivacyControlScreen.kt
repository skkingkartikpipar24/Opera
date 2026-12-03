package ai.jarvis.app.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.jarvis.app.permission.notification.NotificationAccessManager
import ai.jarvis.app.permission.special.SpecialAccessManager
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService
import ai.jarvis.app.service.notification.JarvisNotificationListenerService
import ai.jarvis.app.service.voice.JarvisVoiceService
import ai.jarvis.app.ui.components.StatusBadge
import ai.jarvis.app.ui.theme.AccentSilverCyan
import ai.jarvis.app.ui.theme.ObsidianBackground
import ai.jarvis.app.ui.theme.ObsidianBorder
import ai.jarvis.app.ui.theme.ObsidianElevated
import ai.jarvis.app.ui.theme.ObsidianSurface
import ai.jarvis.app.ui.theme.TelemetryActive
import ai.jarvis.app.ui.theme.TelemetryWarning
import ai.jarvis.app.ui.theme.TextMuted
import ai.jarvis.app.ui.theme.TextPrimary
import ai.jarvis.app.ui.theme.TextSecondary

@Composable
fun PrivacyControlScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    val notificationManager = remember { NotificationAccessManager(context) }
    val isNotifConnected by JarvisNotificationListenerService.isConnected.collectAsState()
    val isA11yRunning by JarvisAccessibilityService.isRunning.collectAsState()
    val isVoiceRunning by JarvisVoiceService.isServiceRunning.collectAsState()

    var filterFinancial by remember {
        mutableStateOf(notificationManager.isFilterSensitiveFinancialEnabled())
    }

    var whatsappExcluded by remember {
        mutableStateOf(notificationManager.isPackageExcluded("com.whatsapp"))
    }
    var telegramExcluded by remember {
        mutableStateOf(notificationManager.isPackageExcluded("org.telegram.messenger"))
    }
    var paytmExcluded by remember {
        mutableStateOf(notificationManager.isPackageExcluded("net.one97.paytm"))
    }
    var gpayExcluded by remember {
        mutableStateOf(notificationManager.isPackageExcluded("com.google.android.apps.nbu.paisa.user"))
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBackground)
            .verticalScroll(scrollState)
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        // Navigation Bar Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(40.dp)
                    .background(ObsidianSurface, RoundedCornerShape(10.dp))
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = TextPrimary
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column {
                Text(
                    text = "PRIVACY & SECURITY CONTROLS",
                    color = TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.SansSerif,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "HARDWARE SENSORS & EXCLUSION SHIELD",
                    color = AccentSilverCyan,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Live Sensor Sentinel Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(ObsidianSurface)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
                .padding(18.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = AccentSilverCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "LIVE SENSOR SENTINEL",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    StatusBadge(
                        label = if (isVoiceRunning) "MIC ACTIVE" else "MIC DORMANT",
                        dotColor = if (isVoiceRunning) TelemetryWarning else TelemetryActive
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                SensorStatusRow(
                    label = "Voice Core Service",
                    status = if (isVoiceRunning) "RUNNING (FOREGROUND)" else "STOPPED",
                    isActive = isVoiceRunning
                )
                SensorStatusRow(
                    label = "Notification Listener",
                    status = if (isNotifConnected) "BOUND & ACTIVE" else "DISCONNECTED",
                    isActive = isNotifConnected
                )
                SensorStatusRow(
                    label = "Accessibility Core",
                    status = if (isA11yRunning) "ACTIVE IN BACKGROUND" else "DISCONNECTED",
                    isActive = isA11yRunning
                )

                if (isVoiceRunning) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = {
                            JarvisVoiceService.stop(context)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TelemetryWarning),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MicOff,
                            contentDescription = null,
                            tint = ObsidianBackground,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "FORCE STOP VOICE HARDWARE",
                            color = ObsidianBackground,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Notification Privacy Exclusions
        Text(
            text = "NOTIFICATION PRIVACY EXCLUSIONS",
            color = TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp
        )
        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(ObsidianSurface)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                PrivacyToggleRow(
                    title = "Filter Banking & Sensitive OTPs",
                    subtitle = "Automatically ignores OTPs, transaction alerts, and passwords",
                    checked = filterFinancial,
                    onCheckedChange = {
                        filterFinancial = it
                        notificationManager.setFilterSensitiveFinancial(it)
                    }
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(ObsidianBorder)
                )

                PrivacyToggleRow(
                    title = "Exclude WhatsApp",
                    subtitle = "Never inspect or summarize WhatsApp personal messages",
                    checked = whatsappExcluded,
                    onCheckedChange = {
                        whatsappExcluded = it
                        notificationManager.setPackageExcluded("com.whatsapp", it)
                    }
                )

                PrivacyToggleRow(
                    title = "Exclude Telegram",
                    subtitle = "Never inspect or summarize Telegram conversations",
                    checked = telegramExcluded,
                    onCheckedChange = {
                        telegramExcluded = it
                        notificationManager.setPackageExcluded("org.telegram.messenger", it)
                    }
                )

                PrivacyToggleRow(
                    title = "Exclude Google Pay",
                    subtitle = "Completely bypass UPI and payment confirmations",
                    checked = gpayExcluded,
                    onCheckedChange = {
                        gpayExcluded = it
                        notificationManager.setPackageExcluded("com.google.android.apps.nbu.paisa.user", it)
                    }
                )

                PrivacyToggleRow(
                    title = "Exclude Paytm",
                    subtitle = "Completely bypass Paytm wallet and banking notifications",
                    checked = paytmExcluded,
                    onCheckedChange = {
                        paytmExcluded = it
                        notificationManager.setPackageExcluded("net.one97.paytm", it)
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Security Commitment Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(ObsidianElevated)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = Icons.Outlined.Security,
                    contentDescription = null,
                    tint = AccentSilverCyan,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "ZERO-REMOTE EXCLUSION AUDIT",
                        color = AccentSilverCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Exclusion filters operate at the OS listener level before notification text reaches any memory buffer. You maintain absolute control over what JARVIS sees.",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // System Settings Revocation Button
        Button(
            onClick = {
                SpecialAccessManager.openAppSettings(context)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ObsidianElevated),
            border = androidx.compose.foundation.BorderStroke(1.dp, ObsidianBorder),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(
                text = "MANAGE PERMISSIONS IN SYSTEM SETTINGS",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun SensorStatusRow(label: String, status: String, isActive: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = TextSecondary,
            fontSize = 12.sp
        )
        Text(
            text = status,
            color = if (isActive) TelemetryActive else TextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun PrivacyToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = TextSecondary,
                fontSize = 12.sp
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBackground,
                checkedTrackColor = AccentSilverCyan,
                uncheckedThumbColor = TextMuted,
                uncheckedTrackColor = ObsidianElevated,
                uncheckedBorderColor = ObsidianBorder
            )
        )
    }
}
