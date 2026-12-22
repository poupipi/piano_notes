package com.pianonotes.ui.screens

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
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianonotes.data.UserSettings
import com.pianonotes.game.HintDirection
import com.pianonotes.game.ScorePlayFeedback
import com.pianonotes.game.ScorePlayUiState
import com.pianonotes.model.NoteNotationSystem
import com.pianonotes.model.ScorePlayMode
import com.pianonotes.model.ScoreResultCalculator
import com.pianonotes.ui.components.ScoreGrandStaff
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
import kotlinx.coroutines.flow.StateFlow

@Composable
fun ScorePlayScreen(
    state: ScorePlayUiState,
    micLevelFlow: StateFlow<Float>,
    settings: UserSettings,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onRestart: () -> Unit,
    onMeasuresPerPageChange: (Int) -> Unit,
    onPlayModeChange: (ScorePlayMode) -> Unit,
    onJumpPage: (Int) -> Unit
) {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    // Automatically switch between 4 measures in landscape and 2 measures in portrait!
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE ||
        configuration.screenWidthDp >= 600
    LaunchedEffect(state.piece?.id, isLandscape) {
        val recommended = if (isLandscape) 4 else 2
        if (state.measuresPerPage != recommended) {
            onMeasuresPerPageChange(recommended)
        }
    }

    val piece = state.piece ?: return
    val activeStep = state.activeStep
    val pageStart = state.pageStartMeasureIndex
    val pageEndExclusive = (pageStart + state.measuresPerPage).coerceAtMost(piece.totalMeasures)
    val totalSteps = piece.totalPlayableSteps.coerceAtLeast(1)
    val progressFraction = (state.currentPlayableIndex.toFloat() / totalSteps.toFloat()).coerceIn(0f, 1f)
    val totalPages = ((piece.totalMeasures + state.measuresPerPage - 1) / state.measuresPerPage).coerceAtLeast(1)
    val currentPageIndex = pageStart / state.measuresPerPage

    Scaffold(
        containerColor = SnowyBackground,
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ScoreFeedbackBanner(
                    feedback = state.feedback,
                    audioError = state.audioError,
                    activeStepIsTwoHand = activeStep?.isTwoHandAttack == true,
                    leftHandMatched = state.leftHandMatched,
                    rightHandMatched = state.rightHandMatched,
                    completed = state.completed
                )

                // Isolated composable so mic level updates NEVER recompose ScoreGrandStaff!
                ScoreMicMeter(micLevelFlow = micLevelFlow)
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Compact Top Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Retour aux partitions",
                            tint = SlateDark
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "🎼 ${piece.title}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = SlateDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Mesures ${pageStart + 1}–$pageEndExclusive / ${piece.totalMeasures}  •  ${state.currentPlayableIndex.coerceAtMost(totalSteps)}/$totalSteps étapes",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateMuted
                        )
                    }

                    // Toggle 2 / 3 / 4 measures per block
                    val nextMpp = when (state.measuresPerPage) {
                        2 -> 3
                        3 -> 4
                        else -> 2
                    }
                    Surface(
                        onClick = { onMeasuresPerPageChange(nextMpp) },
                        color = FestiveGoldSoft,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "${state.measuresPerPage} mes.",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF92400E),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }

                    IconButton(onClick = onRestart, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Recommencer",
                            tint = SlateDark
                        )
                    }
                    IconButton(onClick = onOpenSettings, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Configuration",
                            tint = SlateDark
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Live Strict vs Tolerant Mode Selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isStrict = state.playMode == ScorePlayMode.STRICT
                    val isTolerant = state.playMode == ScorePlayMode.TOLERANT
                    Surface(
                        onClick = { onPlayModeChange(ScorePlayMode.STRICT) },
                        color = if (isStrict) ChristmasRedSoft else CardSurface,
                        shape = RoundedCornerShape(12.dp),
                        shadowElevation = if (isStrict) 2.dp else 0.dp,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "🔒 Mode strict",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isStrict) ChristmasRed else SlateMuted
                            )
                            Text(
                                text = "Bloque sur erreur",
                                fontSize = 11.sp,
                                color = if (isStrict) ChristmasRed.copy(alpha = 0.85f) else SlateMuted
                            )
                        }
                    }
                    Surface(
                        onClick = { onPlayModeChange(ScorePlayMode.TOLERANT) },
                        color = if (isTolerant) PineGreenSoft else CardSurface,
                        shape = RoundedCornerShape(12.dp),
                        shadowElevation = if (isTolerant) 2.dp else 0.dp,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "🌊 Mode tolérant",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isTolerant) PineGreen else SlateMuted
                            )
                            Text(
                                text = "Continue • ratées en rouge",
                                fontSize = 11.sp,
                                color = if (isTolerant) PineGreen.copy(alpha = 0.85f) else SlateMuted
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Piece progress bar
                LinearProgressIndicator(
                    progress = { progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = PineGreen,
                    trackColor = Color(0xFFE2E8F0)
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Completion Summary Card (5 stars for zero wrong notes, proportional otherwise)
                if (state.completed) {
                    val summary = ScoreResultCalculator.evaluate(
                        totalSteps = totalSteps,
                        missedStepCount = state.missedPlayableIndices.size,
                        wrongAttempts = state.wrongAttempts
                    )
                    val seconds = (state.elapsedMs / 1000L).coerceAtLeast(1L)
                    val goodLabel = if (summary.correctNotes <= 1) {
                        "${summary.correctNotes} bonne note"
                    } else {
                        "${summary.correctNotes} bonnes notes"
                    }
                    val wrongLabel = when (summary.wrongNotes) {
                        0 -> "0 fausse note"
                        1 -> "1 fausse note"
                        else -> "${summary.wrongNotes} fausses notes"
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = PineGreenSoft),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (summary.stars == 5) {
                                    "🎉 Parfait ! Sans faute ! 🎄"
                                } else {
                                    "🎉 Bravo ! Partition terminée ! 🎄"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = PineGreen,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            // 5-Star Rating Row
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                for (starIdx in 1..5) {
                                    val earned = starIdx <= summary.stars
                                    Icon(
                                        imageVector = if (earned) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                        contentDescription = null,
                                        tint = if (earned) FestiveGold else SlateMuted.copy(alpha = 0.45f),
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // Calculated Score + Accuracy + Time
                            Text(
                                text = "Score : ${summary.scorePoints} pts  •  ${summary.accuracyPercent} %  •  ${seconds}s",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF065F46),
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            // Good vs Wrong notes breakdown pills
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = CardSurface,
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = "✓ $goodLabel",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = PineGreen,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                                Surface(
                                    color = if (summary.wrongNotes == 0) FestiveGoldSoft else ChristmasRedSoft,
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = if (summary.wrongNotes == 0) "✨ $wrongLabel" else "✗ $wrongLabel",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (summary.wrongNotes == 0) Color(0xFF92400E) else ChristmasRed,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = onRestart,
                                    colors = ButtonDefaults.buttonColors(containerColor = PineGreen),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("Rejouer", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = onBack,
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("Autres partitions", fontWeight = FontWeight.Bold, color = PineGreen)
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Multi-Measure Grand Staff Card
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
                        // Active hand status pills
                        if (activeStep != null && !state.completed) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (activeStep.bassAttackNote != null) {
                                    Surface(
                                        color = if (state.leftHandMatched) PineGreenSoft else Color(0xFFDBEAFE),
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(
                                            text = if (state.leftHandMatched) "✓ Main gauche (fa)" else "❄️ Main gauche (fa)",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (state.leftHandMatched) PineGreen else Color(0xFF1D4ED8),
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                if (activeStep.trebleAttackNote != null) {
                                    Surface(
                                        color = if (state.rightHandMatched) PineGreenSoft else ChristmasRedSoft,
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(
                                            text = if (state.rightHandMatched) "✓ Main droite (sol)" else "🎄 Main droite (sol)",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (state.rightHandMatched) PineGreen else ChristmasRed,
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        ScoreGrandStaff(
                            piece = piece,
                            pageStartMeasureIndex = pageStart,
                            measuresPerPage = state.measuresPerPage,
                            currentPlayableIndex = state.currentPlayableIndex,
                            missedPlayableIndices = state.missedPlayableIndices,
                            leftHandMatched = state.leftHandMatched,
                            rightHandMatched = state.rightHandMatched,
                            isWrongHint = state.feedback is ScorePlayFeedback.GentleHint,
                            completed = state.completed,
                            height = if (isLandscape) 244.dp else 286.dp
                        )

                        // Active note name caption under the staff (respects French / German + mascot settings)
                        if (settings.showNoteNameUnderStaff && activeStep != null && !state.completed) {
                            Spacer(modifier = Modifier.height(6.dp))
                            val bass = activeStep.bassAttackNote
                            val treble = activeStep.trebleAttackNote
                            val isGerman = settings.notationSystem == NoteNotationSystem.GERMAN
                            Surface(
                                color = if (isGerman) FestiveGoldSoft else PineGreenSoft,
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (bass != null) {
                                        if (isGerman) {
                                            Text(text = bass.germanMascot.emoji, fontSize = 20.sp)
                                            Text(
                                                text = bass.staffCaptionName(settings.notationSystem),
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (state.leftHandMatched) PineGreen else Color(0xFF92400E)
                                            )
                                        } else {
                                            Text(
                                                text = if (treble != null) "G : ${bass.staffCaptionName(settings.notationSystem)}" else bass.staffCaptionName(settings.notationSystem),
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (state.leftHandMatched) PineGreen else Color(0xFF1D4ED8)
                                            )
                                        }
                                    }
                                    if (bass != null && treble != null) {
                                        Text(
                                            text = "+",
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = SlateMuted
                                        )
                                    }
                                    if (treble != null) {
                                        if (isGerman) {
                                            Text(text = treble.germanMascot.emoji, fontSize = 20.sp)
                                            Text(
                                                text = treble.staffCaptionName(settings.notationSystem),
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (state.rightHandMatched) PineGreen else Color(0xFF92400E)
                                            )
                                        } else {
                                            Text(
                                                text = if (bass != null) "D : ${treble.staffCaptionName(settings.notationSystem)}" else treble.staffCaptionName(settings.notationSystem),
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (state.rightHandMatched) PineGreen else ChristmasRed
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Page navigation controls (◀ / ▶)
                        if (totalPages > 1) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { onJumpPage(-1) },
                                    enabled = currentPageIndex > 0
                                ) {
                                    Icon(Icons.Rounded.ChevronLeft, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text("Bloc préc.", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    text = "Page ${currentPageIndex + 1} / $totalPages",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SlateMuted,
                                    fontWeight = FontWeight.Bold
                                )
                                TextButton(
                                    onClick = { onJumpPage(1) },
                                    enabled = currentPageIndex < totalPages - 1
                                ) {
                                    Text("Bloc suiv.", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun ScoreMicMeter(micLevelFlow: StateFlow<Float>) {
    val micLevel by micLevelFlow.collectAsStateWithLifecycle()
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
            tint = if (micLevel > 0.12f) PineGreen else SlateMuted,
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
            progress = { micLevel.coerceIn(0f, 1f) },
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = PineGreen,
            trackColor = Color(0xFFE2E8F0)
        )
    }
}

@Composable
private fun ScoreFeedbackBanner(
    feedback: ScorePlayFeedback,
    audioError: String?,
    activeStepIsTwoHand: Boolean,
    leftHandMatched: Boolean,
    rightHandMatched: Boolean,
    completed: Boolean
) {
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

    if (completed) {
        Surface(
            color = PineGreenSoft,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "🌟 Superbe ! Tu as terminé toute la partition !",
                color = PineGreen,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp)
            )
        }
        return
    }

    when (feedback) {
        ScorePlayFeedback.Listening -> {
            val oneHandMatched = activeStepIsTwoHand && (leftHandMatched xor rightHandMatched)
            val text = when {
                activeStepIsTwoHand && leftHandMatched && !rightHandMatched ->
                    "✓ Main gauche ok ! Ajoute la main droite 🎄"
                activeStepIsTwoHand && rightHandMatched && !leftHandMatched ->
                    "✓ Main droite ok ! Ajoute la main gauche ❄️"
                activeStepIsTwoHand ->
                    "👐 Joue les 2 notes surlignées ensemble…"
                else ->
                    "🎼 Joue la note surlignée à ton rythme…"
            }
            Surface(
                color = if (oneHandMatched) PineGreenSoft else CardSurface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (oneHandMatched) FontWeight.Bold else FontWeight.Normal,
                    color = if (oneHandMatched) PineGreen else SlateMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp)
                )
            }
        }

        is ScorePlayFeedback.GentleHint -> {
            val dirText = when (feedback.hintDirection) {
                HintDirection.HIGHER -> "plus haut ↑ (à droite)"
                HintDirection.LOWER -> "plus bas ↓ (à gauche)"
            }
            Surface(
                color = WarmAmberSoft,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(text = "🦌", fontSize = 18.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Tu as joué ${feedback.playedLabel} — essaie $dirText",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = WarmAmber
                    )
                }
            }
        }
    }
}
