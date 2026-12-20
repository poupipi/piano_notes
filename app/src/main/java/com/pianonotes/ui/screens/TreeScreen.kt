package com.pianonotes.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pianonotes.data.UserSettings
import com.pianonotes.model.ChristmasOrnament
import com.pianonotes.model.ChristmasRewards
import com.pianonotes.ui.components.ChristmasTreeGraphic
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

@Composable
fun TreeScreen(
    settings: UserSettings,
    onResetTree: () -> Unit,
    onBack: () -> Unit
) {
    val currentCount = settings.currentTreeDecorations
    val bestCount = settings.bestTreeDecorations
    val activeOrnaments = ChristmasRewards.activeOrnaments(currentCount)
    val activeIds = activeOrnaments.map { it.id }.toSet()
    val nextOrnament = ChristmasRewards.nextOrnament(currentCount)
    val rank = ChristmasRewards.rankForBestDecorations(bestCount)

    Scaffold(containerColor = SnowyBackground) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            SnowfallOverlay(flakeColor = Color(0xFF93C5FD), flakeCount = 24)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Retour",
                            tint = SlateDark
                        )
                    }
                    Text(
                        text = "Mon Sapin de Noël 🎄",
                        style = MaterialTheme.typography.titleLarge,
                        color = SlateDark,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        color = FestiveGoldSoft,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "🎄 $currentCount/${ChristmasRewards.maxDecorations}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF92400E),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(text = rank.emoji, fontSize = 30.sp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Rang : ${rank.titleFr}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = SlateDark
                                )
                                Text(
                                    text = "Record du sapin : $bestCount/${ChristmasRewards.maxDecorations} • ${settings.totalNotesPlayed} notes réussies",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SlateMuted
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        if (nextOrnament != null) {
                            Text(
                                text = "Enchaîne les bonnes notes sans erreur ! Prochaine : ${nextOrnament.emoji} ${nextOrnament.titleFr}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = ChristmasRed
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { currentCount.toFloat() / ChristmasRewards.maxDecorations.toFloat() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp)),
                                color = FestiveGold,
                                trackColor = Color(0xFFE2E8F0)
                            )
                        } else {
                            Text(
                                text = "🎅 Ho Ho Ho ! 24 notes de suite — le Père Noël, ses rennes et tous les cadeaux sont là !",
                                style = MaterialTheme.typography.titleMedium,
                                color = PineGreen
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Big Christmas Tree Showcase
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(330.dp),
                    shape = RoundedCornerShape(26.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 5.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        ChristmasTreeGraphic(
                            ornaments = activeOrnaments,
                            compact = false,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (activeOrnaments.isEmpty()) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.50f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 14.dp)
                            ) {
                                Text(
                                    text = "Joue des notes à la suite pour décorer le sapin !",
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }

                if (currentCount > 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onResetTree,
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Recommencer un sapin vide")
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Les 24 étapes magiques de Noël (1 par note d'affilée)",
                    style = MaterialTheme.typography.titleLarge,
                    color = SlateDark,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))

                val rows = ChristmasRewards.ornaments.chunked(2)
                for (pair in rows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        for (ornament in pair) {
                            OrnamentBadgeCard(
                                ornament = ornament,
                                isOnTree = ornament.id in activeIds,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun OrnamentBadgeCard(
    ornament: ChristmasOrnament,
    isOnTree: Boolean,
    modifier: Modifier = Modifier
) {
    val bg = if (isOnTree) CardSurface else Color(0xFFF1F5F9)
    val borderColor = if (isOnTree) FestiveGold.copy(alpha = 0.65f) else Color(0xFFE2E8F0)

    Card(
        modifier = modifier
            .border(1.5.dp, borderColor, RoundedCornerShape(18.dp)),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isOnTree) 2.dp else 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(if (isOnTree) PineGreenSoft else Color(0xFFE2E8F0)),
                contentAlignment = Alignment.Center
            ) {
                if (isOnTree) {
                    Text(text = ornament.emoji, fontSize = 26.sp)
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = SlateMuted,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = ornament.titleFr,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (isOnTree) SlateDark else SlateMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.alpha(if (isOnTree) 1f else 0.8f)
            )

            Spacer(modifier = Modifier.height(3.dp))

            Text(
                text = if (isOnTree) "Sur le sapin ✓" else "Série de ${ornament.requiredStreak} note${if (ornament.requiredStreak > 1) "s" else ""}",
                style = MaterialTheme.typography.bodyMedium,
                color = if (isOnTree) PineGreen else ChristmasRed,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
        }
    }
}
