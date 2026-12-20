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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lightbulb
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
import com.pianonotes.model.Accidental
import com.pianonotes.model.ChristmasRewards
import com.pianonotes.model.Clef
import com.pianonotes.model.GameMode
import com.pianonotes.ui.components.ChristmasTreeGraphic
import com.pianonotes.ui.components.MusicStaff
import com.pianonotes.ui.components.SnowfallOverlay
import com.pianonotes.ui.components.StaffNoteHighlight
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
import com.pianonotes.ui.theme.WarmAmber
import com.pianonotes.ui.theme.WarmAmberSoft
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

    val activeOrnaments = ChristmasRewards.activeOrnaments(state.treeDecorations)
    val nextOrnament = ChristmasRewards.nextOrnament(state.treeDecorations)

    Scaffold(
        containerColor = SnowyBackground,
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardSurface)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = null,
                    tint = if (state.micLevel > 0.1f) PineGreen else SlateMuted,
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
                    color = PineGreen,
                    trackColor = Color(0xFFE2E8F0)
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            SnowfallOverlay(flakeColor = Color(0xFF93C5FD), flakeCount = 18)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top bar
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${state.difficulty.emoji} ${state.mode.titleFr}",
                            style = MaterialTheme.typography.titleLarge,
                            color = SlateDark
                        )
                        Text(
                            text = state.difficulty.titleFr,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateMuted
                        )
                    }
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

                Spacer(modifier = Modifier.height(6.dp))

                // HUD Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HudPill(
                        label = "Points",
                        value = "${state.score}",
                        containerColor = ChristmasRedSoft,
                        valueColor = ChristmasRed,
                        modifier = Modifier.weight(1f)
                    )
                    HudPill(
                        label = "Série",
                        value = if (state.streak > 0) "${state.streak} 🔥" else "0",
                        containerColor = if (state.streak >= 3) FestiveGoldSoft else CardSurface,
                        valueColor = if (state.streak >= 3) Color(0xFFB45309) else SlateDark,
                        modifier = Modifier.weight(1f)
                    )
                    val thirdLabel = when (state.mode) {
                        GameMode.TIMED_60S -> "Temps"
                        GameMode.SPRINT_15_NOTES -> "Notes"
                        GameMode.FREE_PRACTICE -> "Sapin"
                    }
                    val thirdValue = when (state.mode) {
                        GameMode.TIMED_60S -> "${state.remainingSeconds ?: 0} s"
                        GameMode.SPRINT_15_NOTES -> "${state.correctCount}/${state.mode.targetNoteCount}"
                        GameMode.FREE_PRACTICE -> "🎄 ${state.treeDecorations}/${ChristmasRewards.maxDecorations}"
                    }
                    HudPill(
                        label = thirdLabel,
                        value = thirdValue,
                        containerColor = PineGreenSoft,
                        valueColor = PineGreen,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // LIVE Christmas Tree Card: decorates 1 ornament per consecutive hit, resets on miss!
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ChristmasTreeGraphic(
                            ornaments = activeOrnaments,
                            compact = true,
                            modifier = Modifier
                                .size(width = 86.dp, height = 98.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sapin : ${state.treeDecorations} / ${ChristmasRewards.maxDecorations} décorations",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = SlateDark
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            val treeSubtext = when {
                                state.feedback is PlayFeedback.Wrong && state.feedback.treeWasReset ->
                                    "Oups ! Les décos ont glissé — on redécore ! 🎄"
                                nextOrnament != null ->
                                    "Prochaine : ${nextOrnament.emoji} ${nextOrnament.titleFr}"
                                else ->
                                    "🌟 Sapin complet ! Continue ta série !"
                            }
                            Text(
                                text = treeSubtext,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (state.feedback is PlayFeedback.Wrong && state.feedback.treeWasReset) {
                                    WarmAmber
                                } else {
                                    PineGreen
                                },
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = {
                                    state.treeDecorations.toFloat() / ChristmasRewards.maxDecorations.toFloat()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = FestiveGold,
                                trackColor = Color(0xFFE2E8F0)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Grand Staff Card (Treble + Bass always shown together)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val isTreble = state.targetNote.clef == Clef.TREBLE
                            Surface(
                                color = if (isTreble) ChristmasRedSoft else Color(0xFFDBEAFE),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = if (isTreble) "🎄 Clé de sol (main droite)" else "❄️ Clé de fa (main gauche)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isTreble) ChristmasRed else Color(0xFF1D4ED8),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }

                            if (state.targetNote.accidental != Accidental.NATURAL) {
                                Surface(
                                    color = FestiveGoldSoft,
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = if (state.targetNote.accidental == Accidental.SHARP) "Touche noire ♯" else "Touche noire ♭",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF92400E),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        MusicStaff(
                            note = state.targetNote,
                            highlight = staffHighlight,
                            height = 256.dp
                        )

                        if (state.showHintName) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Surface(
                                color = PineGreenSoft,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                val extra = when (state.targetNote.accidental) {
                                    Accidental.SHARP -> " (touche noire juste à droite)"
                                    Accidental.FLAT -> " (touche noire juste à gauche)"
                                    Accidental.NATURAL -> ""
                                }
                                Text(
                                    text = "Indice : ${state.targetNote.displayFrenchName}$extra",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = PineGreen,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Feedback Banner
                FeedbackBanner(feedback = state.feedback, audioError = state.audioError)

                // Optional Hint Button in Free Practice mode
                if (state.mode == GameMode.FREE_PRACTICE && !state.showHintName) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FilledTonalButton(
                        onClick = onRequestHint,
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lightbulb,
                            contentDescription = null,
                            tint = FestiveGold
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Afficher un indice")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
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
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = SlateMuted
            )
            Text(
                text = value,
                fontSize = 18.sp,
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
            color = WarmAmberSoft,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = audioError,
                color = WarmAmber,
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
                        .height(58.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "🎅 Les lutins écoutent ton piano…",
                        style = MaterialTheme.typography.bodyLarge,
                        color = SlateMuted
                    )
                }
            }

            is PlayFeedback.Correct -> {
                val reactionSec = String.format(Locale.FRANCE, "%.1f s", current.reactionTimeMs / 1000f)
                val ornamentNote = current.addedOrnament?.let { " • +${it.emoji} ${it.titleFr}" } ?: ""
                Surface(
                    color = PineGreenSoft,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = PineGreen,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "${current.praiseFr} ${current.noteName}$ornamentNote",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF065F46)
                            )
                            Text(
                                text = "+${current.pointsEarned} pts • $reactionSec" + if (current.speedBonus >= 75) " ⚡" else "",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF047857)
                            )
                        }
                    }
                }
            }

            is PlayFeedback.Wrong -> {
                val hintText = when (current.hintDirection) {
                    HintDirection.HIGHER -> "essaie plus haut ↑ (à droite)"
                    HintDirection.LOWER -> "essaie plus bas ↓ (à gauche)"
                }
                Surface(
                    color = WarmAmberSoft,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(text = "🦌", fontSize = 22.sp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Tu as joué ${current.playedLabel} — $hintText",
                            style = MaterialTheme.typography.titleMedium,
                            color = WarmAmber
                        )
                    }
                }
            }
        }
    }
}
