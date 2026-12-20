package com.pianonotes.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pianonotes.data.UserSettings
import com.pianonotes.model.ChristmasOrnament
import com.pianonotes.model.ChristmasRewards
import com.pianonotes.ui.components.SnowfallOverlay
import com.pianonotes.ui.theme.CardSurface
import com.pianonotes.ui.theme.ChristmasRed
import com.pianonotes.ui.theme.FestiveGold
import com.pianonotes.ui.theme.FestiveGoldBright
import com.pianonotes.ui.theme.FestiveGoldSoft
import com.pianonotes.ui.theme.PineGreen
import com.pianonotes.ui.theme.PineGreenLight
import com.pianonotes.ui.theme.PineGreenSoft
import com.pianonotes.ui.theme.SlateDark
import com.pianonotes.ui.theme.SlateMuted
import com.pianonotes.ui.theme.SnowyBackground
import com.pianonotes.ui.theme.WinterNight

@Composable
fun TreeScreen(
    settings: UserSettings,
    onBack: () -> Unit
) {
    val totalStars = settings.totalChristmasStars
    val unlocked = ChristmasRewards.unlockedOrnaments(totalStars)
    val unlockedIds = unlocked.map { it.id }.toSet()
    val nextOrnament = ChristmasRewards.nextLockedOrnament(totalStars)
    val rank = ChristmasRewards.rankForStars(totalStars)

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
                // Header bar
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
                            text = "⭐ $totalStars",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF92400E),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Elf rank banner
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
                                    text = "${unlocked.size} / ${ChristmasRewards.ornaments.size} décorations sur ton sapin • ${settings.totalNotesPlayed} notes réussies",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SlateMuted
                                )
                            }
                        }

                        if (nextOrnament != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            val prevThreshold = unlocked.lastOrNull()?.requiredStars ?: 0
                            val span = (nextOrnament.requiredStars - prevThreshold).coerceAtLeast(1)
                            val progress = ((totalStars - prevThreshold).toFloat() / span).coerceIn(0f, 1f)
                            val remaining = (nextOrnament.requiredStars - totalStars).coerceAtLeast(0)

                            Text(
                                text = "Prochain cadeau : ${nextOrnament.emoji} ${nextOrnament.titleFr} (encore $remaining ⭐)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = ChristmasRed
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp)),
                                color = FestiveGold,
                                trackColor = Color(0xFFE2E8F0)
                            )
                        } else {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "🎉 Bravo ! Ton sapin de Noël est entièrement décoré !",
                                style = MaterialTheme.typography.titleMedium,
                                color = PineGreen
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Interactive visual Christmas Tree Card
                ChristmasTreeShowcase(unlockedOrnaments = unlocked)

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = "Collection des décorations",
                    style = MaterialTheme.typography.titleLarge,
                    color = SlateDark,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))

                // 2-column ornament gallery
                val rows = ChristmasRewards.ornaments.chunked(2)
                for (pair in rows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        for (ornament in pair) {
                            OrnamentBadgeCard(
                                ornament = ornament,
                                isUnlocked = ornament.id in unlockedIds,
                                totalStars = totalStars,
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
private fun ChristmasTreeShowcase(unlockedOrnaments: List<ChristmasOrnament>) {
    val twinkleTransition = rememberInfiniteTransition(label = "treeTwinkle")
    val twinkleAlpha by twinkleTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "twinkleAlpha"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(330.dp),
        shape = RoundedCornerShape(26.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 5.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(WinterNight, Color(0xFF1E3A5F), Color(0xFF234E52))
                    )
                )
        ) {
            val boxW = maxWidth
            val boxH = maxHeight

            // Snow inside the winter night sky
            SnowfallOverlay(flakeColor = Color.White, flakeCount = 22)

            // Draw lush layered Christmas tree & warm twinkling fairy lights
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f

                // Snowy ground mound
                drawOval(
                    color = Color(0xFFEFF6FF),
                    topLeft = Offset(-size.width * 0.1f, size.height * 0.84f),
                    size = Size(size.width * 1.2f, size.height * 0.28f)
                )

                // Tree trunk
                val trunkW = size.width * 0.11f
                val trunkH = size.height * 0.13f
                drawRoundRect(
                    color = Color(0xFF78350F),
                    topLeft = Offset(cx - trunkW / 2f, size.height * 0.77f),
                    size = Size(trunkW, trunkH),
                    cornerRadius = CornerRadius(10f, 10f)
                )

                // 3 layered pine tiers (bottom -> middle -> top)
                val bottomTier = Path().apply {
                    moveTo(cx, size.height * 0.44f)
                    lineTo(cx - size.width * 0.34f, size.height * 0.80f)
                    lineTo(cx + size.width * 0.34f, size.height * 0.80f)
                    close()
                }
                val midTier = Path().apply {
                    moveTo(cx, size.height * 0.27f)
                    lineTo(cx - size.width * 0.27f, size.height * 0.60f)
                    lineTo(cx + size.width * 0.27f, size.height * 0.60f)
                    close()
                }
                val topTier = Path().apply {
                    moveTo(cx, size.height * 0.13f)
                    lineTo(cx - size.width * 0.19f, size.height * 0.40f)
                    lineTo(cx + size.width * 0.19f, size.height * 0.40f)
                    close()
                }

                drawPath(bottomTier, color = Color(0xFF0F5132))
                drawPath(midTier, color = PineGreen)
                drawPath(topTier, color = PineGreenLight)

                // Warm fairy lights
                val lightOffsets = listOf(
                    Offset(0.45f, 0.32f),
                    Offset(0.56f, 0.34f),
                    Offset(0.36f, 0.50f),
                    Offset(0.50f, 0.51f),
                    Offset(0.64f, 0.50f),
                    Offset(0.30f, 0.70f),
                    Offset(0.46f, 0.72f),
                    Offset(0.69f, 0.71f)
                )
                lightOffsets.forEachIndexed { idx, frac ->
                    val alpha = if (idx % 2 == 0) twinkleAlpha else (1.45f - twinkleAlpha).coerceIn(0.4f, 1f)
                    val color = when (idx % 3) {
                        0 -> FestiveGoldBright
                        1 -> Color(0xFFFF6B81)
                        else -> Color(0xFF93C5FD)
                    }
                    drawCircle(
                        color = color.copy(alpha = alpha),
                        radius = 7f,
                        center = Offset(size.width * frac.x, size.height * frac.y)
                    )
                }
            }

            // Place each unlocked ornament emoji on its exact spot on the tree!
            for (ornament in unlockedOrnaments) {
                val isTopStar = ornament.id == "top_star"
                val badgeSize = if (isTopStar) 44.dp else 36.dp
                Box(
                    modifier = Modifier
                        .offset(
                            x = boxW * ornament.treeXFraction - badgeSize / 2,
                            y = boxH * ornament.treeYFraction - badgeSize / 2
                        )
                        .size(badgeSize)
                        .clip(CircleShape)
                        .background(
                            if (isTopStar) FestiveGold.copy(alpha = 0.35f)
                            else Color.White.copy(alpha = 0.22f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = ornament.emoji,
                        fontSize = if (isTopStar) 28.sp else 22.sp
                    )
                }
            }

            if (unlockedOrnaments.isEmpty()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.48f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp)
                ) {
                    Text(
                        text = "Joue 3 bonnes notes pour accrocher ta 1ʳᵉ boule !",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun OrnamentBadgeCard(
    ornament: ChristmasOrnament,
    isUnlocked: Boolean,
    totalStars: Int,
    modifier: Modifier = Modifier
) {
    val bg = if (isUnlocked) CardSurface else Color(0xFFF1F5F9)
    val borderColor = if (isUnlocked) FestiveGold.copy(alpha = 0.55f) else Color(0xFFE2E8F0)

    Card(
        modifier = modifier
            .border(1.5.dp, borderColor, RoundedCornerShape(18.dp)),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isUnlocked) 2.dp else 0.dp)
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
                    .background(if (isUnlocked) PineGreenSoft else Color(0xFFE2E8F0)),
                contentAlignment = Alignment.Center
            ) {
                if (isUnlocked) {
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
                color = if (isUnlocked) SlateDark else SlateMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.alpha(if (isUnlocked) 1f else 0.8f)
            )

            Spacer(modifier = Modifier.height(3.dp))

            if (isUnlocked) {
                Text(
                    text = ornament.descriptionFr,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateMuted,
                    textAlign = TextAlign.Center
                )
            } else {
                val missing = (ornament.requiredStars - totalStars).coerceAtLeast(0)
                Text(
                    text = "Débloqué à ${ornament.requiredStars} ⭐\n(encore $missing)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ChristmasRed,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
