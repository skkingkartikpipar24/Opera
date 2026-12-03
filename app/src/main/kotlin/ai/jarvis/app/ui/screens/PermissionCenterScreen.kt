package ai.jarvis.app.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeviceHub
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.jarvis.app.permission.PermissionManager
import ai.jarvis.app.permission.model.JarvisFeature
import ai.jarvis.app.permission.model.JarvisPermission
import ai.jarvis.app.permission.model.PermissionCategory
import ai.jarvis.app.permission.model.PermissionReadiness
import ai.jarvis.app.permission.model.PermissionStatus
import ai.jarvis.app.permission.model.PermissionType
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
fun PermissionCenterScreen(
    permissionManager: PermissionManager,
    onPermissionSelected: (JarvisPermission) -> Unit,
    onRequestBatchRuntimePermissions: (List<String>) -> Unit,
    onNavigateToPrivacy: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val categoryFilterScroll = rememberScrollState()

    val permissions by permissionManager.permissions.collectAsState()
    val features by permissionManager.features.collectAsState()
    val readiness by permissionManager.readiness.collectAsState()
    val deviceInfo by permissionManager.deviceInfo.collectAsState()

    var selectedCategory by remember { mutableStateOf<PermissionCategory?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBackground)
            .verticalScroll(scrollState)
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        // Section Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "PERMISSION CENTER",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.SansSerif,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Step 02 // Device Access & Security Gateway",
                    color = TextMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            IconButton(
                onClick = { permissionManager.refresh(context) },
                modifier = Modifier
                    .size(36.dp)
                    .background(ObsidianSurface, RoundedCornerShape(8.dp))
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(8.dp))
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = "Refresh",
                    tint = AccentSilverCyan,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Device Runtime Telemetry Pill
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ObsidianSurface)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${deviceInfo.deviceModel} • Android ${deviceInfo.androidRelease} (API ${deviceInfo.apiLevel})",
                    color = AccentSilverCyan,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold
                )

                if (deviceInfo.isColorOs) {
                    Box(
                        modifier = Modifier
                            .background(ObsidianElevated, RoundedCornerShape(4.dp))
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "COLOROS COMPLIANT",
                            color = TelemetryActive,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Overall Readiness Diagnostic Gauge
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
                    Column {
                        Text(
                            text = "SYSTEM ACCESS READINESS",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${readiness.scorePercent}% OPERATIONAL",
                            color = TextPrimary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.SansSerif
                        )
                    }

                    StatusBadge(
                        label = if (readiness.scorePercent >= 80) "READY" else "RESTRICTED",
                        dotColor = if (readiness.scorePercent >= 80) TelemetryActive else TelemetryWarning
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                LinearProgressIndicator(
                    progress = readiness.scorePercent / 100f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = AccentSilverCyan,
                    trackColor = ObsidianElevated
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ReadinessMetricItem("GRANTED", "${readiness.grantedCount}", TelemetryActive)
                    ReadinessMetricItem("MISSING", "${readiness.missingCount}", TelemetryWarning)
                    ReadinessMetricItem("SPECIAL", "${readiness.specialAccessCount}", AccentSilverCyan)
                    ReadinessMetricItem("UNSUPPORTED", "${readiness.unsupportedCount}", TextMuted)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Quick Actions Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // One-tap Request All Runtime
            val missingRuntimePerms = permissions
                .filter { it.type == PermissionType.RUNTIME && it.status != PermissionStatus.GRANTED && it.isSupportedOnDevice }
                .flatMap { it.manifestPermissions }

            Button(
                onClick = {
                    if (missingRuntimePerms.isNotEmpty()) {
                        onRequestBatchRuntimePermissions(missingRuntimePerms)
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp),
                enabled = missingRuntimePerms.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentSilverCyan,
                    disabledContainerColor = ObsidianElevated
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = if (missingRuntimePerms.isNotEmpty()) "REQUEST RUNTIME" else "ALL GRANTED",
                    color = if (missingRuntimePerms.isNotEmpty()) ObsidianBackground else TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }

            // OPPO / ColorOS Autostart
            Button(
                onClick = { permissionManager.launchOppoAutostart(context) },
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ObsidianSurface),
                border = androidx.compose.foundation.BorderStroke(1.dp, ObsidianBorder),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = "OPPO PERSISTENCE",
                    color = TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }

            // Privacy Controls
            IconButton(
                onClick = onNavigateToPrivacy,
                modifier = Modifier
                    .size(44.dp)
                    .background(ObsidianSurface, RoundedCornerShape(10.dp))
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
            ) {
                Icon(
                    imageVector = Icons.Outlined.Security,
                    contentDescription = "Privacy Shield",
                    tint = AccentSilverCyan,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Category Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(categoryFilterScroll),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CategoryChip(
                label = "ALL (${permissions.size})",
                isSelected = selectedCategory == null,
                onClick = { selectedCategory = null }
            )

            PermissionCategory.values().forEach { category ->
                val count = permissions.count { it.category == category }
                CategoryChip(
                    label = "${category.displayName.uppercase()} ($count)",
                    isSelected = selectedCategory == category,
                    onClick = { selectedCategory = category }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Permissions List
        val filteredPermissions = if (selectedCategory == null) {
            permissions
        } else {
            permissions.filter { it.category == selectedCategory }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            filteredPermissions.forEach { permission ->
                PermissionCard(
                    permission = permission,
                    onClick = { onPermissionSelected(permission) },
                    onActionClick = {
                        if (permission.type == PermissionType.RUNTIME && permission.status != PermissionStatus.PERMANENTLY_DENIED) {
                            onRequestBatchRuntimePermissions(permission.manifestPermissions)
                        } else {
                            permissionManager.launchSpecialPermission(context, permission)
                        }
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Feature Dependency Matrix
        Text(
            text = "PLANNED FEATURE DEPENDENCIES",
            color = TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp
        )
        Spacer(modifier = Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            features.forEach { feature ->
                FeatureDependencyCard(feature = feature)
            }
        }
    }
}

@Composable
private fun ReadinessMetricItem(label: String, count: String, color: Color) {
    Column {
        Text(
            text = label,
            color = TextMuted,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = count,
            color = color,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun CategoryChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected) AccentSilverCyan else ObsidianSurface)
            .border(
                1.dp,
                if (isSelected) AccentSilverCyan else ObsidianBorder,
                RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            color = if (isSelected) ObsidianBackground else TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun PermissionCard(
    permission: JarvisPermission,
    onClick: () -> Unit,
    onActionClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianSurface)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .background(ObsidianElevated, RoundedCornerShape(4.dp))
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = permission.category.code,
                            color = AccentSilverCyan,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = permission.title,
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = permission.subtitle,
                    color = TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            // Action Pill
            when (permission.status) {
                PermissionStatus.GRANTED -> {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(ObsidianElevated)
                            .border(1.dp, TelemetryActive.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                tint = TelemetryActive,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "ACTIVE",
                                color = TelemetryActive,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
                PermissionStatus.DENIED -> {
                    Button(
                        onClick = onActionClick,
                        modifier = Modifier.height(34.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentSilverCyan),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = "GRANT",
                            color = ObsidianBackground,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
                PermissionStatus.SPECIAL_REQUIRED -> {
                    Button(
                        onClick = onActionClick,
                        modifier = Modifier.height(34.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ObsidianElevated),
                        border = androidx.compose.foundation.BorderStroke(1.dp, AccentSilverCyan),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = "SETUP",
                            color = AccentSilverCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
                PermissionStatus.PERMANENTLY_DENIED -> {
                    Button(
                        onClick = onActionClick,
                        modifier = Modifier.height(34.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ObsidianElevated),
                        border = androidx.compose.foundation.BorderStroke(1.dp, TelemetryWarning),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = "SETTINGS",
                            color = TelemetryWarning,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
                PermissionStatus.UNSUPPORTED -> {
                    Text(
                        text = "N/A",
                        color = TextMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun FeatureDependencyCard(feature: JarvisFeature) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ObsidianSurface)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
            .padding(14.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = feature.name,
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )

                StatusBadge(
                    label = if (feature.isReady) "READY" else "LOCKED",
                    dotColor = if (feature.isReady) TelemetryActive else TelemetryWarning
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = feature.description,
                color = TextSecondary,
                fontSize = 11.sp
            )

            if (!feature.isReady && feature.missingPermissions.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Requires: ",
                        color = TextMuted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = feature.missingPermissions.joinToString(", "),
                        color = TelemetryWarning,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
