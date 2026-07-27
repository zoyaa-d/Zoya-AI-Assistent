package com.example.zoya.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AccentPink
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkCardSurface
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.GlowingMagenta
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.zoya.model.ZoyaState
import com.example.zoya.ui.ZoyaViewModel
import com.example.zoya.ui.components.ZoyaOrbVisualizer

@Composable
fun ZoyaHomeScreen(
    viewModel: ZoyaViewModel,
    modifier: Modifier = Modifier
) {
    val zoyaState by viewModel.zoyaState.collectAsState()
    val subtitle by viewModel.zoyaSubtitle.collectAsState()
    val amplitude by viewModel.currentAmplitude.collectAsState()
    val showSettings by viewModel.showSettings.collectAsState()
    val showPermissionSheet by viewModel.showPermissionSheet.collectAsState()
    val showMemorySheet by viewModel.showMemorySheet.collectAsState()
    val toolLogs by viewModel.toolLogHistory.collectAsState()
    val customKey by viewModel.customApiKey.collectAsState()
    val userName by viewModel.userName.collectAsState()
    val isOfflineMode by viewModel.forceOfflineMode.collectAsState()
    val conversations by viewModel.dbConversations.collectAsState()
    val userPreferences by viewModel.userPreferences.collectAsState()

    var textInput by remember { mutableStateOf("") }

    val quickActionList = listOf(
        "Torch jalao" to "🔦 Torch ON",
        "Torch band karo" to "💡 Torch OFF",
        "Call Contact" to "📞 Call Contact",
        "Volume badhao" to "🔊 Volume Up",
        "Volume kam karo" to "🔉 Volume Down",
        "Set alarm for 7 AM" to "⏰ Set Alarm",
        "Set timer 5 minutes" to "⏳ 5m Timer",
        "Check Battery" to "🔋 Battery",
        "Open WhatsApp" to "💬 WhatsApp",
        "What do you know about me" to "🧠 Memory Check"
    )

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(DarkBackground),
        containerColor = DarkBackground
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top Header Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(GlowingMagenta)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "ZOYA ASSISTANT",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = AccentPink,
                                letterSpacing = 2.5.sp
                            )
                        }
                        Text(
                            text = if (isOfflineMode) "100% Offline Mode Active" else "Hybrid Online/Offline Active",
                            fontSize = 11.sp,
                            color = TextSecondary,
                            modifier = Modifier.padding(start = 16.dp, top = 2.dp)
                        )
                    }

                    Row {
                        IconButton(
                            onClick = { viewModel.toggleMemorySheet(true) },
                            modifier = Modifier.testTag("memory_db_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Memory,
                                contentDescription = "Room Memory Database",
                                tint = NeonCyan
                            )
                        }

                        IconButton(
                            onClick = { viewModel.togglePermissionSheet(true) },
                            modifier = Modifier.testTag("permissions_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = "Permissions",
                                tint = TextSecondary
                            )
                        }

                        IconButton(
                            onClick = { viewModel.toggleSettings(true) },
                            modifier = Modifier.testTag("settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Settings",
                                tint = GlowingMagenta
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(0.1f))

                // Orb Visualizer Center Piece
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    contentAlignment = Alignment.Center
                ) {
                    ZoyaOrbVisualizer(
                        state = zoyaState,
                        amplitude = amplitude,
                        onClick = { viewModel.onOrbTapped() }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Status Indicator
                StateIndicatorBadge(state = zoyaState)

                Spacer(modifier = Modifier.height(16.dp))

                // Sassy Subtitle / Response Card
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(24.dp)
                        ),
                    colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "\"$subtitle\"",
                            fontSize = 17.sp,
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                            fontWeight = FontWeight.Light,
                            color = Color(0xFFF5D0FE),
                            textAlign = TextAlign.Center,
                            lineHeight = 24.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(0.12f))

                // Active Tool Status Card
                val lastTool = toolLogs.lastOrNull() ?: "Zoya Room DB & Command Engine Ready"
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(20.dp)
                        ),
                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.05f)),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(NeonCyan.copy(alpha = 0.2f))
                                    .border(1.dp, NeonCyan.copy(alpha = 0.3f), RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "⚡",
                                    fontSize = 14.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "ACTIVE ENGINE",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextSecondary,
                                    letterSpacing = 1.2.sp
                                )
                                Text(
                                    text = lastTool,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TextPrimary,
                                    maxLines = 1
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(GlowingMagenta)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Quick Tools Action Chips
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(quickActionList) { (command, label) ->
                        QuickChip(
                            label = label,
                            onClick = { viewModel.sendTextCommand(command) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Text Input Field for quiet execution
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("command_input_field"),
                        placeholder = { Text("Ask Zoya or type offline command...", color = Color.Gray, fontSize = 14.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NeonCyan,
                            unfocusedBorderColor = ElectricViolet.copy(alpha = 0.5f),
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = DarkSurface,
                            unfocusedContainerColor = DarkSurface
                        ),
                        shape = RoundedCornerShape(24.dp)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    IconButton(
                        onClick = {
                            if (textInput.isNotBlank()) {
                                viewModel.sendTextCommand(textInput)
                                textInput = ""
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(GlowingMagenta)
                            .testTag("send_command_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send",
                            tint = Color.White
                        )
                    }
                }
            }

            // Bottom Sheets
            if (showPermissionSheet) {
                PermissionsOnboardingSheet(
                    onDismiss = { viewModel.togglePermissionSheet(false) }
                )
            }

            if (showSettings) {
                SettingsSheet(
                    currentApiKey = customKey,
                    userName = userName,
                    isOfflineMode = isOfflineMode,
                    onSaveApiKey = { newKey -> viewModel.updateApiKey(newKey) },
                    onSaveUserName = { newName -> viewModel.updateUserName(newName) },
                    onToggleOfflineMode = { offline -> viewModel.toggleOfflineMode(offline) },
                    onOpenMemoryDatabase = { viewModel.toggleMemorySheet(true) },
                    onDismiss = { viewModel.toggleSettings(false) }
                )
            }

            if (showMemorySheet) {
                ZoyaMemoryBottomSheet(
                    conversations = conversations,
                    preferences = userPreferences,
                    onAddFact = { fact -> viewModel.saveMemoryFact(fact) },
                    onDeleteFact = { key -> viewModel.deletePreference(key) },
                    onClearConversations = { viewModel.clearAllConversations() },
                    onDismiss = { viewModel.toggleMemorySheet(false) }
                )
            }
        }
    }
}

@Composable
private fun StateIndicatorBadge(state: ZoyaState) {
    val (text, color) = when (state) {
        ZoyaState.IDLE -> "IDLE • SAY 'ZOYA' OR TAP ORB" to TextSecondary
        ZoyaState.LISTENING -> "ZOYA IS LISTENING..." to NeonCyan
        ZoyaState.THINKING -> "THINKING & EXECUTING..." to GlowingMagenta
        ZoyaState.SPEAKING -> "ZOYA IS SPEAKING" to ElectricViolet
        ZoyaState.ERROR -> "ATTENTION REQUIRED" to Color.Red
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            letterSpacing = 1.sp
        )
    }
}

@Composable
private fun QuickChip(
    label: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = TextPrimary,
            fontWeight = FontWeight.Medium
        )
    }
}
