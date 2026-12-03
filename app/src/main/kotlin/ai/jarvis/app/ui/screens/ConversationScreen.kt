package ai.jarvis.app.ui.screens

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Mic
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.jarvis.app.agent.AgentTurnState
import ai.jarvis.app.model.ChatMessage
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
                                onClearChat()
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

                    val recentItems = listOf(
                        "Video Editor Script Assistant",
                        "Python Automation Pipeline",
                        "Autonomous Capability Discovery",
                        "UI Design System & Themes"
                    )

                    recentItems.forEach { title ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { coroutineScope.launch { drawerState.close() } }
                                .padding(horizontal = 8.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = title,
                                color = textCol,
                                fontSize = 13.sp,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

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
                // Top App Bar matching mockups with statusBarsPadding
                ExactReferenceTopBar(
                    userName = userName,
                    topBarTitle = liveUiConfig.topBarTitle,
                    isDarkTheme = isDarkTheme,
                    textCol = textCol,
                    mutedCol = mutedCol,
                    onOpenDrawer = { coroutineScope.launch { drawerState.open() } },
                    onNewChat = onClearChat,
                    onToggleTheme = onToggleTheme,
                    onOpenSettings = onOpenSettings
                )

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
                                        cornerDp = cornerDp
                                    )
                                } else {
                                    ExactAssistantMessageItem(
                                        message = msg,
                                        appTitle = liveUiConfig.appTitle,
                                        textCol = textCol,
                                        mutedCol = mutedCol,
                                        accentCol = accentCol,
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
                if (messages.isNotEmpty() && liveUiConfig.showSuggestionCards) {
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

                        // Divider for DeepThink & Search
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(lineCol.copy(alpha = 0.5f))
                        )

                        // DeepThink & Search Toggles inside the media popup
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // DeepThink Pill
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(
                                        if (isDeepThinkActive) accentCol.copy(alpha = 0.15f) else bubbleCol.copy(alpha = 0.5f),
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .border(
                                        1.dp,
                                        if (isDeepThinkActive) accentCol else lineCol,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable { isDeepThinkActive = !isDeepThinkActive }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Psychology,
                                    contentDescription = "DeepThink",
                                    tint = if (isDeepThinkActive) accentCol else mutedCol,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "DeepThink",
                                    color = if (isDeepThinkActive) accentCol else textCol,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            // Search Pill
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(
                                        if (isSearchActive) accentCol.copy(alpha = 0.15f) else bubbleCol.copy(alpha = 0.5f),
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .border(
                                        1.dp,
                                        if (isSearchActive) accentCol else lineCol,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable { isSearchActive = !isSearchActive }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = "Search",
                                    tint = if (isSearchActive) accentCol else mutedCol,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Search",
                                    color = if (isSearchActive) accentCol else textCol,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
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
@Composable
fun ExactReferenceTopBar(
    userName: String,
    topBarTitle: String = "New chat",
    isDarkTheme: Boolean,
    textCol: Color,
    mutedCol: Color,
    onOpenDrawer: () -> Unit,
    onNewChat: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Minimalist 2-line menu icon
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable { onOpenDrawer() },
            contentAlignment = Alignment.Center
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Box(
                    modifier = Modifier
                        .width(18.dp)
                        .height(2.dp)
                        .background(textCol, RoundedCornerShape(1.dp))
                )
                Box(
                    modifier = Modifier
                        .width(13.dp)
                        .height(2.dp)
                        .background(textCol, RoundedCornerShape(1.dp))
                )
            }
        }

        // Center: "New chat" text (or AI-customized topBarTitle)
        Text(
            text = topBarTitle,
            color = textCol,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )

        // Right controls: Compose icon + User Profile Badge "A" + Theme toggle
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // New chat / compose icon
            IconButton(
                onClick = onNewChat,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = "New Chat",
                    tint = textCol,
                    modifier = Modifier.size(19.dp)
                )
            }

            // Theme toggle icon
            IconButton(
                onClick = onToggleTheme,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                    contentDescription = "Theme",
                    tint = mutedCol,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Blue circular user badge with initial 'A' / user first letter (matching Screen 1)
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF2563EB))
                    .clickable { onOpenSettings() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = userName.take(1).uppercase().ifBlank { "A" },
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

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
 * Screen 2: User Message Bubble (Right-aligned rounded container)
 */
@Composable
fun ExactUserMessageBubble(
    message: ChatMessage,
    bubbleCol: Color,
    textCol: Color,
    cornerDp: androidx.compose.ui.unit.Dp = 18.dp
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.82f)
                .clip(RoundedCornerShape(cornerDp))
                .background(bubbleCol)
                .padding(horizontal = 16.dp, vertical = 12.dp)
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
 * Screen 2: Assistant Message Item
 * Left-aligned:
 * - Circular logo icon + bold appTitle label
 * - Unboxed text directly on background canvas
 * - Bottom action buttons (copy, voice)
 */
@Composable
fun ExactAssistantMessageItem(
    message: ChatMessage,
    appTitle: String = "OPERA",
    textCol: Color,
    mutedCol: Color,
    accentCol: Color,
    onSpeak: (String) -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        // Assistant Label Row
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            OpenAiGearLogo(size = 20.dp, tint = accentCol)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = appTitle,
                color = textCol,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Message Body
        Text(
            text = message.text,
            color = textCol,
            fontSize = 14.sp,
            lineHeight = 22.sp,
            modifier = Modifier.padding(start = 28.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Action Icons
        Row(
            modifier = Modifier
                .padding(start = 28.dp)
                .fillMaxWidth(),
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
                    imageVector = Icons.Outlined.Image,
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
        // Single '+' Icon for ALL Media Upload Options
        Box(
            modifier = Modifier
                .padding(bottom = 2.dp)
                .size(40.dp)
                .clip(CircleShape)
                .background(if (isMediaMenuVisible) accentCol.copy(alpha = 0.2f) else composerBg)
                .border(1.dp, if (isMediaMenuVisible) accentCol else lineCol, CircleShape)
                .clickable { onToggleMediaMenu() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = "Upload Media",
                tint = if (isMediaMenuVisible) accentCol else textCol,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Center Rounded Pill Input Container that auto-expands with prompt size!
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(cornerDp))
                .background(composerBg)
                .border(1.dp, lineCol, RoundedCornerShape(cornerDp))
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

                // Mic Icon inside input
                IconButton(
                    onClick = onMicClick,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Mic,
                        contentDescription = "Mic",
                        tint = if (isListening) accentCol else mutedCol,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Right Action: Send Arrow OR Headphones Icon (Matching Screen 2 & 3)
        Box(modifier = Modifier.padding(bottom = 2.dp)) {
            if (isGenerating) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(textCol)
                        .clickable { onStop() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Stop,
                        contentDescription = "Stop",
                        tint = if (isDarkTheme) ChatGptDarkBg else ChatGptLightBg,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else if (isReadyToSend) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(textCol)
                        .clickable { onSend() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowUpward,
                        contentDescription = "Send",
                        tint = if (isDarkTheme) ChatGptDarkBg else ChatGptLightBg,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                // Headphones Voice Mode Button (Matching Screen 2)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(composerBg)
                        .border(1.dp, lineCol, CircleShape)
                        .clickable { onMicClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Headphones,
                        contentDescription = "Voice Mode",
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
