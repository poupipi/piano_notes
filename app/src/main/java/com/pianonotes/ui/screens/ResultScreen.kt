package com.pianonotes.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pianonotes.model.SessionSummary
import com.pianonotes.ui.theme.CardSurface
import com.pianonotes.ui.theme.GoldSoft
import com.pianonotes.ui.theme.GoldStar
import com.pianonotes.ui.theme.IndigoPrimary
import com.pianonotes.ui.theme.SkyBackground
import com.pianonotes.ui.theme.SlateDark
import com.pianonotes.ui.theme.SlateMuted
import java.util.Locale

@Composable
fun ResultScreen(
    summary: SessionSummary,
    onPlayAgain: () -> Unit,
    onReturnHome: () -> Unit
) {
    Scaffold(containerColor = SkyBackground) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // 1 to 3 Stars row
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in 1..3) {
                    Icon(
                        imageVector = if (i <= summary.stars) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = null,
                        tint = GoldStar,
                        modifier = Modifier.size(if (i == 2) 64.dp else 52.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val headline = when (summary.stars) {
                3 -> "Incroyable virtuose !"
                2 -> "Super progrès !"
                else -> "Bien joué !"
            }
            Text(
                text = headline,
                style = MaterialTheme.typography.headlineLarge,
                color = SlateDark
            )
            Text(
                text = summary.mode.titleFr,
                style = MaterialTheme.typography.bodyLarge,
                color = SlateMuted
            )

            if (summary.isNewRecord) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    color = GoldSoft,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = GoldStar,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Nouveau record !",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFFB45309),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Score final",
                        style = MaterialTheme.typography.bodyLarge,
                        color = SlateMuted
                    )
                    Text(
                        text = "${summary.totalScore} pts",
                        fontSize = 42.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = IndigoPrimary
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    val avgSec = if (summary.averageReactionMs > 0) {
                        String.format(Locale.FRANCE, "%.1f s", summary.averageReactionMs / 1000f)
                    } else {
                        "—"
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        StatColumn(label = "Notes justes", value = "${summary.correctCount}")
                        StatColumn(label = "Précision", value = "${summary.accuracyPercent}%")
                        StatColumn(label = "Vitesse moy.", value = avgSec)
                        StatColumn(label = "Série max", value = "${summary.bestStreak}")
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            Button(
                onClick = onPlayAgain,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                Icon(imageVector = Icons.Rounded.Replay, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Rejouer",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = onReturnHome,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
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
