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
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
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
    onOpenChristmasTree: () -> Unit,
    onOpenCalibration: () -> Unit
) {
    val selectedLevel = settings.selectedDifficulty
    val totalStars = settings.totalChristmasStars
    val unlocked = ChristmasRewards.unlockedOrnaments(totalStars)
    val nextOrnament = ChristmasRewards.nextLockedOrnament(totalStars)
    val rank = ChristmasRewards.rankForStars(totalStars)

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
                                text = "${rank.emoji} ${rank.titleFr} • ⭐ $totalStars étoiles",
                                style = MaterialTheme.typography.bodyLarge,
                                color = FestiveGoldSoft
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
                                    text = "Mon Sapin de Noël (${unlocked.size}/${ChristmasRewards.ornaments.size} décos)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                val subtitle = if (nextOrnament != null) {
                                    val missing = (nextOrnament.requiredStars - totalStars).coerceAtLeast(0)
                                    "Prochain cadeau : ${nextOrnament.emoji} ${nextOrnament.titleFr} (encore $missing ⭐)"
                                } else {
                                    "🌟 Ton sapin est complet, bravo !"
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
                            val prevThreshold = unlocked.lastOrNull()?.requiredStars ?: 0
                            val span = (nextOrnament.requiredStars - prevThreshold).coerceAtLeast(1)
                            val progress = ((totalStars - prevThreshold).toFloat() / span).coerceIn(0f, 1f)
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

                // Difficulty Level Selector (4 levels)
                Text(
                    text = "Choisis ton niveau",
                    style = MaterialTheme.typography.titleLarge,
                    color = SlateDark,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))

                val levelRows = DifficultyLevel.entries.chunked(2)
                for (pair in levelRows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        for (level in pair) {
                            DifficultyCard(
                                level = level,
                                selected = level == selectedLevel,
                                onClick = { onSelectDifficulty(level) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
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

                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun DifficultyCard(
    level: DifficultyLevel,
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
                    text = level.shortTitleFr,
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
                text = level.subtitleFr,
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
