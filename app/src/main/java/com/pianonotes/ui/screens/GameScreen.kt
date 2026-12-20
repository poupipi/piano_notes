package com.pianonotes.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pianonotes.game.GameUiState
import com.pianonotes.game.HintDirection
import com.pianonotes.game.PlayFeedback
import com.pianonotes.model.GameMode
import com.pianonotes.ui.components.MusicStaff
import com.pianonotes.ui.components.StaffNoteHighlight
import com.pianonotes.ui.theme.AmberHint
import com.pianonotes.ui.theme.AmberSoft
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
import java.util.Locale

@Composable
fun GameScreen(
    state: GameUiState,
    onBack: () -> Unit,
    onFinishPractice: () -> Unit,
    onRequestHint: () -> Unit
) {
    // Keep smartphone screen awake while resting on the piano stand
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    val staffHighlight = when {
        state.isTransitioning -> StaffNoteHighlight.CORRECT
        state.feedback is PlayFeedback.Wrong -> StaffNoteHighlight.HINT
        else -> StaffNoteHighlight.NORMAL
    }

    Scaffold(containerColor = SkyBackground) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar: back button + mode title + finish action (for free practice)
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
                    text = state.mode.titleFr,
                    style = MaterialTheme.typography.titleLarge,
                    color = SlateDark,
                    modifier = Modifier.weight(1f)
                )
                if (state.mode == GameMode.FREE_PRACTICE) {
                    TextButton(onClick = onFinishPractice) {
                        Icon(
                            imageVector = Icons.Rounded.Flag,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Bilan")
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // HUD row: Score, Streak, Progress/Timer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HudPill(
                    label = "Points",
                    value = "${state.score}",
                    containerColor = IndigoLight,
                    valueColor = IndigoPrimary,
                    modifier = Modifier.weight(1f)
                )
                HudPill(
                    label = "Série",
                    value = if (state.streak > 0) "${state.streak} 🔥" else "0",
                    containerColor = if (state.streak >= 3) GoldSoft else CardSurface,
                    valueColor = if (state.streak >= 3) AmberHint else SlateDark,
                    modifier = Modifier.weight(1f)
                )
                val thirdLabel = when (state.mode) {
                    GameMode.TIMED_60S -> "Temps"
                    GameMode.SPRINT_15_NOTES -> "Notes"
                    GameMode.FREE_PRACTICE -> "Réussies"
                }
                val thirdValue = when (state.mode) {
                    GameMode.TIMED_60S -> "${state.remainingSeconds ?: 0} s"
                    GameMode.SPRINT_15_NOTES -> "${state.correctCount}/${state.mode.targetNoteCount}"
                    GameMode.FREE_PRACTICE -> "${state.correctCount}"
                }
                HudPill(
                    label = thirdLabel,
                    value = thirdValue,
                    containerColor = CardSurface,
                    valueColor = SlateDark,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Musical Staff Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Joue cette note au piano",
                        style = MaterialTheme.typography.titleMedium,
                        color = SlateMuted
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    MusicStaff(
                        note = state.targetNote,
                        highlight = staffHighlight,
                        height = 230.dp
                    )

                    if (state.showHintName) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            color = IndigoLight,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = "Indice : ${state.targetNote.displayWithOctave}",
                                style = MaterialTheme.typography.titleMedium,
                                color = IndigoPrimary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Feedback Banner
            FeedbackBanner(feedback = state.feedback, audioError = state.audioError)

            Spacer(modifier = Modifier.weight(1f))

            // Optional Hint Button in Free Practice mode
            if (state.mode == GameMode.FREE_PRACTICE && !state.showHintName) {
                FilledTonalButton(
                    onClick = onRequestHint,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lightbulb,
                        contentDescription = null,
                        tint = GoldStar
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Afficher un indice")
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Live Microphone Listener Indicator
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardSurface)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = null,
                    tint = if (state.micLevel > 0.1f) EmeraldSuccess else SlateMuted,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Micro actif",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateMuted
                )
                Spacer(modifier = Modifier.width(12.dp))
                LinearProgressIndicator(
                    progress = { state.micLevel.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = EmeraldSuccess,
                    trackColor = Color(0xFFE2E8F0)
                )
            }
        }
    }
}

@Composable
private fun HudPill(
    label: String,
    value: String,
    containerColor: Color,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = SlateMuted
            )
            Text(
                text = value,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = valueColor
            )
        }
    }
}

@Composable
private fun FeedbackBanner(feedback: PlayFeedback, audioError: String?) {
    if (audioError != null) {
        Surface(
            color = AmberSoft,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = audioError,
                color = AmberHint,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(14.dp)
            )
        }
        return
    }

    AnimatedContent(targetState = feedback, label = "feedbackBanner") { current ->
        when (current) {
            PlayFeedback.Idle -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "J'écoute ton piano…",
                        style = MaterialTheme.typography.bodyLarge,
                        color = SlateMuted
                    )
                }
            }

            is PlayFeedback.Correct -> {
                val reactionSec = String.format(Locale.FRANCE, "%.1f s", current.reactionTimeMs / 1000f)
                val bonusText = buildString {
                    append("+${current.pointsEarned} pts")
                    if (current.multiplier > 1f) {
                        append(" (x${if (current.multiplier == current.multiplier.toInt().toFloat()) current.multiplier.toInt() else current.multiplier})")
                    }
                }
                Surface(
                    color = EmeraldSoft,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldSuccess,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Bravo ! ${current.noteName}  •  $bonusText",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF065F46)
                            )
                            Text(
                                text = "Temps : $reactionSec" + if (current.speedBonus >= 75) " ⚡ Ultra rapide !" else "",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF047857)
                            )
                        }
                    }
                }
            }

            is PlayFeedback.Wrong -> {
                val hintText = when (current.hintDirection) {
                    HintDirection.HIGHER -> "essaie un peu plus haut ↑ (vers la droite)"
                    HintDirection.LOWER -> "essaie un peu plus bas ↓ (vers la gauche)"
                }
                Surface(
                    color = AmberSoft,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            tint = AmberHint,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Tu as joué ${current.playedLabel} — $hintText",
                            style = MaterialTheme.typography.titleMedium,
                            color = AmberHint
                        )
                    }
                }
            }
        }
    }
}
