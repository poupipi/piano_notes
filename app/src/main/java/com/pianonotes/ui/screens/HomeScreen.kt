package com.pianonotes.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pianonotes.data.UserSettings
import com.pianonotes.model.ChristmasRewards
import com.pianonotes.model.DifficultyLevel
import com.pianonotes.model.GameMode
import com.pianonotes.model.NoteNotationSystem
import com.pianonotes.ui.components.SnowfallOverlay
import com.pianonotes.ui.theme.CardSurface
import com.pianonotes.ui.theme.ChristmasRed
import com.pianonotes.ui.theme.ChristmasRedSoft
import com.pianonotes.ui.theme.FestiveGold
import com.pianonotes.ui.theme.FestiveGoldSoft
import com.pianonotes.ui.theme.PineGreen
import com.pianonotes.ui.theme.PineGreenSoft
import com.pianonotes.ui.theme.SlateDark
import com.pianonotes.ui.theme.SlateMuted
import com.pianonotes.ui.theme.SnowyBackground
import com.pianonotes.ui.theme.WinterNight

@Composable
fun HomeScreen(
    settings: UserSettings,
    onSelectDifficulty: (DifficultyLevel) -> Unit,
    onSelectMode: (GameMode) -> Unit,
    onOpenScoreLibrary: () -> Unit,
    onOpenChristmasTree: () -> Unit,
    onOpenCalibration: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val selectedLevel = settings.selectedDifficulty
    val currentDecos = settings.currentTreeDecorations
    val bestDecos = settings.bestTreeDecorations
    val nextOrnament = ChristmasRewards.nextOrnament(currentDecos)
    val rank = ChristmasRewards.rankForBestDecorations(bestDecos)

    Scaffold(containerColor = SnowyBackground) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            SnowfallOverlay(flakeColor = Color(0xFF93C5FD), flakeCount = 24)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Festive Christmas Header Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(ChristmasRed, Color(0xFF9B1B30), WinterNight)
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "🎄", fontSize = 42.sp)
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Piano de Noël",
                                style = MaterialTheme.typography.headlineLarge,
                                color = Color.White
                            )
                            Text(
                                text = "${rank.emoji} ${rank.titleFr} • Record : $bestDecos/${ChristmasRewards.maxDecorations}",
                                style = MaterialTheme.typography.bodyLarge,
                                color = FestiveGoldSoft
                            )
                            val notationPill = if (settings.notationSystem == NoteNotationSystem.GERMAN) {
                                "🇩🇪 C, D, E, F, G, A, H + animaux"
                            } else {
                                "🇫🇷 Do, Ré, Mi, Fa, Sol, La, Si"
                            }
                            Text(
                                text = notationPill,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Configuration",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Interactive Christmas Tree Reward Progress Card
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onOpenChristmasTree),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = PineGreen),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(text = "🎁", fontSize = 26.sp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Mon Sapin de Noël ($currentDecos/${ChristmasRewards.maxDecorations} décos)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                val subtitle = if (nextOrnament != null) {
                                    "Enchaîne les notes sans erreur ! Suivante : ${nextOrnament.emoji} ${nextOrnament.titleFr}"
                                } else {
                                    "🎅 Scène de Noël complète (24/24), bravo !"
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = PineGreenSoft
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "Voir le sapin",
                                tint = Color.White
                            )
                        }

                        if (nextOrnament != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            val progress = currentDecos.toFloat() / ChristmasRewards.maxDecorations.toFloat()
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = FestiveGold,
                                trackColor = Color.White.copy(alpha = 0.25f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Difficulty Level Selector (3 levels stacked clearly)
                Text(
                    text = "Choisis ton niveau",
                    style = MaterialTheme.typography.titleLarge,
                    color = SlateDark,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))

                for (level in DifficultyLevel.entries) {
                    DifficultyCard(
                        level = level,
                        notation = settings.notationSystem,
                        selected = level == selectedLevel,
                        onClick = { onSelectDifficulty(level) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Game Modes Section
                Text(
                    text = "Choisis un mode de jeu",
                    style = MaterialTheme.typography.titleLarge,
                    color = SlateDark,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))

                ModeCard(
                    title = GameMode.FREE_PRACTICE.titleFr,
                    subtitle = GameMode.FREE_PRACTICE.subtitleFr,
                    bestScore = settings.bestScoreFor(GameMode.FREE_PRACTICE, selectedLevel),
                    icon = Icons.Rounded.School,
                    iconTint = PineGreen,
                    iconBg = PineGreenSoft,
                    onClick = { onSelectMode(GameMode.FREE_PRACTICE) }
                )

                Spacer(modifier = Modifier.height(10.dp))

                ModeCard(
                    title = GameMode.TIMED_60S.titleFr,
                    subtitle = GameMode.TIMED_60S.subtitleFr,
                    bestScore = settings.bestScoreFor(GameMode.TIMED_60S, selectedLevel),
                    icon = Icons.Rounded.Timer,
                    iconTint = ChristmasRed,
                    iconBg = ChristmasRedSoft,
                    onClick = { onSelectMode(GameMode.TIMED_60S) }
                )

                Spacer(modifier = Modifier.height(10.dp))

                ModeCard(
                    title = GameMode.SPRINT_15_NOTES.titleFr,
                    subtitle = GameMode.SPRINT_15_NOTES.subtitleFr,
                    bestScore = settings.bestScoreFor(GameMode.SPRINT_15_NOTES, selectedLevel),
                    icon = Icons.Rounded.Bolt,
                    iconTint = Color(0xFFB45309),
                    iconBg = FestiveGoldSoft,
                    onClick = { onSelectMode(GameMode.SPRINT_15_NOTES) }
                )

                Spacer(modifier = Modifier.height(10.dp))

                ModeCard(
                    title = "${GameMode.TWO_HANDS.titleFr} 👐",
                    subtitle = GameMode.TWO_HANDS.subtitleFr,
                    bestScore = settings.bestScoreFor(GameMode.TWO_HANDS, selectedLevel),
                    icon = Icons.Rounded.Piano,
                    iconTint = Color(0xFF1D4ED8),
                    iconBg = Color(0xFFDBEAFE),
                    onClick = { onSelectMode(GameMode.TWO_HANDS) }
                )

                Spacer(modifier = Modifier.height(10.dp))

                ModeCard(
                    title = "Mes partitions 🎼",
                    subtitle = "Joue de vraies partitions (MusicXML) sur 2–3 mesures",
                    bestScore = 0,
                    icon = Icons.Rounded.LibraryMusic,
                    iconTint = Color(0xFF7C3AED),
                    iconBg = Color(0xFFEDE9FE),
                    onClick = onOpenScoreLibrary
                )

                Spacer(modifier = Modifier.height(18.dp))

                OutlinedButton(
                    onClick = onOpenCalibration,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = null,
                        tint = ChristmasRed
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Tester le micro & le piano",
                        style = MaterialTheme.typography.titleMedium,
                        color = ChristmasRed
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = com.pianonotes.ui.components.rememberInstalledVersionLabel(),
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 12.sp,
                    color = SlateMuted.copy(alpha = 0.75f),
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun DifficultyCard(
    level: DifficultyLevel,
    notation: NoteNotationSystem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val container = if (selected) ChristmasRedSoft else CardSurface
    val borderColor = if (selected) ChristmasRed else Color(0xFFE2E8F0)

    Card(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .border(width = if (selected) 2.2.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = container),
        elevation = CardDefaults.cardElevation(defaultElevation = if (selected) 3.dp else 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = level.emoji, fontSize = 20.sp)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = level.titleFor(notation),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (selected) ChristmasRed else SlateDark
                )
                Spacer(modifier = Modifier.weight(1f))
                if (selected) {
                    Surface(
                        color = ChristmasRed,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "Actif",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = level.subtitleFor(notation),
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) SlateDark else SlateMuted
            )
        }
    }
}

@Composable
private fun ModeCard(
    title: String,
    subtitle: String,
    bestScore: Int,
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = SlateDark
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateMuted
                )
                if (bestScore > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = FestiveGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Record : $bestScore pts",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = SlateDark
                        )
                    }
                }
            }
        }
    }
}
