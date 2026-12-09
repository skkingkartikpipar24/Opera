package ai.jarvis.app.ui.screens

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.jarvis.app.agent.AgentTurnState
import ai.jarvis.app.data.local.entity.ConversationEntity
import ai.jarvis.app.model.ChatMessage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sin
import ai.jarvis.app.model.JarvisVoiceState
import ai.jarvis.app.ui.theme.ChatGptDarkAccent
import ai.jarvis.app.ui.theme.ChatGptDarkBg
import ai.jarvis.app.ui.theme.ChatGptDarkBubble
import ai.jarvis.app.ui.theme.ChatGptDarkComposer
import ai.jarvis.app.ui.theme.ChatGptDarkLine
import ai.jarvis.app.ui.theme.ChatGptDarkMuted
import ai.jarvis.app.ui.theme.ChatGptDarkPanel
import ai.jarvis.app.ui.theme.ChatGptDarkText
import ai.jarvis.app.ui.theme.ChatGptLightAccent
import ai.jarvis.app.ui.theme.ChatGptLightBg
import ai.jarvis.app.ui.theme.ChatGptLightBubble
import ai.jarvis.app.ui.theme.ChatGptLightComposer
import ai.jarvis.app.ui.theme.ChatGptLightLine
import ai.jarvis.app.ui.theme.ChatGptLightMuted
import ai.jarvis.app.ui.theme.ChatGptLightPanel
import ai.jarvis.app.ui.theme.ChatGptLightText
import kotlinx.coroutines.launch

/**
 * ConversationScreen: EXACT implementation matching reference mockups.
 * - Clean status bar handling: statusBarsPadding + full immersive display
 * - Single '+' media action button that smoothly slides out Camera, Gallery, and Files options
 * - Dynamic auto-expanding text box that grows vertically with prompt length
 * - Left-aligned assistant with OpenAI flower/gear logo + bold ChatGPT header
 * - Right-aligned user rounded bubble
 * - Suggestion cards & DeepThink / Search pills
 */
