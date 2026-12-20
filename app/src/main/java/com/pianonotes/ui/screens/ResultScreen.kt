package com.pianonotes.ui.screens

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
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pianonotes.model.SessionSummary
import com.pianonotes.ui.components.SnowfallOverlay
import com.pianonotes.ui.theme.CardSurface
import com.pianonotes.ui.theme.ChristmasRed
import com.pianonotes.ui.theme.FestiveGold
import com.pianonotes.ui.theme.FestiveGoldSoft
import com.pianonotes.ui.theme.PineGreen
import com.pianonotes.ui.theme.PineGreenSoft
import com.pianonotes.ui.theme.SlateDark
import com.pianonotes.ui.theme.SlateMuted
import com.pianonotes.ui.theme.SnowyBackground
import java.util.Locale

@Composable
fun ResultScreen(
    summary: SessionSummary,
    onPlayAgain: () -> Unit,
    onOpenChristmasTree: () -> Unit,
    onReturnHome: () -> Unit
) {
    Scaffold(containerColor = SnowyBackground) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            SnowfallOverlay(flakeColor = Color(0xFF93C5FD), flakeCount = 28)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // 1 to 3 Golden Stars
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in 1..3) {
                        Icon(
                            imageVector = if (i <= summary.stars) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = null,
                            tint = FestiveGold,
                            modifier = Modifier.size(if (i == 2) 64.dp else 52.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                val headline = when (summary.stars) {
                    3 -> "🎅 Ho Ho Ho ! Virtuose !"
                    2 -> "🎄 Super progrès de Noël !"
                    else -> "❄️ Bravo petit lutin !"
                }
                Text(
                    text = headline,
                    style = MaterialTheme.typography.headlineLarge,
                    color = SlateDark,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "${summary.mode.titleFr} • ${summary.difficulty.titleFr}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = SlateMuted,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (summary.christmasStarsEarned > 0) {
                        Surface(
                            color = PineGreenSoft,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "+${summary.christmasStarsEarned} ⭐ pour ton sapin !",
                                style = MaterialTheme.typography.titleMedium,
                                color = PineGreen,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (summary.isNewRecord) {
                        Surface(
                            color = FestiveGoldSoft,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EmojiEvents,
                                    contentDescription = null,
                                    tint = FestiveGold,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Record !",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color(0xFFB45309),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Newly unlocked Christmas tree ornaments showcase!
                if (summary.newlyUnlockedOrnaments.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = FestiveGoldSoft),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "🎁 Nouveau cadeau pour ton sapin !",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF92400E)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            for (ornament in summary.newlyUnlockedOrnaments) {
                                Text(
                                    text = "${ornament.emoji} ${ornament.titleFr} — ${ornament.descriptionFr}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SlateDark,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Score final",
                            style = MaterialTheme.typography.bodyLarge,
                            color = SlateMuted
                        )
                        Text(
                            text = "${summary.totalScore} pts",
                            fontSize = 40.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = ChristmasRed
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        val avgSec = if (summary.averageReactionMs > 0) {
                            String.format(Locale.FRANCE, "%.1f s", summary.averageReactionMs / 1000f)
                        } else {
                            "—"
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            StatColumn(label = "Notes", value = "${summary.correctCount}")
                            StatColumn(label = "Précision", value = "${summary.accuracyPercent}%")
                            StatColumn(label = "Vitesse", value = avgSec)
                            StatColumn(label = "Série max", value = "${summary.bestStreak}")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = onOpenChristmasTree,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PineGreen),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Text(
                        text = "🎄 Voir mon Sapin de Noël",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = onPlayAgain,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ChristmasRed),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Icon(imageVector = Icons.Rounded.Replay, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Rejouer",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onReturnHome,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(imageVector = Icons.Rounded.Home, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Retour à l'accueil",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun StatColumn(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = SlateDark
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = SlateMuted
        )
    }
}
