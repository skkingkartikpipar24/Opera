package ai.jarvis.app.ui.screens

import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.widget.ImageView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.UploadFile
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import ai.jarvis.app.R
import ai.jarvis.app.floating.FloatingCharacterManager
import ai.jarvis.app.floating.FloatingPoseEntry
import ai.jarvis.app.floating.PoseMediaType
import kotlinx.coroutines.launch
import java.io.File

private val NeonPurple = Color(0xFFA855F7)
private val DeepPurple = Color(0xFF7C3AED)
private val StudioBg = Color(0xFF07060B)
private val StudioCard = Color(0xFF12101B)
private val StudioBorder = Color(0xFF2B2440)

@Composable
fun FloatingPoseStudioScreen(
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val charManager = remember { FloatingCharacterManager.getInstance(context) }
    val posesVersion by charManager.posesVersion.collectAsState()

    var selectedFeeling by remember { mutableStateOf("idle") }
    var autoRemoveBlackBg by remember { mutableStateOf(true) }
    var trialEntry by remember { mutableStateOf<FloatingPoseEntry?>(null) }
    var statusMsg by remember { mutableStateOf("") }
    var isImporting by remember { mutableStateOf(false) }

    val activePreviewEntry = remember(selectedFeeling, trialEntry, posesVersion) {
        trialEntry?.takeIf { it.feeling == selectedFeeling } ?: charManager.getPose(selectedFeeling)
    }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isImporting = true
            statusMsg = "Processing pose & removing black background..."
            scope.launch {
                val imported = charManager.importPoseFromUri(
                    uri = uri,
                    feeling = selectedFeeling,
                    autoRemoveBlackBg = autoRemoveBlackBg,
                    commitImmediately = false
                )
                isImporting = false
                if (imported != null) {
                    trialEntry = imported
                    statusMsg = "Trial ready (${imported.mediaType.name})! Preview below and tap SET OK."
                } else {
                    statusMsg = "Could not load selected file."
                }
            }
        }
    }

    val feelingLabels = listOf(
        "idle" to "Idle",
        "blink" to "Eye Blink",
        "happy" to "Happy",
        "sad" to "Sad",
        "angry" to "Gussa / Naraj",
        "sorry" to "Sorry",
        "working" to "Working",
        "speaking" to "Speaking",
        "listening" to "Listening"
    )

    val floatAnim = rememberInfiniteTransition(label = "poseFloat")
    val floatOffset by floatAnim.animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "floatY"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBg)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onNavigateBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Column {
                Text(
                    text = "Floating Character Studio",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Upload PNG, GIF, or Video pose • Zero Cloud Build",
                    color = Color(0xFFA78BFA),
                    fontSize = 11.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "1. Select Feeling / Pose",
            color = Color(0xFFE2E8F0),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            feelingLabels.forEach { (key, label) ->
                val isSelected = selectedFeeling == key
                val hasCustom = remember(key, posesVersion) { charManager.getPose(key) != null }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (isSelected) DeepPurple else StudioCard)
                        .border(
                            1.dp,
                            if (isSelected) NeonPurple else if (hasCustom) Color(0xFF10B981) else StudioBorder,
                            RoundedCornerShape(20.dp)
                        )
                        .clickable {
                            selectedFeeling = key
                            trialEntry = null
                            statusMsg = ""
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = if (hasCustom) "$label ✓" else label,
                        color = if (isSelected) Color.White else Color(0xFFCBD5E1),
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Black BG Removal Toggle + Upload Button
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(StudioCard)
                .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-Remove Black Background",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Keeps dark hoodie/hair intact, removes outer black box",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp
                    )
                }
                Switch(
                    checked = autoRemoveBlackBg,
                    onCheckedChange = { autoRemoveBlackBg = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = NeonPurple
                    )
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(DeepPurple)
                        .clickable(enabled = !isImporting) {
                            pickerLauncher.launch(arrayOf("image/*", "video/*"))
                        }
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.UploadFile,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isImporting) "Processing..." else "Upload Image / GIF / Video",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1E1B2E))
                        .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                        .clickable {
                            charManager.clearPose(selectedFeeling)
                            trialEntry = null
                            statusMsg = "Reset '$selectedFeeling' pose to default."
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Reset",
                        tint = Color(0xFFFCA5A5),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (statusMsg.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = statusMsg,
                    color = Color(0xFF34D399),
                    fontSize = 11.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "2. Live Floating Trial Preview",
            color = Color(0xFFE2E8F0),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(8.dp))

        // Live Floating Stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(290.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF23133A), StudioBg)
                    )
                )
                .border(1.dp, StudioBorder, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) {
            // Subtle floating shadow beneath shoes
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp)
                    .width(74.dp)
                    .height(12.dp)
                    .clip(CircleShape)
                    .background(Color(0x88000000))
            )

            // Soft neon purple ambient glow
            Box(
                modifier = Modifier
                    .size(190.dp)
                    .offset(y = floatOffset.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color(0x55A855F7), Color.Transparent)
                        )
                    )
            )

            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.offset(y = floatOffset.dp)
            ) {
                val entry = activePreviewEntry
                if (entry == null || !File(entry.filePath).exists()) {
                    Image(
                        painter = painterResource(id = R.drawable.opera_char_idle),
                        contentDescription = "OPERA Character",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.height(235.dp)
                    )
                } else if (entry.mediaType == PoseMediaType.GIF && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    AndroidView(
                        factory = { ctx ->
                            ImageView(ctx).apply {
                                scaleType = ImageView.ScaleType.FIT_CENTER
                                try {
                                    val src = ImageDecoder.createSource(File(entry.filePath))
                                    val d = ImageDecoder.decodeDrawable(src)
                                    setImageDrawable(d)
                                    if (d is AnimatedImageDrawable) d.start()
                                } catch (_: Exception) {}
                            }
                        },
                        modifier = Modifier
                            .width(120.dp)
                            .height(235.dp)
                    )
                } else if (entry.mediaType == PoseMediaType.IMAGE) {
                    val bmp = remember(entry.filePath) { BitmapFactory.decodeFile(entry.filePath) }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Trial Pose",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.height(235.dp)
                        )
                    }
                } else {
                    Text(
                        text = "Video Pose Ready\n(${File(entry.filePath).name})",
                        color = Color(0xFFD8B4FE),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(24.dp)
                    )
                }

                // Sample mouth speech preview
                Text(
                    text = "Hey Boss! ($selectedFeeling)",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 24.dp, start = 6.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // SET OK Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(if (trialEntry != null) Color(0xFF10B981) else NeonPurple)
                .clickable {
                    val t = trialEntry
                    if (t != null) {
                        charManager.promoteTrialPose(t)
                        trialEntry = null
                        statusMsg = "Pose '${t.feeling}' saved & live on floating character!"
                    } else {
                        charManager.setActiveFeeling(selectedFeeling)
                        statusMsg = "Active feeling set to '$selectedFeeling'!"
                    }
                    onNavigateBack()
                }
                .padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (trialEntry != null) "SET OK (SAVE & APPLY LIVE)" else "SET ACTIVE FEELING",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