@Composable
fun ConversationScreen(
    messages: List<ChatMessage>,
    isThinking: Boolean,
    userName: String = "Username",
    activeModelName: String = "OPERA",
    agentTurnState: AgentTurnState = AgentTurnState.Idle,
    cooldownSeconds: Long = 0L,
    isDarkTheme: Boolean = true,
    onToggleTheme: () -> Unit = {},
    onSendMessage: (String) -> Unit,
    onStopGeneration: () -> Unit = {},
    onClearChat: () -> Unit,
    conversations: List<ConversationEntity> = emptyList(),
    activeConversationId: String = "",
    onSelectConversation: (String) -> Unit = {},
    onNewChat: () -> Unit = onClearChat,
    onDeleteConversation: (String) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onConfirmAction: (toolName: String, arguments: Map<String, Any?>, auditLogId: String) -> Unit = { _, _, _ -> },
    onCancelAction: (toolName: String, auditLogId: String) -> Unit = { _, _ -> },
    onRequestPermission: (List<String>) -> Unit = {},
    voiceState: JarvisVoiceState = JarvisVoiceState.IDLE,
    onMicClick: () -> Unit = {},
    onSpeakMessage: (String) -> Unit = {},
    attachedMediaName: String? = null,
    onClearAttachment: () -> Unit = {},
    onCameraAction: () -> Unit = {},
    onGalleryAction: () -> Unit = {},
    onFolderAction: () -> Unit = {},
    liveUiConfig: ai.jarvis.app.selfmod.LiveUiConfig = ai.jarvis.app.selfmod.LiveUiConfig(),
    modifier: Modifier = Modifier
) {
    var inputText by remember { mutableStateOf("") }
    var isDeepThinkActive by remember { mutableStateOf(false) }
    var isSearchActive by remember { mutableStateOf(false) }
    var showMediaSheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()

    // Dynamic Theme Tokens (default design + real-time AI self-editable UI overrides!)
    val bgCol = ai.jarvis.app.selfmod.LiveUiConfig.parseComposeColorOrDefault(
        liveUiConfig.bgColorHex, if (isDarkTheme) ChatGptDarkBg else ChatGptLightBg
    )
    val panelCol = ai.jarvis.app.selfmod.LiveUiConfig.parseComposeColorOrDefault(
        liveUiConfig.panelColorHex, if (isDarkTheme) ChatGptDarkPanel else ChatGptLightPanel
    )
    val bubbleCol = ai.jarvis.app.selfmod.LiveUiConfig.parseComposeColorOrDefault(
        liveUiConfig.bubbleColorHex, if (isDarkTheme) ChatGptDarkBubble else ChatGptLightBubble
    )
    val textCol = ai.jarvis.app.selfmod.LiveUiConfig.parseComposeColorOrDefault(
        liveUiConfig.textColorHex, if (isDarkTheme) ChatGptDarkText else ChatGptLightText
    )
    val mutedCol = ai.jarvis.app.selfmod.LiveUiConfig.parseComposeColorOrDefault(
        liveUiConfig.mutedColorHex, if (isDarkTheme) ChatGptDarkMuted else ChatGptLightMuted
    )
    val lineCol = ai.jarvis.app.selfmod.LiveUiConfig.parseComposeColorOrDefault(
        liveUiConfig.lineColorHex, if (isDarkTheme) ChatGptDarkLine else ChatGptLightLine
    )
    val accentCol = ai.jarvis.app.selfmod.LiveUiConfig.parseComposeColorOrDefault(
        liveUiConfig.accentColorHex, if (isDarkTheme) ChatGptDarkAccent else ChatGptLightAccent
    )
    val composerBg = ai.jarvis.app.selfmod.LiveUiConfig.parseComposeColorOrDefault(
        liveUiConfig.composerBgHex, if (isDarkTheme) ChatGptDarkComposer else ChatGptLightComposer
    )
    val cornerDp = liveUiConfig.cornerRadiusDp.dp
    val bgBitmap = remember(liveUiConfig.chatBackgroundImagePath) {
        val path = liveUiConfig.chatBackgroundImagePath
        if (path.isNotBlank() && java.io.File(path).exists()) {
            try {
                BitmapFactory.decodeFile(path)?.asImageBitmap()
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
    }

    // Auto-scroll when messages update
    LaunchedEffect(messages.size, isThinking, agentTurnState) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    val isDrawerOpen = drawerState.isOpen || drawerState.isAnimationRunning
    val blurRadius by animateDpAsState(targetValue = if (isDrawerOpen) 16.dp else 0.dp, label = "drawerBlur")

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = panelCol,
                modifier = Modifier.width(280.dp)
            ) {
                // ChatGPT Sidebar Drawer
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    // Brand Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OpenAiGearLogo(size = 22.dp, tint = accentCol)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = liveUiConfig.appTitle,
                                color = textCol,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(
                            onClick = { coroutineScope.launch { drawerState.close() } },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Text("✕", color = mutedCol, fontSize = 16.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // "+ New chat" Button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, lineCol, RoundedCornerShape(10.dp))
                            .clickable {
                                onNewChat()
                                coroutineScope.launch { drawerState.close() }
                            }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "New Chat",
                            tint = textCol,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "New chat",
                            color = textCol,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // History Section
                    Text(
                        text = "Recents",
                        color = mutedCol,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                    )

                    if (conversations.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = "No recent chats yet",
                                color = mutedCol,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        val dateFormatter = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(conversations, key = { it.id }) { conv ->
                                val isSelected = conv.id == activeConversationId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) bubbleCol else Color.Transparent)
                                        .clickable {
                                            onSelectConversation(conv.id)
                                            coroutineScope.launch { drawerState.close() }
                                        }
                                        .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = conv.title.ifBlank { "New conversation" },
                                            color = textCol,
                                            fontSize = 13.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = dateFormatter.format(Date(conv.updatedAt)),
                                            color = mutedCol,
                                            fontSize = 10.sp,
                                            maxLines = 1
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteConversation(conv.id) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete chat",
                                            tint = mutedCol,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Drawer Footer: Settings & Profile
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                onOpenSettings()
                                coroutineScope.launch { drawerState.close() }
                            }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF2563EB)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = userName.take(1).uppercase().ifBlank { "U" },
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userName.ifBlank { "User" },
                                color = textCol,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Settings & Preferences",
                                color = mutedCol,
                                fontSize = 11.sp
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Settings",
                            tint = mutedCol,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    ) {
        // Main Screen Surface
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(bgCol)
                .blur(blurRadius)
                .imePadding()
        ) {
            if (bgBitmap != null) {
                Image(
                    bitmap = bgBitmap,
                    contentDescription = "Chat background",
                    contentScale = ContentScale.Crop,
                    alpha = liveUiConfig.chatBackgroundOpacity.coerceIn(0.15f, 0.95f),
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(
                modifier = Modifier.fillMaxSize()
            ) {




                // Main Content: Empty State OR Message Stream
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (messages.isEmpty()) {
                        // Empty State matching Screen 1 & Screen 3
                        ExactEmptyStateView(
                            userName = userName,
                            textCol = textCol,
                            mutedCol = mutedCol,
                            lineCol = lineCol,
                            bubbleCol = bubbleCol,
                            onPillClick = { prompt ->
                                inputText = prompt
                            }
                        )
                    } else {
                        // Message Stream matching Screen 2
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            items(messages, key = { it.id }) { msg ->
                                if (msg.isUser) {
                                    ExactUserMessageBubble(
                                        message = msg,
                                        bubbleCol = bubbleCol,
                                        textCol = textCol,
                                        accentCol = accentCol,
                                        isDarkTheme = isDarkTheme,
                                        cornerDp = cornerDp
                                    )
                                } else {
                                    ExactAssistantMessageItem(
                                        message = msg,
                                        appTitle = liveUiConfig.appTitle,
                                        bubbleCol = bubbleCol,
                                        textCol = textCol,
                                        mutedCol = mutedCol,
                                        accentCol = accentCol,
                                        isDarkTheme = isDarkTheme,
                                        cornerDp = cornerDp,
                                        onSpeak = onSpeakMessage
                                    )
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                            }

                            // Generating / Thinking State with cursor dot
                            if (isThinking) {
                                item {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OpenAiGearLogo(size = 20.dp, tint = accentCol)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = liveUiConfig.appTitle,
                                            color = textCol,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        BlinkingDotCursor(color = textCol)
                                    }
                                }
                            }

                            // Action Confirmation Card
                            if (agentTurnState is AgentTurnState.RequiresConfirmation) {
                                item {
                                    ActionConfirmationCard(
                                        state = agentTurnState,
                                        onConfirm = {
                                            onConfirmAction(
                                                agentTurnState.toolName,
                                                agentTurnState.arguments,
                                                agentTurnState.auditLogId
                                            )
                                        },
                                        onCancel = {
                                            onCancelAction(
                                                agentTurnState.toolName,
                                                agentTurnState.auditLogId
                                            )
                                        }
                                    )
                                }
                            }

                            // Missing Permission Card
                            if (agentTurnState is AgentTurnState.RequiresPermission) {
                                item {
                                    ActionMissingPermissionCard(
                                        state = agentTurnState,
                                        onRequestPermission = {
                                            onRequestPermission(agentTurnState.missingPermissions)
                                        },
                                        onCancel = {
                                            onCancelAction(
                                                 agentTurnState.toolName,
                                                agentTurnState.auditLogId
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Above-composer Suggestion Cards (Shown when messages exist, matching Screen 2)
                if (messages.isNotEmpty() && liveUiConfig.showSuggestionCards && liveUiConfig.suggestionCards.isNotEmpty()) {
                    ExactSuggestionCardsRow(
                        bubbleCol = bubbleCol,
                        lineCol = lineCol,
                        textCol = textCol,
                        mutedCol = mutedCol,
                        customCards = liveUiConfig.suggestionCards,
                        onSelectCard = { prompt ->
                            inputText = prompt
                        }
                    )
                }

                // Animated Media Upload Options Card (Camera, Photos, Files, DeepThink, Search)
                AnimatedVisibility(
                    visible = showMediaSheet,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .background(composerBg, shape = RoundedCornerShape(16.dp))
                            .border(1.dp, lineCol, shape = RoundedCornerShape(16.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Existing options: Camera, Gallery, Files
                        MediaUploadOptionsCard(
                            onCameraClick = {
                                showMediaSheet = false
                                onCameraAction()
                            },
                            onGalleryClick = {
                                showMediaSheet = false
                                onGalleryAction()
                            },
                            onFolderClick = {
                                showMediaSheet = false
                                onFolderAction()
                            },
                            composerBg = composerBg,
                            lineCol = lineCol,
                            textCol = textCol,
                            mutedCol = mutedCol
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Bottom Composer Bar with single '+' upload icon & expanding text box
                ExactComposerBar(
                    inputText = inputText,
                    onInputChanged = { inputText = it },
                    placeholderText = liveUiConfig.composerPlaceholder,
                    cornerDp = cornerDp,
                    attachedMediaName = attachedMediaName,
                    onClearAttachment = onClearAttachment,
                    isMediaMenuVisible = showMediaSheet,
                    onToggleMediaMenu = { showMediaSheet = !showMediaSheet },
                    isGenerating = isThinking,
                    isListening = voiceState == JarvisVoiceState.LISTENING,
                    isDarkTheme = isDarkTheme,
                    composerBg = composerBg,
                    lineCol = lineCol,
                    textCol = textCol,
                    mutedCol = mutedCol,
                    accentCol = accentCol,
                    onSend = {
                        val trimmed = inputText.trim()
                        if (trimmed.isNotBlank() || !attachedMediaName.isNullOrBlank()) {
                            val finalMsg = when {
                                isDeepThinkActive -> "[DeepThink] $trimmed"
                                isSearchActive -> "[WebSearch] $trimmed"
                                else -> trimmed
                            }
                            onSendMessage(finalMsg)
                            inputText = ""
                            showMediaSheet = false
                        }
                    },
                    onStop = onStopGeneration,
                    onMicClick = onMicClick
                )

                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

/**
 * Top App Bar matching the mockups:
 * Left: Two-line menu icon
 * Center: "New chat" header
 * Right: New chat icon + User Profile Badge ("A") + Dark/Light toggle
 * With statusBarsPadding to keep status bar time and icons from overlapping.
 */
// Top bar removed or left completely empty as requested

/**
 * Screen 1 & Screen 3 Empty State:
 * Left-aligned bold headline:
 * "HI Username"
 * "Where should we start?"
 * Followed by 4 vertical pill buttons:
 * - Create image
 * - Write anything
 * - Build an idea
 * - Deep Research
 * With subtle centered watermark: "How can I help you today?"
 */
@Composable
fun ExactEmptyStateView(
    userName: String,
    textCol: Color,
    mutedCol: Color,
    lineCol: Color,
    bubbleCol: Color,
    onPillClick: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            Spacer(modifier = Modifier.height(24.dp))

            // Large Headline (Matching Screen 1)
            Text(
                text = "HI ${userName.uppercase().ifBlank { "USERNAME" }}",
                color = textCol,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp
            )
            Text(
                text = "Where should we start?",
                color = textCol,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp
            )

            Spacer(modifier = Modifier.height(26.dp))

            // 4 Vertical Pills (Matching Screen 1)
            val pills = listOf(
                "Create image" to "Generate a realistic cyberpunk scene at night",
                "Write anything" to "Draft a professional response to this message",
                "Build an idea" to "Brainstorm creative video content strategies",
                "Deep Research" to "Analyze Android 15 performance optimization techniques"
            )

            pills.forEach { (label, samplePrompt) ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.dp, lineCol, RoundedCornerShape(20.dp))
                        .background(bubbleCol.copy(alpha = 0.5f))
                        .clickable { onPillClick(samplePrompt) }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = label,
                        color = textCol,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }

        // Center Watermark (Matching Screen 3)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "How can I help you today?",
                color = mutedCol.copy(alpha = 0.8f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal
            )
        }
    }
}

/**
 * Pure glassy water-bubble container with animated internal water waves,
 * meniscus highlight, rising micro-bubbles, and diagonal glass caustic shimmer.
 */
@Composable
fun GlassWaterBubbleBox(
    modifier: Modifier = Modifier,
    cornerDp: androidx.compose.ui.unit.Dp = 20.dp,
    isDarkTheme: Boolean = true,
    tintColor: Color,
    waterAccentColor: Color,
    phaseOffset: Float = 0f,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerDp)
    val infiniteTransition = rememberInfiniteTransition(label = "glassWaterBubble")

    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )
    val shimmerProgress by infiniteTransition.animateFloat(
        initialValue = -0.4f,
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerProgress"
    )
    val bubbleRise by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bubbleRise"
    )

    val glassTop = if (isDarkTheme) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.62f)
    val glassMid = tintColor.copy(alpha = if (isDarkTheme) 0.24f else 0.30f)
    val glassBot = waterAccentColor.copy(alpha = if (isDarkTheme) 0.12f else 0.18f)

    val borderBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isDarkTheme) 0.58f else 0.85f),
            waterAccentColor.copy(alpha = if (isDarkTheme) 0.32f else 0.45f),
            Color.White.copy(alpha = if (isDarkTheme) 0.14f else 0.40f)
        )
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(glassTop, glassMid, glassBot)
                )
            )
            .border(width = 1.dp, brush = borderBrush, shape = shape)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val p1 = wavePhase + phaseOffset
            val p2 = -wavePhase * 1.15f + phaseOffset + 1.8f

            // Back water wave
            val backPath = Path().apply {
                val baseY = h * 0.58f
                val amp = (h * 0.065f).coerceIn(3f, 12f)
                moveTo(0f, h)
                lineTo(0f, baseY)
                var x = 0f
                val step = (w / 24f).coerceAtLeast(6f)
                while (x <= w + step) {
                    val nx = x.coerceAtMost(w)
                    val y = baseY + sin((nx / w) * 2.2f * Math.PI.toFloat() + p2) * amp
                    lineTo(nx, y)
                    x += step
                }
                lineTo(w, h)
                close()
            }
            drawPath(
                path = backPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        waterAccentColor.copy(alpha = if (isDarkTheme) 0.16f else 0.20f),
                        waterAccentColor.copy(alpha = if (isDarkTheme) 0.06f else 0.09f)
                    ),
                    startY = h * 0.50f,
                    endY = h
                )
            )

            // Front water wave + liquid meniscus crest
            val frontPath = Path()
            val crestPath = Path()
            val frontBaseY = h * 0.68f
            val frontAmp = (h * 0.055f).coerceIn(2.5f, 10f)
            frontPath.moveTo(0f, h)
            var fx = 0f
            val fStep = (w / 24f).coerceAtLeast(6f)
            var firstPoint = true
            while (fx <= w + fStep) {
                val nx = fx.coerceAtMost(w)
                val y = frontBaseY + sin((nx / w) * 2.6f * Math.PI.toFloat() + p1) * frontAmp
                if (firstPoint) {
                    frontPath.lineTo(nx, y)
                    crestPath.moveTo(nx, y)
                    firstPoint = false
                } else {
                    frontPath.lineTo(nx, y)
                    crestPath.lineTo(nx, y)
                }
                fx += fStep
            }
            frontPath.lineTo(w, h)
            frontPath.close()

            drawPath(
                path = frontPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        waterAccentColor.copy(alpha = if (isDarkTheme) 0.22f else 0.26f),
                        Color.White.copy(alpha = if (isDarkTheme) 0.06f else 0.14f)
                    ),
                    startY = h * 0.62f,
                    endY = h
                )
            )
            drawPath(
                path = crestPath,
                color = Color.White.copy(alpha = if (isDarkTheme) 0.34f else 0.55f),
                style = Stroke(width = 1.dp.toPx())
            )

            // Rising micro-bubbles inside the water glass
            val bubbleSpecs = listOf(
                Triple(0.18f, 0.0f, 3.2f),
                Triple(0.56f, 0.35f, 2.4f),
                Triple(0.82f, 0.68f, 2.8f)
            )
            bubbleSpecs.forEach { (xFrac, offset, radiusDp) ->
                val progress = (bubbleRise + offset) % 1f
                val cy = h * (0.94f - progress * 0.72f)
                val cx = w * xFrac + sin(p1 + offset * 6f) * 5f
                val r = radiusDp.dp.toPx()
                val alpha = (1f - kotlin.math.abs(progress - 0.5f) * 2f).coerceIn(0f, 1f) * 0.45f
                drawCircle(
                    color = Color.White.copy(alpha = alpha * 0.35f),
                    radius = r,
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = Color.White.copy(alpha = alpha),
                    radius = r,
                    center = Offset(cx, cy),
                    style = Stroke(width = 0.8.dp.toPx())
                )
            }

            // Diagonal glass caustic shimmer
            val shimmerX = w * shimmerProgress
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = if (isDarkTheme) 0.09f else 0.22f),
                        Color.Transparent
                    ),
                    start = Offset(shimmerX - w * 0.28f, 0f),
                    end = Offset(shimmerX + w * 0.28f, h)
                )
            )

            // Top glossy glass specular highlight
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isDarkTheme) 0.20f else 0.42f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = h * 0.32f
                )
            )
        }

        Box(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            content = content
        )
    }
}

