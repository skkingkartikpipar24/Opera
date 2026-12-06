package ai.jarvis.app.ui.screens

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.jarvis.app.data.profile.UserProfileManager
import ai.jarvis.app.ui.theme.ObsidianBackground
import ai.jarvis.app.ui.theme.ObsidianBorder
import ai.jarvis.app.ui.theme.ObsidianSurface
import ai.jarvis.app.ui.theme.TextMuted
import ai.jarvis.app.ui.theme.TextPrimary
import ai.jarvis.app.ui.theme.TextSecondary

private val IdentityPurple = Color(0xFFA855F7)
private val IdentityCardBg = Color(0xFF12101B)

@Composable
fun OperaIdentitySetupScreen(
    profileManager: UserProfileManager,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val existing = remember { profileManager.getProfile() }
    var entityType by remember { mutableStateOf(existing.entityType) }
    var gender by remember { mutableStateOf(existing.companionGender) }
    var knowsItIsAi by remember { mutableStateOf(existing.knowsItIsAi) }
    var personality by remember { mutableStateOf(existing.operaPersonality) }
    var behaviour by remember { mutableStateOf(existing.operaBehaviour) }

    val personalityPresets = listOf(
        "Cheerful & Playful",
        "Warm & Caring",
        "Bold & Witty",
        "Calm & DeepThink",
        "Sweet & Shy"
    )
    val behaviourPresets = listOf(
        "Natural Human Companion",
        "Best Friend",
        "Loyal Confidant",
        "Protective Partner"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBackground)
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(IdentityPurple)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "OPERA SYSTEM IDENTITY SETUP",
                color = IdentityPurple,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Register OPERA's Core Persona",
            color = TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Set who OPERA is before entering. You can update this anytime in Settings.",
            color = TextSecondary,
            fontSize = 12.sp
        )

        Spacer(modifier = Modifier.height(18.dp))

        // 1. AI or HUMAN
        IdentityToggleSection(
            title = "1. What do you need?",
            options = listOf("HUMAN", "AI"),
            selected = entityType,
            onSelect = { entityType = it }
        )

        Spacer(modifier = Modifier.height(14.dp))

        // 2. MALE or FEMALE
        IdentityToggleSection(
            title = "2. Gender",
            options = listOf("FEMALE", "MALE"),
            selected = gender,
            onSelect = { gender = it }
        )

        Spacer(modifier = Modifier.height(14.dp))

        // 3. Knows it's an AI: YES or NO
        IdentityToggleSection(
            title = "3. Does he/she know it's an AI?",
            options = listOf("NO", "YES"),
            selected = if (knowsItIsAi) "YES" else "NO",
            onSelect = { knowsItIsAi = (it == "YES") }
        )

        Spacer(modifier = Modifier.height(16.dp))

        // 4. Personality
        Text(
            text = "4. Personality",
            color = TextPrimary,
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
            personalityPresets.forEach { p ->
                val active = personality.equals(p, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (active) IdentityPurple else IdentityCardBg)
                        .border(1.dp, if (active) IdentityPurple else ObsidianBorder, RoundedCornerShape(20.dp))
                        .clickable { personality = p }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = p,
                        color = if (active) Color.White else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = personality,
            onValueChange = { personality = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Custom Personality", fontSize = 11.sp) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = IdentityPurple,
                unfocusedBorderColor = ObsidianBorder,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                focusedContainerColor = ObsidianSurface,
                unfocusedContainerColor = ObsidianSurface
            ),
            shape = RoundedCornerShape(12.dp)
        )

        Spacer(modifier = Modifier.height(16.dp))

        // 5. Behaviour
        Text(
            text = "5. Behaviour",
            color = TextPrimary,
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
            behaviourPresets.forEach { b ->
                val active = behaviour.equals(b, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (active) IdentityPurple else IdentityCardBg)
                        .border(1.dp, if (active) IdentityPurple else ObsidianBorder, RoundedCornerShape(20.dp))
                        .clickable { behaviour = b }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = b,
                        color = if (active) Color.White else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = behaviour,
            onValueChange = { behaviour = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Custom Behaviour", fontSize = 11.sp) },
            placeholder = { Text("Never asks for help, natural human vibe", color = TextMuted, fontSize = 11.sp) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = IdentityPurple,
                unfocusedBorderColor = ObsidianBorder,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                focusedContainerColor = ObsidianSurface,
                unfocusedContainerColor = ObsidianSurface
            ),
            shape = RoundedCornerShape(12.dp)
        )

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(IdentityPurple)
                .clickable {
                    profileManager.saveIdentityRegistration(
                        entityType = entityType,
                        gender = gender,
                        knowsItIsAi = knowsItIsAi,
                        personality = personality,
                        behaviour = behaviour
                    )
                    onComplete()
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
                text = "SAVE & ENTER OPERA",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun IdentityToggleSection(
    title: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(IdentityCardBg)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Text(
            text = title,
            color = TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            options.forEach { opt ->
                val isSelected = selected.equals(opt, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) IdentityPurple else ObsidianSurface)
                        .border(1.dp, if (isSelected) IdentityPurple else ObsidianBorder, RoundedCornerShape(10.dp))
                        .clickable { onSelect(opt) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = opt,
                        color = if (isSelected) Color.White else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
