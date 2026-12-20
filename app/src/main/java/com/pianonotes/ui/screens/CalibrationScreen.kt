package com.pianonotes.ui.screens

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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pianonotes.data.UserSettings
import com.pianonotes.game.CalibrationUiState
import com.pianonotes.ui.components.MusicStaff
import com.pianonotes.ui.components.StaffNoteHighlight
import com.pianonotes.ui.theme.CardSurface
import com.pianonotes.ui.theme.EmeraldSuccess
import com.pianonotes.ui.theme.IndigoPrimary
import com.pianonotes.ui.theme.SkyBackground
import com.pianonotes.ui.theme.SlateDark
import com.pianonotes.ui.theme.SlateMuted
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
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    Scaffold(containerColor = SkyBackground) { innerPadding ->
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
                    text = "Test micro & réglages",
                    style = MaterialTheme.typography.titleLarge,
                    color = SlateDark
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Live detected note card + mini staff preview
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
                        text = "Joue quelques notes du Do4 au Do5",
                        style = MaterialTheme.typography.titleMedium,
                        color = SlateMuted
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    val note = state.detectedNote
                    Text(
                        text = note?.fullFrenchLabel ?: "—",
                        fontSize = 44.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (state.isInTargetRange) EmeraldSuccess else IndigoPrimary
                    )

                    val detailText = if (note != null) {
                        val freqStr = String.format(Locale.FRANCE, "%.1f Hz", note.frequencyHz)
                        val centsSign = if (note.centsOffset >= 0) "+" else ""
                        val centsStr = "$centsSign${note.centsOffset.toInt()} cents"
                        val rangeInfo = if (state.isInTargetRange) "✓ Dans la plage du jeu" else "Hors plage Do4–Do5"
                        "$freqStr ($centsStr) • $rangeInfo"
                    } else {
                        state.audioError ?: "En attente d'une note de piano…"
                    }

                    Text(
                        text = detailText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateMuted
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    MusicStaff(
                        note = note?.matchingTarget,
                        highlight = if (state.isInTargetRange) StaffNoteHighlight.CORRECT else StaffNoteHighlight.NORMAL,
                        height = 175.dp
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
                        color = if (state.currentRms >= settings.micSensitivityRms) EmeraldSuccess else IndigoPrimary,
                        trackColor = Color(0xFFE2E8F0)
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    Text(
                        text = "Seuil anti-bruit",
                        style = MaterialTheme.typography.titleMedium,
                        color = SlateDark
                    )
                    Text(
                        text = "Augmente légèrement si le bruit de la pièce déclenche des notes par erreur.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateMuted
                    )
                    Slider(
                        value = settings.micSensitivityRms,
                        onValueChange = onSensitivityChange,
                        valueRange = 0.006f..0.060f
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Très sensible (calme)", style = MaterialTheme.typography.bodyMedium, color = SlateMuted)
                        Text("Peu sensible (bruyant)", style = MaterialTheme.typography.bodyMedium, color = SlateMuted)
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