/**
 * Screen 2: User Message Bubble (Right-aligned pure glassy water bubble)
 */
@Composable
fun ExactUserMessageBubble(
    message: ChatMessage,
    bubbleCol: Color,
    textCol: Color,
    accentCol: Color = Color(0xFF38BDF8),
    isDarkTheme: Boolean = true,
    cornerDp: androidx.compose.ui.unit.Dp = 20.dp
) {
    val phaseOffset = remember(message.id) { (message.id.hashCode() and 0xFF) / 40f }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        GlassWaterBubbleBox(
            modifier = Modifier.fillMaxWidth(0.82f),
            cornerDp = cornerDp,
            isDarkTheme = isDarkTheme,
            tintColor = bubbleCol,
            waterAccentColor = Color(0xFF38BDF8),
            phaseOffset = phaseOffset
        ) {
            Text(
                text = message.text,
                color = textCol,
                fontSize = 14.sp,
                lineHeight = 20.sp
            )
        }
    }
}

/**
 * Screen 2: Assistant Message Item (Left-aligned pure glassy water bubble)
 */
@Composable
fun ExactAssistantMessageItem(
    message: ChatMessage,
    appTitle: String = "OPERA",
    bubbleCol: Color = Color(0xFF1E293B),
    textCol: Color,
    mutedCol: Color,
    accentCol: Color,
    isDarkTheme: Boolean = true,
    cornerDp: androidx.compose.ui.unit.Dp = 20.dp,
    onSpeak: (String) -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    val phaseOffset = remember(message.id) { ((message.id.hashCode() and 0xFF) / 40f) + 1.4f }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        GlassWaterBubbleBox(
            modifier = Modifier.fillMaxWidth(0.88f),
            cornerDp = cornerDp,
            isDarkTheme = isDarkTheme,
            tintColor = if (isDarkTheme) Color(0xFF0F172A) else Color(0xFFE0F2FE),
            waterAccentColor = accentCol,
            phaseOffset = phaseOffset
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = message.text,
                    color = textCol,
                    fontSize = 14.sp,
                    lineHeight = 22.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Action Icons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = "Copy",
                        tint = mutedCol,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable {
                                clipboardManager.setText(AnnotatedString(message.text))
                                Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                            }
                    )

                    Icon(
                        imageVector = Icons.Outlined.VolumeUp,
                        contentDescription = "Speak",
                        tint = mutedCol,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { onSpeak(message.text) }
                    )
                }
            }
        }
    }
}

