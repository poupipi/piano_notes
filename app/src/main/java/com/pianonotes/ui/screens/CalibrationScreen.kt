package com.pianonotes.ui.screens

import android.content.pm.ApplicationInfo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import com.pianonotes.game.CalibrationUiState
import com.pianonotes.game.DebugAudioStatus
import com.pianonotes.model.NoteNotationSystem
import com.pianonotes.ui.components.MusicStaff
import com.pianonotes.ui.components.StaffNoteHighlight
import com.pianonotes.ui.theme.CardSurface
import com.pianonotes.ui.theme.ChristmasRed
import com.pianonotes.ui.theme.PineGreen
import com.pianonotes.ui.theme.PineGreenSoft
import com.pianonotes.ui.theme.SlateDark
import com.pianonotes.ui.theme.SlateMuted
import com.pianonotes.ui.theme.SnowyBackground
import com.pianonotes.ui.theme.WarmAmber
import com.pianonotes.ui.theme.WarmAmberSoft
import java.util.Locale

@Composable
fun CalibrationScreen(
    state: CalibrationUiState,
    settings: UserSettings,
    onBack: () -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onToggleHaptics: (Boolean) -> Unit
) {
    val view = LocalView.current
    val context = LocalContext.current
    val isDebugBuild = remember(context) {
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    Scaffold(containerColor = SnowyBackground) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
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
                    text = "Test micro & réglages 🎄",
                    style = MaterialTheme.typography.titleLarge,
                    color = SlateDark
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Live detected note card + mini staff preview (supports C3..C5 + black keys!)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Joue quelques notes du Do3 au Do5 (blanches ou noires)",
                        style = MaterialTheme.typography.titleMedium,
                        color = SlateMuted
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    val note = state.detectedNote
                    val staffNote = note?.calibrationStaffNote
                    val liveLabel = when {
                        note == null -> "—"
                        settings.notationSystem == NoteNotationSystem.GERMAN && staffNote != null ->
                            "${staffNote.germanMascot.emoji} ${note.fullGermanLabel} (${staffNote.germanMascot.animalName})"
                        else -> note.fullLabel(settings.notationSystem)
                    }
                    Text(
                        text = liveLabel,
                        fontSize = if (settings.notationSystem == NoteNotationSystem.GERMAN && staffNote != null) 30.sp else 44.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (state.isInPlayableRange) PineGreen else ChristmasRed
                    )

                    val detailText = if (note != null) {
                        val freqStr = String.format(Locale.FRANCE, "%.1f Hz", note.frequencyHz)
                        val centsSign = if (note.centsOffset >= 0) "+" else ""
                        val centsStr = "$centsSign${note.centsOffset.toInt()} cents"
                        val staffInfo = note.calibrationStaffNote?.clef?.labelFr
                        val rangeInfo = if (staffInfo != null) "✓ $staffInfo" else "Hors plage Do3–Do5"
                        "$freqStr ($centsStr) • $rangeInfo"
                    } else {
                        state.audioError ?: "En attente d'une note de piano…"
                    }

                    Text(
                        text = detailText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateMuted
                    )

                    if (isDebugBuild) {
                        Spacer(modifier = Modifier.height(8.dp))
                        DebugAudioIndicator(status = state.debugAudioStatus)
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    MusicStaff(
                        note = note?.calibrationStaffNote,
                        highlight = if (state.isInPlayableRange) StaffNoteHighlight.CORRECT else StaffNoteHighlight.NORMAL,
                        height = 240.dp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Volume & sensitivity controls
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp)
                ) {
                    Text(
                        text = "Niveau du microphone",
                        style = MaterialTheme.typography.titleMedium,
                        color = SlateDark
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { state.micLevel.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp)),
                        color = if (state.currentRms >= settings.micSensitivityRms) PineGreen else ChristmasRed,
                        trackColor = Color(0xFFE2E8F0)
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    Text(
                        text = "Seuil anti-bruit",
                        style = MaterialTheme.typography.titleMedium,
                        color = SlateDark
                    )
                    Text(
                        text = "Parle à côté : rien ne doit se déclencher. Puis joue une note au piano !",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateMuted
                    )
                    Slider(
                        value = settings.micSensitivityRms.coerceIn(0.015f, 0.120f),
                        onValueChange = onSensitivityChange,
                        valueRange = 0.015f..0.120f
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Sensible (calme)", style = MaterialTheme.typography.bodyMedium, color = SlateMuted)
                        Text("Strict (bruyant)", style = MaterialTheme.typography.bodyMedium, color = SlateMuted)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Vibration de retour",
                                style = MaterialTheme.typography.titleMedium,
                                color = SlateDark
                            )
                            Text(
                                text = "Petite vibration silencieuse à chaque note détectée",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SlateMuted
                            )
                        }
                        Switch(
                            checked = settings.hapticFeedbackEnabled,
                            onCheckedChange = onToggleHaptics
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DebugAudioIndicator(status: DebugAudioStatus) {
    val (bgColor, fgColor, title) = when (status.verdict) {
        AudioSourceVerdict.PIANO -> Triple(
            PineGreenSoft,
            PineGreen,
            if (status.isLegatoHit) "🎹 Piano validé (legato)" else "🎹 Piano validé"
        )
        AudioSourceVerdict.VOICE_OR_NOISE -> Triple(
            WarmAmberSoft,
            WarmAmber,
            "🗣️ Voix / bruit ignoré • ${status.reason.labelFr.ifBlank { "rejeté" }}"
        )
        AudioSourceVerdict.SILENCE -> Triple(
            Color(0xFFF1F5F9),
            SlateMuted,
            "🔇 Calme (en attente)"
        )
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = fgColor,
                textAlign = TextAlign.Center
            )
            val yinInfo = if (status.rawYinHz != null) {
                String.format(Locale.FRANCE, "YIN %.0fHz(%.2f)", status.rawYinHz, status.rawYinConfidence)
            } else {
                String.format(Locale.FRANCE, "YIN —(%.2f)", status.rawYinConfidence)
            }
            val metricsLine = String.format(
                Locale.FRANCE,
                "DEBUG • %s • Att %.1fx • Pur %.1fx • Stab %d%% • Jit %dc",
                yinInfo,
                status.onsetSharpness,
                status.harmonicPurity,
                (status.timbreStability * 100f).toInt(),
                status.pitchJitterCents.toInt()
            )
            Text(
                text = metricsLine,
                fontSize = 11.sp,
                color = SlateMuted,
                textAlign = TextAlign.Center
            )
        }
    }
}

