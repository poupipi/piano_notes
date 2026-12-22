package com.pianonotes.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.pianonotes.ui.theme.FestiveGoldBright
import com.pianonotes.ui.theme.FestiveGoldSoft
import com.pianonotes.ui.theme.PineGreen
import com.pianonotes.ui.theme.PineGreenSoft
import com.pianonotes.ui.theme.SlateDark
import com.pianonotes.ui.theme.SlateMuted
import com.pianonotes.ui.theme.SnowyBackground
import com.pianonotes.ui.theme.WarmAmber
import com.pianonotes.ui.theme.WarmAmberSoft
import kotlinx.coroutines.launch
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
    val density = LocalDensity.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    val isTwoHands = state.mode == GameMode.TWO_HANDS && state.secondaryTargetNote != null
    val staffHighlight = when {
        state.isTransitioning || (isTwoHands && state.rightHandMatched) -> StaffNoteHighlight.CORRECT
        state.feedback is PlayFeedback.Wrong -> StaffNoteHighlight.HINT
        else -> StaffNoteHighlight.NORMAL
    }
    val secondaryStaffHighlight = when {
        state.isTransitioning || (isTwoHands && state.leftHandMatched) -> StaffNoteHighlight.CORRECT
        state.feedback is PlayFeedback.Wrong -> StaffNoteHighlight.HINT
        else -> StaffNoteHighlight.NORMAL
    }

    val activeOrnaments = ChristmasRewards.activeOrnaments(state.treeDecorations)
    val nextOrnament = ChristmasRewards.nextOrnament(state.treeDecorations)
    val isSantaIlluminated = state.treeDecorations >= ChristmasRewards.maxDecorations

    // Smooth rolling score + lively spring bounce on every successful note increment
    val animatedScore by animateIntAsState(
        targetValue = state.score,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "animatedScore"
    )
    val counterPopScale = remember { Animatable(1f) }
    val cardHitFlash = remember { Animatable(0f) }
    val floatingProgress = remember { Animatable(1f) }
    var floatingBadgeText by remember { mutableStateOf("") }

    val santaBorderAlpha by animateFloatAsState(
        targetValue = if (isSantaIlluminated) {
            (0.62f + (state.santaGlowLevel.coerceAtMost(10) / 10f) * 0.38f).coerceAtMost(1f)
        } else {
            0f
        },
        animationSpec = tween(durationMillis = 450),
        label = "santaBorderAlpha"
    )

    LaunchedEffect(state.correctCount) {
        if (state.correctCount > 0) {
            val correctFeedback = state.feedback as? PlayFeedback.Correct
            floatingBadgeText = when {
                correctFeedback?.addedOrnament?.id == "santa_claus" ->
                    "✨ 🎅 Le Père Noël s'illumine ! ✨"
                state.santaGlowLevel > 0 -> {
                    val pts = correctFeedback?.pointsEarned?.let { " • +$it pts" } ?: ""
                    "🌟 🎅 Éclat +${state.santaGlowLevel} !$pts"
                }
                correctFeedback?.addedOrnament != null ->
                    "✨ +${correctFeedback.addedOrnament.emoji} +${correctFeedback.pointsEarned} pts"
                correctFeedback != null ->
                    "✨ +${correctFeedback.pointsEarned} pts"
                else -> "✨ +1 !"
            }
            launch {
                counterPopScale.snapTo(1.18f)
                counterPopScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
            launch {
                cardHitFlash.snapTo(1f)
                cardHitFlash.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
                )
            }
            launch {
                floatingProgress.snapTo(0f)
                floatingProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 820, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    Scaffold(
        containerColor = SnowyBackground,
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FeedbackBanner(
                    feedback = state.feedback,
                    audioError = state.audioError,
                    isTwoHands = isTwoHands,
                    leftHandMatched = state.leftHandMatched,
                    rightHandMatched = state.rightHandMatched
                )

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
                    if (state.mode == GameMode.FREE_PRACTICE || state.mode == GameMode.TWO_HANDS) {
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

                // Sleek Single-Line HUD Strip with lively hit pop animations
                val popScale = counterPopScale.value
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactHudChip(
                        text = "⭐ $animatedScore pts",
                        containerColor = ChristmasRedSoft,
                        contentColor = ChristmasRed,
                        modifier = Modifier.weight(1f)
                    )
                    CompactHudChip(
                        text = if (state.streak > 0) "🔥 Série ${state.streak}" else "Série 0",
                        containerColor = if (state.streak >= 3) FestiveGoldSoft else CardSurface,
                        contentColor = if (state.streak >= 3) Color(0xFFB45309) else SlateDark,
                        modifier = Modifier
                            .weight(1f)
                            .graphicsLayer {
                                scaleX = popScale
                                scaleY = popScale
                            }
                    )
                    val thirdText = when (state.mode) {
                        GameMode.TIMED_60S -> "⏱ ${state.remainingSeconds ?: 0} s"
                        GameMode.SPRINT_15_NOTES -> "🎵 ${state.correctCount}/${state.mode.targetNoteCount}"
                        GameMode.FREE_PRACTICE -> "✓ ${state.correctCount} notes"
                        GameMode.TWO_HANDS -> "👐 ${state.correctCount} accords"
                    }
                    CompactHudChip(
                        text = thirdText,
                        containerColor = PineGreenSoft,
                        contentColor = PineGreen,
                        modifier = Modifier
                            .weight(1f)
                            .graphicsLayer {
                                if (state.mode != GameMode.TIMED_60S) {
                                    scaleX = popScale
                                    scaleY = popScale
                                }
                            }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // HERO BIG LIVE CHRISTMAS TREE (2x bigger centerpiece!)
                val combinedGlowAlpha = maxOf(santaBorderAlpha, cardHitFlash.value * 0.90f)
                val cardBorder = if (combinedGlowAlpha > 0.04f) {
                    BorderStroke(
                        width = if (isSantaIlluminated) {
                            (2.2f + (state.santaGlowLevel.coerceAtMost(8) / 8f) * 1.6f).dp
                        } else {
                            2.dp
                        },
                        color = FestiveGoldBright.copy(alpha = combinedGlowAlpha)
                    )
                } else {
                    null
                }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(198.dp),
                    shape = RoundedCornerShape(24.dp),
                    border = cardBorder,
                    elevation = CardDefaults.cardElevation(
                        defaultElevation = if (isSantaIlluminated) 9.dp else 5.dp
                    )
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        ChristmasTreeGraphic(
                            ornaments = activeOrnaments,
                            compact = true,
                            celebrationPulse = state.correctCount,
                            santaGlowLevel = state.santaGlowLevel,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Top-left live decoration counter pill (pops on every hit!)
                        Surface(
                            color = if (isSantaIlluminated) {
                                Color(0xFF92400E).copy(alpha = 0.72f)
                            } else {
                                Color.Black.copy(alpha = 0.42f)
                            },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                                .graphicsLayer {
                                    scaleX = popScale
                                    scaleY = popScale
                                }
                        ) {
                            val counterText = if (state.santaGlowLevel > 0) {
                                "✨ 24 (+${state.santaGlowLevel})"
                            } else {
                                "🎄 ${state.treeDecorations} / ${ChristmasRewards.maxDecorations}"
                            }
                            Text(
                                text = counterText,
                                color = if (isSantaIlluminated) FestiveGoldSoft else Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp)
                            )
                        }

                        // Top-right next ornament preview / Santa illumination pill
                        Surface(
                            color = if (isSantaIlluminated) {
                                Color(0xFFB45309).copy(alpha = 0.78f)
                            } else {
                                Color.Black.copy(alpha = 0.42f)
                            },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .graphicsLayer {
                                    if (isSantaIlluminated) {
                                        scaleX = popScale
                                        scaleY = popScale
                                    }
                                }
                        ) {
                            val badgeText = when {
                                nextOrnament != null -> "Suivante : ${nextOrnament.emoji}"
                                state.santaGlowLevel > 0 -> "🌟 🎅 Éclat +${state.santaGlowLevel}"
                                else -> "✨ 🎅 Illuminé !"
                            }
                            Text(
                                text = badgeText,
                                color = if (isSantaIlluminated) Color(0xFFFFFBEB) else FestiveGoldSoft,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp)
                            )
                        }

                        // Floating rising celebration badge on every successful note increment
                        val floatT = floatingProgress.value
                        if (floatT < 0.99f && floatingBadgeText.isNotEmpty()) {
                            val floatAlpha = when {
                                floatT < 0.15f -> floatT / 0.15f
                                floatT > 0.65f -> ((1f - floatT) / 0.35f).coerceIn(0f, 1f)
                                else -> 1f
                            }
                            val floatOffsetPx = with(density) { (16.dp - 42.dp * floatT).toPx() }
                            val floatScale = 0.88f + 0.16f * (1f - kotlin.math.abs(floatT - 0.25f)).coerceIn(0f, 1f)
                            Surface(
                                color = if (isSantaIlluminated) {
                                    FestiveGoldBright.copy(alpha = 0.95f)
                                } else {
                                    PineGreen.copy(alpha = 0.92f)
                                },
                                shape = RoundedCornerShape(999.dp),
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .graphicsLayer {
                                        alpha = floatAlpha
                                        translationY = floatOffsetPx
                                        scaleX = floatScale
                                        scaleY = floatScale
                                    }
                            ) {
                                Text(
                                    text = floatingBadgeText,
                                    color = if (isSantaIlluminated) Color(0xFF78350F) else Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                                )
                            }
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
                        if (isTwoHands) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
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
                        } else {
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
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        MusicStaff(
                            note = state.targetNote,
                            highlight = staffHighlight,
                            secondaryNote = state.secondaryTargetNote,
                            secondaryHighlight = secondaryStaffHighlight,
                            height = 226.dp
                        )

                        // Always show the target note name(s) (and German animal figurine!) under the staves
                        if (settings.showNoteNameUnderStaff || state.showHintName) {
                            Spacer(modifier = Modifier.height(4.dp))
                            val target = state.targetNote
                            val secondary = state.secondaryTargetNote
                            val isGerman = settings.notationSystem == NoteNotationSystem.GERMAN
                            if (secondary != null && state.mode == GameMode.TWO_HANDS) {
                                Surface(
                                    color = if (isGerman) FestiveGoldSoft else PineGreenSoft,
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (isGerman) {
                                            val bassMascot = secondary.germanMascot
                                            val trebleMascot = target.germanMascot
                                            Text(text = bassMascot.emoji, fontSize = 21.sp)
                                            Text(
                                                text = secondary.staffCaptionName(settings.notationSystem),
                                                fontSize = 19.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (state.leftHandMatched) PineGreen else Color(0xFF92400E)
                                            )
                                            Text(
                                                text = "+",
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = SlateMuted
                                            )
                                            Text(text = trebleMascot.emoji, fontSize = 21.sp)
                                            Text(
                                                text = target.staffCaptionName(settings.notationSystem),
                                                fontSize = 19.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (state.rightHandMatched) PineGreen else Color(0xFF92400E)
                                            )
                                        } else {
                                            Text(
                                                text = "G : ${secondary.staffCaptionName(settings.notationSystem)}",
                                                fontSize = 19.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (state.leftHandMatched) PineGreen else Color(0xFF1D4ED8)
                                            )
                                            Text(
                                                text = "+",
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = SlateMuted
                                            )
                                            Text(
                                                text = "D : ${target.staffCaptionName(settings.notationSystem)}",
                                                fontSize = 19.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (state.rightHandMatched) PineGreen else ChristmasRed
                                            )
                                        }
                                    }
                                }
                            } else {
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
private fun FeedbackBanner(
    feedback: PlayFeedback,
    audioError: String?,
    isTwoHands: Boolean = false,
    leftHandMatched: Boolean = false,
    rightHandMatched: Boolean = false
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

    AnimatedContent(targetState = feedback, label = "feedbackBanner") { current ->
        when (current) {
            PlayFeedback.Idle -> {
                val oneHandMatched = isTwoHands && (leftHandMatched xor rightHandMatched)
                val idleText = when {
                    isTwoHands && leftHandMatched && !rightHandMatched ->
                        "✓ Main gauche ok ! Ajoute la main droite 🎄"
                    isTwoHands && rightHandMatched && !leftHandMatched ->
                        "✓ Main droite ok ! Ajoute la main gauche ❄️"
                    isTwoHands ->
                        "👐 Joue les 2 notes ensemble sur ton piano…"
                    else ->
                        "🎅 Les lutins écoutent ton piano…"
                }
                Surface(
                    color = if (oneHandMatched) PineGreenSoft else CardSurface,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = idleText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (oneHandMatched) FontWeight.Bold else FontWeight.Normal,
                        color = if (oneHandMatched) PineGreen else SlateMuted,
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
