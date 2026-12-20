package com.pianonotes.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pianonotes.data.UserSettings
import com.pianonotes.model.GameMode
import com.pianonotes.ui.theme.CardSurface
import com.pianonotes.ui.theme.EmeraldSoft
import com.pianonotes.ui.theme.EmeraldSuccess
import com.pianonotes.ui.theme.GoldSoft
import com.pianonotes.ui.theme.GoldStar
import com.pianonotes.ui.theme.IndigoLight
import com.pianonotes.ui.theme.IndigoPrimary
import com.pianonotes.ui.theme.SkyBackground
import com.pianonotes.ui.theme.SlateDark
import com.pianonotes.ui.theme.SlateMuted

@Composable
fun HomeScreen(
    settings: UserSettings,
    onSelectMode: (GameMode) -> Unit,
    onOpenCalibration: () -> Unit
) {
    Scaffold(containerColor = SkyBackground) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // App header badge
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(IndigoPrimary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(40.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Piano Notes",
                style = MaterialTheme.typography.headlineLarge,
                color = SlateDark
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Clé de sol • Do du milieu au Do aigu",
                style = MaterialTheme.typography.bodyLarge,
                color = SlateMuted
            )

            Spacer(modifier = Modifier.height(28.dp))

            ModeCard(
                title = GameMode.FREE_PRACTICE.titleFr,
                subtitle = GameMode.FREE_PRACTICE.subtitleFr,
                bestScore = settings.bestScoreFor(GameMode.FREE_PRACTICE),
                icon = Icons.Rounded.School,
                iconTint = EmeraldSuccess,
                iconBg = EmeraldSoft,
                onClick = { onSelectMode(GameMode.FREE_PRACTICE) }
            )

            Spacer(modifier = Modifier.height(14.dp))

            ModeCard(
                title = GameMode.TIMED_60S.titleFr,
                subtitle = GameMode.TIMED_60S.subtitleFr,
                bestScore = settings.bestScoreFor(GameMode.TIMED_60S),
                icon = Icons.Rounded.Timer,
                iconTint = IndigoPrimary,
                iconBg = IndigoLight,
                onClick = { onSelectMode(GameMode.TIMED_60S) }
            )

            Spacer(modifier = Modifier.height(14.dp))

            ModeCard(
                title = GameMode.SPRINT_15_NOTES.titleFr,
                subtitle = GameMode.SPRINT_15_NOTES.subtitleFr,
                bestScore = settings.bestScoreFor(GameMode.SPRINT_15_NOTES),
                icon = Icons.Rounded.Bolt,
                iconTint = GoldStar,
                iconBg = GoldSoft,
                onClick = { onSelectMode(GameMode.SPRINT_15_NOTES) }
            )

            Spacer(modifier = Modifier.height(26.dp))

            OutlinedButton(
                onClick = onOpenCalibration,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = null,
                    tint = IndigoPrimary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Tester le micro & accorder le piano",
                    style = MaterialTheme.typography.titleMedium,
                    color = IndigoPrimary
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Pose le téléphone près du piano, puis joue la note affichée !",
                style = MaterialTheme.typography.bodyMedium,
                color = SlateMuted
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
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(30.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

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
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = GoldStar,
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
