package com.pianonotes.ui.screens

import android.content.pm.ApplicationInfo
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
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pianonotes.audio.AudioSourceVerdict
import com.pianonotes.data.UserSettings
import com.pianonotes.game.GameUiState
import com.pianonotes.game.HintDirection
import com.pianonotes.game.PlayFeedback
import com.pianonotes.model.Accidental
import com.pianonotes.model.ChristmasRewards
import com.pianonotes.model.Clef
import com.pianonotes.model.GameMode
import com.pianonotes.model.NoteNotationSystem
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
    settings: UserSettings,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onFinishPractice: () -> Unit,
    onRequestHint: () -> Unit
) {
    // Keep smartphone screen awake while resting on the piano stand
    val view = LocalView.current
    val context = LocalContext.current
    val isDebugBuild = remember(context) {
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FeedbackBanner(feedback = state.feedback, audioError = state.audioError)

                // Slim Microphone Listener Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CardSurface)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = null,
                        tint = if (state.micLevel > 0.12f) PineGreen else SlateMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Micro",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateMuted
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    LinearProgressIndicator(
                        progress = { state.micLevel.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = PineGreen,
                        trackColor = Color(0xFFE2E8F0)
                    )
                    if (isDebugBuild) {
                        Spacer(modifier = Modifier.width(8.dp))
                        val dbg = state.debugAudioStatus
                        val (badgeBg, badgeFg, badgeText) = when (dbg.verdict) {
                            AudioSourceVerdict.PIANO -> Triple(
                                PineGreenSoft,
                                PineGreen,
                                if (dbg.isLegatoHit) "🎹 Legato" else "🎹 Piano"
                            )
                            AudioSourceVerdict.VOICE_OR_NOISE -> Triple(
                                WarmAmberSoft,
                                WarmAmber,
                                "🗣️ ${dbg.reason.labelFr.ifBlank { "Voix ignorée" }}"
                            )
                            AudioSourceVerdict.SILENCE -> Triple(
                                Color(0xFFF1F5F9),
                                SlateMuted,
                                "🔇 Calme"
                            )
                        }
                        Surface(
                            color = badgeBg,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = badgeText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = badgeFg,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            SnowfallOverlay(flakeColor = Color(0xFF93C5FD), flakeCount = 14)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Compact Top Bar with integrated Hint & Finish actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Retour",
                            tint = SlateDark
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${state.difficulty.emoji} ${state.mode.titleFr}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = SlateDark
                        )
                        Text(
                            text = state.difficulty.titleFor(settings.notationSystem),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateMuted
                        )
                    }
                    IconButton(onClick = onOpenSettings, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Configuration",
                            tint = SlateDark
                        )
                    }
                    if (state.mode == GameMode.FREE_PRACTICE) {
                        if (!settings.showNoteNameUnderStaff && !state.showHintName) {
                            IconButton(onClick = onRequestHint, modifier = Modifier.size(38.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.Lightbulb,
                                    contentDescription = "Afficher un indice",
                                    tint = FestiveGold
                                )
                            }
                        }
                        TextButton(onClick = onFinishPractice) {
                            Icon(
                                imageVector = Icons.Rounded.Flag,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Bilan", fontSize = 13.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Sleek Single-Line HUD Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactHudChip(
                        text = "⭐ ${state.score} pts",
                        containerColor = ChristmasRedSoft,
                        contentColor = ChristmasRed,
                        modifier = Modifier.weight(1f)
                    )
                    CompactHudChip(
                        text = if (state.streak > 0) "🔥 Série ${state.streak}" else "Série 0",
                        containerColor = if (state.streak >= 3) FestiveGoldSoft else CardSurface,
                        contentColor = if (state.streak >= 3) Color(0xFFB45309) else SlateDark,
                        modifier = Modifier.weight(1f)
                    )
                    val thirdText = when (state.mode) {
                        GameMode.TIMED_60S -> "⏱ ${state.remainingSeconds ?: 0} s"
                        GameMode.SPRINT_15_NOTES -> "🎵 ${state.correctCount}/${state.mode.targetNoteCount}"
                        GameMode.FREE_PRACTICE -> "✓ ${state.correctCount} notes"
                    }
                    CompactHudChip(
                        text = thirdText,
                        containerColor = PineGreenSoft,
                        contentColor = PineGreen,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // HERO BIG LIVE CHRISTMAS TREE (2x bigger centerpiece!)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(198.dp),
                    shape = RoundedCornerShape(24.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 5.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        ChristmasTreeGraphic(
                            ornaments = activeOrnaments,
                            compact = true,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Top-left live decoration counter pill
                        Surface(
                            color = Color.Black.copy(alpha = 0.42f),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "🎄 ${state.treeDecorations} / ${ChristmasRewards.maxDecorations}",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp)
                            )
                        }

                        // Top-right next ornament preview pill
                        Surface(
                            color = Color.Black.copy(alpha = 0.42f),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                        ) {
                            val badgeText = when {
                                nextOrnament != null -> "Suivante : ${nextOrnament.emoji}"
                                else -> "🎅 Complet !"
                            }
                            Text(
                                text = badgeText,
                                color = FestiveGoldSoft,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp)
                            )
                        }

                        // Bottom reset notice when ornaments fall off after a mistake
                        if (state.feedback is PlayFeedback.Wrong && state.feedback.treeWasReset) {
                            Surface(
                                color = WarmAmber.copy(alpha = 0.90f),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 8.dp)
                            ) {
                                Text(
                                    text = "Oups ! Les décos ont glissé — on redécore ! 🎄",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                        } else if (state.treeDecorations == 0) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.42f),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 8.dp)
                            ) {
                                Text(
                                    text = "Enchaîne les bonnes notes pour décorer le sapin !",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Grand Staff Card (Treble + Bass always shown together)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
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
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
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
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        MusicStaff(
                            note = state.targetNote,
                            highlight = staffHighlight,
                            height = 226.dp
                        )

                        // Always show the target note name (and German animal figurine!) under the staves
                        if (settings.showNoteNameUnderStaff || state.showHintName) {
                            Spacer(modifier = Modifier.height(4.dp))
                            val target = state.targetNote
                            val isGerman = settings.notationSystem == NoteNotationSystem.GERMAN
                            val accidentalHint = when (target.accidental) {
                                Accidental.SHARP -> "  • touche noire à droite"
                                Accidental.FLAT -> "  • touche noire à gauche"
                                Accidental.NATURAL -> ""
                            }
                            Surface(
                                color = if (isGerman) FestiveGoldSoft else PineGreenSoft,
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    if (isGerman) {
                                        val mascot = target.germanMascot
                                        Text(text = mascot.emoji, fontSize = 24.sp)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "${target.staffCaptionName(settings.notationSystem)} — ${mascot.animalName}",
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF92400E)
                                        )
                                        if (accidentalHint.isNotEmpty()) {
                                            Text(
                                                text = accidentalHint,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = Color(0xFFB45309)
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = target.staffCaptionName(settings.notationSystem),
                                            fontSize = 21.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = PineGreen
                                        )
                                        if (accidentalHint.isNotEmpty()) {
                                            Text(
                                                text = accidentalHint,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = Color(0xFF047857)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun CompactHudChip(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        shadowElevation = 1.dp
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            color = contentColor,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 7.dp, horizontal = 6.dp)
        )
    }
}

@Composable
private fun FeedbackBanner(feedback: PlayFeedback, audioError: String?) {
    if (audioError != null) {
        Surface(
            color = WarmAmberSoft,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = audioError,
                color = WarmAmber,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(10.dp)
            )
        }
        return
    }

    AnimatedContent(targetState = feedback, label = "feedbackBanner") { current ->
        when (current) {
            PlayFeedback.Idle -> {
                Surface(
                    color = CardSurface,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "🎅 Les lutins écoutent ton piano…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp)
                    )
                }
            }

            is PlayFeedback.Correct -> {
                val reactionSec = String.format(Locale.FRANCE, "%.1f s", current.reactionTimeMs / 1000f)
                val ornamentNote = current.addedOrnament?.let { " • +${it.emoji} ${it.titleFr}" } ?: ""
                Surface(
                    color = PineGreenSoft,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = PineGreen,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${current.praiseFr} ${current.noteName}$ornamentNote (+${current.pointsEarned} pts • $reactionSec)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF065F46)
                        )
                    }
                }
            }

            is PlayFeedback.Wrong -> {
                val hintText = when (current.hintDirection) {
                    HintDirection.HIGHER -> "plus haut ↑ (à droite)"
                    HintDirection.LOWER -> "plus bas ↓ (à gauche)"
                }
                Surface(
                    color = WarmAmberSoft,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(text = "🦌", fontSize = 18.sp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Tu as joué ${current.playedLabel} — essaie $hintText",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = WarmAmber
                        )
                    }
                }
            }
        }
    }
}
