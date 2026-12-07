package ai.jarvis.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import ai.jarvis.app.selfmod.MemoryEntry
import ai.jarvis.app.selfmod.MemoryVaultManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val MemBg = Color(0xFF07080F)
private val MemCard = Color(0xFF12131F)
private val MemBorder = Color(0xFF282B42)
private val MemAccent = Color(0xFF38BDF8)
private val MemAiBadge = Color(0xFFA855F7)

@Composable
fun MemoryBarScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val vault = remember { MemoryVaultManager.getInstance(context) }
    val memories by vault.memories.collectAsState()

    var titleText by remember { mutableStateOf("") }
    var contentText by remember { mutableStateOf("") }
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var pendingFileName by remember { mutableStateOf<String?>(null) }

    val anyFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {}
            pendingUri = uri
            pendingFileName = uri.lastPathSegment?.substringAfterLast('/') ?: "Attached File"
        }
    }

    val dateFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MemBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0D0E18))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MemCard)
                    .clickable { onNavigateBack() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Icon(
                imageVector = Icons.Outlined.Psychology,
                contentDescription = null,
                tint = MemAccent,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "MEMORY BAR",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                Text(
                    text = "PERMANENT AI + USER VAULT • ALL CHATS",
                    color = MemAccent.copy(alpha = 0.8f),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(MemAccent.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "${memories.size} ITEMS",
                    color = MemAccent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MemBorder)
        )

        // Add Memory Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MemCard)
                .border(1.dp, MemBorder, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Add Memory / File for OPERA",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0A0B14))
                    .border(1.dp, MemBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                if (titleText.isEmpty()) {
                    Text(
                        text = "Title (e.g. My Resume, Favorite Color, WiFi Note...)",
                        color = Color(0xFF6B7280),
                        fontSize = 13.sp
                    )
                }
                BasicTextField(
                    value = titleText,
                    onValueChange = { titleText = it },
                    textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                    cursorBrush = SolidColor(MemAccent),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp, max = 120.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0A0B14))
                    .border(1.dp, MemBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                if (contentText.isEmpty()) {
                    Text(
                        text = "Jo yaad rakhna hai woh yahan likhein...",
                        color = Color(0xFF6B7280),
                        fontSize = 13.sp
                    )
                }
                BasicTextField(
                    value = contentText,
                    onValueChange = { contentText = it },
                    textStyle = TextStyle(color = Color.White, fontSize = 13.sp, lineHeight = 18.sp),
                    cursorBrush = SolidColor(MemAccent),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (pendingFileName != null) {
                Text(
                    text = "Attached: $pendingFileName",
                    color = MemAccent,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1A1D2E))
                        .clickable { anyFileLauncher.launch(arrayOf("*/*")) }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AttachFile,
                        contentDescription = "Attach Media",
                        tint = MemAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (pendingUri == null) "Attach Any File" else "Change File",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MemAccent)
                        .clickable {
                            if (titleText.isBlank() && contentText.isBlank() && pendingUri == null) {
                                Toast.makeText(context, "Kuch text ya file add karein", Toast.LENGTH_SHORT).show()
                                return@clickable
                            }
                            vault.addMemory(
                                title = titleText,
                                content = contentText,
                                addedBy = "USER",
                                attachedUri = pendingUri
                            )
                            titleText = ""
                            contentText = ""
                            pendingUri = null
                            pendingFileName = null
                            Toast.makeText(context, "Memory Bar me save ho gaya!", Toast.LENGTH_SHORT).show()
                        }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Save,
                        contentDescription = "Save Memory",
                        tint = Color.Black,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Save Memory",
                        color = Color.Black,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Memory List (Shared across all new chats)
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 18.dp)
        ) {
            if (memories.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MemCard)
                            .border(1.dp, MemBorder, RoundedCornerShape(14.dp))
                            .padding(18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Memory Bar khali hai. User ya AI jo bhi yahan add karega woh har new chat me permanent rahega.",
                            color = Color(0xFF9CA3AF),
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            }

            items(memories, key = { it.id }) { entry ->
                MemoryEntryCard(
                    entry = entry,
                    formattedDate = dateFmt.format(Date(entry.createdAtMillis)),
                    onOpenMedia = {
                        entry.mediaFilePath?.let { path ->
                            try {
                                val f = File(path)
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                                val openIntent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, entry.mediaMimeType ?: "*/*")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(openIntent)
                            } catch (e: Exception) {
                                Toast.makeText(context, "Cannot open file: ${e.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onDelete = { vault.deleteMemory(entry.id) }
                )
            }
        }
    }
}

@Composable
private fun MemoryEntryCard(
    entry: MemoryEntry,
    formattedDate: String,
    onOpenMedia: () -> Unit,
    onDelete: () -> Unit
) {
    val isAi = entry.addedBy.equals("AI", ignoreCase = true)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MemCard)
            .border(1.dp, MemBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background((if (isAi) MemAiBadge else MemAccent).copy(alpha = 0.16f))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (isAi) "AI SAVED" else "USER",
                    color = if (isAi) MemAiBadge else MemAccent,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = entry.title,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF231620))
                    .clickable { onDelete() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "Delete memory",
                    tint = Color(0xFFF87171),
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        if (entry.content.isNotBlank()) {
            Text(
                text = entry.content,
                color = Color(0xFFD1D5DB),
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }

        if (!entry.mediaFileName.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1A1D2E))
                    .clickable { onOpenMedia() }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.AttachFile,
                    contentDescription = null,
                    tint = MemAccent,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${entry.mediaFileName} (${entry.mediaMimeType ?: "file"}) • Tap to open",
                    color = MemAccent,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Text(
            text = formattedDate,
            color = Color(0xFF6B7280),
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}