/**
 * Screen 2: Suggestion Cards Row (Side-by-side prompt cards above composer)
 */
@Composable
fun ExactSuggestionCardsRow(
    bubbleCol: Color,
    lineCol: Color,
    textCol: Color,
    mutedCol: Color,
    customCards: List<ai.jarvis.app.selfmod.UiSuggestionCard> = emptyList(),
    onSelectCard: (String) -> Unit
) {
    val scrollState = rememberScrollState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val cards = if (customCards.isNotEmpty()) {
            customCards
        } else {
            listOf(
                ai.jarvis.app.selfmod.UiSuggestionCard("Draft a reply", "Polite follow-up to client", "Draft a reply: Polite follow-up to client"),
                ai.jarvis.app.selfmod.UiSuggestionCard("Summarize media", "Extract key points from files", "Summarize media: Extract key points from files"),
                ai.jarvis.app.selfmod.UiSuggestionCard("Video edit workflow", "Auto-cut and export timeline", "Video edit workflow: Auto-cut and export timeline")
            )
        }

        cards.forEach { card ->
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, lineCol, RoundedCornerShape(12.dp))
                    .background(bubbleCol.copy(alpha = 0.6f))
                    .clickable { onSelectCard(card.prompt) }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = card.title,
                    color = textCol,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = card.subtitle,
                    color = mutedCol,
                    fontSize = 10.sp
                )
            }
        }
    }
}

/**
 * Screen 3: DeepThink & Search Mode Pills
 */
@Composable
fun ExactFeaturePillsRow(
    isDeepThinkActive: Boolean,
    isSearchActive: Boolean,
    lineCol: Color,
    bubbleCol: Color,
    textCol: Color,
    mutedCol: Color,
    accentCol: Color,
    onToggleDeepThink: () -> Unit,
    onToggleSearch: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // DeepThink Pill
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .border(
                    1.dp,
                    if (isDeepThinkActive) accentCol else lineCol,
                    RoundedCornerShape(16.dp)
                )
                .background(
                    if (isDeepThinkActive) accentCol.copy(alpha = 0.15f) else bubbleCol.copy(alpha = 0.5f)
                )
                .clickable { onToggleDeepThink() }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Psychology,
                contentDescription = "DeepThink",
                tint = if (isDeepThinkActive) accentCol else mutedCol,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "DeepThink",
                color = if (isDeepThinkActive) accentCol else textCol,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // Search Pill
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .border(
                    1.dp,
                    if (isSearchActive) accentCol else lineCol,
                    RoundedCornerShape(16.dp)
                )
                .background(
                    if (isSearchActive) accentCol.copy(alpha = 0.15f) else bubbleCol.copy(alpha = 0.5f)
                )
                .clickable { onToggleSearch() }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = "Search",
                tint = if (isSearchActive) accentCol else mutedCol,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Search",
                color = if (isSearchActive) accentCol else textCol,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/**
 * Media Upload Options Card (Smooth animated popup when '+' is tapped)
 * Shows Camera, Photos/Videos, and Documents/Files options
 */
@Composable
fun MediaUploadOptionsCard(
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onFolderClick: () -> Unit,
    composerBg: Color,
    lineCol: Color,
    textCol: Color,
    mutedCol: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(composerBg)
            .border(1.dp, lineCol, RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Camera Option
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable { onCameraClick() }
                .padding(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF3B82F6).copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.CameraAlt,
                    contentDescription = "Camera",
                    tint = Color(0xFF3B82F6),
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text("Camera", color = textCol, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }

        // Photos & Videos Option
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable { onGalleryClick() }
                .padding(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF10B981).copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.PhotoLibrary,
                    contentDescription = "Photos",
                    tint = Color(0xFF10B981),
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text("Photos", color = textCol, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }

        // Files & Documents Option
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable { onFolderClick() }
                .padding(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFF59E0B).copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Folder,
                    contentDescription = "Files",
                    tint = Color(0xFFF59E0B),
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text("Files", color = textCol, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/**
 * Screen 2 & 3: Floating Composer Bar
 * - Single '+' icon that toggles the media upload options card
 * - Auto-expanding text input container whose height grows smoothly with the prompt length
 * - Attachment pill badge shown when a photo or file is attached
 * - Mic button inside/beside input
 * - Headphones Live Voice Mode button and Upward Send Arrow (↑)
 */
@Composable
fun ExactComposerBar(
    inputText: String,
    onInputChanged: (String) -> Unit,
    placeholderText: String = "Message",
    cornerDp: androidx.compose.ui.unit.Dp = 22.dp,
    attachedMediaName: String? = null,
    onClearAttachment: () -> Unit = {},
    isMediaMenuVisible: Boolean,
    onToggleMediaMenu: () -> Unit,
    isGenerating: Boolean,
    isListening: Boolean,
    isDarkTheme: Boolean,
    composerBg: Color,
    lineCol: Color,
    textCol: Color,
    mutedCol: Color,
    accentCol: Color,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onMicClick: () -> Unit
) {
    val isReadyToSend = inputText.isNotBlank() || !attachedMediaName.isNullOrBlank()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        // Single '+' Icon for ALL Media Upload Options inside a blurred/translucent circle
        Box(
            modifier = Modifier
                .padding(bottom = 2.dp)
                .size(38.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f))
                .border(0.5.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                .clickable { onToggleMediaMenu() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = "Upload Media",
                tint = if (isMediaMenuVisible) accentCol else textCol,
                modifier = Modifier.size(18.dp)
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Center Rounded Pill Input Container with Water / Glassmorphism effect
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(cornerDp))
                .background(Color.White.copy(alpha = 0.08f))
                .border(0.5.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(cornerDp))
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            // Attached Media Chip (if selected)
            if (!attachedMediaName.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentCol.copy(alpha = 0.15f))
                        .border(1.dp, accentCol.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AttachFile,
                        contentDescription = "Attachment",
                        tint = accentCol,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = attachedMediaName,
                        color = textCol,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "✕",
                        color = mutedCol,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { onClearAttachment() }
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 32.dp, max = 150.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (inputText.isEmpty()) {
                        Text(
                            text = placeholderText,
                            color = mutedCol,
                            fontSize = 14.sp
                        )
                    }

                    BasicTextField(
                        value = inputText,
                        onValueChange = onInputChanged,
                        textStyle = TextStyle(
                            color = textCol,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        ),
                        cursorBrush = SolidColor(textCol),
                        keyboardOptions = KeyboardOptions(
                            imeAction = ImeAction.Default,
                            keyboardType = KeyboardType.Text
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        singleLine = false,
                        maxLines = 6
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Right Action: Permanent Send Arrow (with water/blur effect circle background, never solid white)
        Box(modifier = Modifier.padding(bottom = 2.dp)) {
            if (isGenerating) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .border(0.5.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                        .clickable { onStop() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Stop,
                        contentDescription = "Stop",
                        tint = textCol,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .border(0.5.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                        .clickable { onSend() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowUpward,
                        contentDescription = "Send",
                        tint = textCol,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

/**
 * OpenAI / ChatGPT signature gear glyph
 */
@Composable
fun OpenAiGearLogo(size: androidx.compose.ui.unit.Dp, tint: Color) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(tint),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "✳",
            color = Color.White,
            fontSize = (size.value * 0.65f).sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * Blinking dot cursor matching Screen 2
 */
@Composable
fun BlinkingDotCursor(color: Color) {
    val infiniteTransition = rememberInfiniteTransition(label = "cursor")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(500),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    Box(
        modifier = Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = alpha))
    )
}

@Composable
fun ActionConfirmationCard(
    state: AgentTurnState.RequiresConfirmation,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF2A2A2A))
            .border(1.dp, Color(0xFF383838), RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFE5A93C).copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Text("⚠️", fontSize = 14.sp)
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = state.title.ifBlank { "Action Confirmation Required" },
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = state.message.ifBlank { "Operation: ${state.toolName}" },
            color = Color(0xFFC5C5D2),
            fontSize = 13.sp,
            lineHeight = 18.sp
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onCancel() }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Cancel",
                    color = Color(0xFF8E8EA0),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(ChatGptDarkAccent)
                    .clickable { onConfirm() }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Confirm",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun ActionMissingPermissionCard(
    state: AgentTurnState.RequiresPermission,
    onRequestPermission: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF2A2A2A))
            .border(1.dp, Color(0xFF383838), RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF3B82F6).copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Text("🛡️", fontSize = 14.sp)
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "Permission Required",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = state.rationale.ifBlank { "Action '${state.toolName}' requires additional permissions: ${state.missingPermissions.joinToString(", ")}" },
            color = Color(0xFFC5C5D2),
            fontSize = 13.sp,
            lineHeight = 18.sp
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onCancel() }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Cancel",
                    color = Color(0xFF8E8EA0),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(ChatGptDarkAccent)
                    .clickable { onRequestPermission() }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Grant Permission",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
