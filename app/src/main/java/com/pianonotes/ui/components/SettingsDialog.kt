package com.pianonotes.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.pm.PackageInfoCompat
import com.pianonotes.R
import com.pianonotes.data.UserSettings
import com.pianonotes.model.NoteNotationHelper
import com.pianonotes.model.NoteNotationSystem
import com.pianonotes.ui.theme.CardSurface
import com.pianonotes.ui.theme.ChristmasRed
import com.pianonotes.ui.theme.ChristmasRedSoft
import com.pianonotes.ui.theme.PineGreen
import com.pianonotes.ui.theme.PineGreenSoft
import com.pianonotes.ui.theme.SlateDark
import com.pianonotes.ui.theme.SlateMuted

/**
 * Compact configuration dialog allowing parents/children to choose between:
 * - French notation (Do, Ré, Mi, Fa, Sol, La, Si)
 * - German notation (C, D, E, F, G, A, H) with adorable animal figurines!
 * Plus toggle displaying the note name under the staff, haptic feedback, and installed app version.
 */
@Composable
fun SettingsDialog(
    settings: UserSettings,
    onSelectNotation: (NoteNotationSystem) -> Unit,
    onToggleShowNoteName: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val installedVersion = rememberInstalledVersionLabel()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "⚙️ Configuration",
                style = MaterialTheme.typography.titleLarge,
                color = SlateDark
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Nom des notes",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = SlateDark
                )

                NotationOptionCard(
                    title = "🇫🇷 Système français",
                    subtitle = "Do, Ré, Mi, Fa, Sol, La, Si",
                    selected = settings.notationSystem == NoteNotationSystem.FRENCH,
                    onClick = { onSelectNotation(NoteNotationSystem.FRENCH) }
                )

                NotationOptionCard(
                    title = "🇩🇪 Système allemand + animaux",
                    subtitle = "C, D, E, F, G, A, H avec figurines",
                    selected = settings.notationSystem == NoteNotationSystem.GERMAN,
                    onClick = { onSelectNotation(NoteNotationSystem.GERMAN) }
                )

                if (settings.notationSystem == NoteNotationSystem.GERMAN) {
                    Surface(
                        color = PineGreenSoft,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val legend = NoteNotationHelper.germanMascotsByFrenchBase.values.joinToString("  •  ") {
                            "${it.emoji} ${it.letter}=${it.animalName}"
                        }
                        Text(
                            text = legend,
                            style = MaterialTheme.typography.bodyMedium,
                            color = PineGreen,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Nom sous les portées",
                            style = MaterialTheme.typography.titleMedium,
                            color = SlateDark
                        )
                        Text(
                            text = "Afficher la note à jouer sous la portée",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = settings.showNoteNameUnderStaff,
                        onCheckedChange = onToggleShowNoteName
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Vibrations",
                            style = MaterialTheme.typography.titleMedium,
                            color = SlateDark
                        )
                        Text(
                            text = "Petit retour silencieux par note",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = settings.hapticFeedbackEnabled,
                        onCheckedChange = onToggleHaptics
                    )
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))

                Text(
                    text = "Piano de Noël • $installedVersion",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Fermer", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun rememberInstalledVersionLabel(): String {
    val context = LocalContext.current
    return remember(context) {
        val pkgInfo = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }.getOrNull()
        val commit = runCatching { context.getString(R.string.build_commit) }.getOrDefault("")
        formatInstalledVersion(
            versionName = pkgInfo?.versionName,
            versionCode = pkgInfo?.let { PackageInfoCompat.getLongVersionCode(it) },
            buildCommit = commit
        )
    }
}

internal fun formatInstalledVersion(
    versionName: String?,
    versionCode: Long?,
    buildCommit: String = ""
): String {
    val base = buildString {
        append("Version ")
        append(versionName?.takeIf { it.isNotBlank() } ?: "?")
        if (versionCode != null && versionCode > 0L) {
            append(" (")
            append(versionCode)
            append(")")
        }
    }
    val cleanCommit = buildCommit.trim()
    return if (cleanCommit.isNotEmpty()) "$base • $cleanCommit" else base
}

@Composable
private fun NotationOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) ChristmasRed else Color(0xFFE2E8F0),
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick),
        color = if (selected) ChristmasRedSoft else CardSurface,
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) ChristmasRed else SlateDark
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = SlateMuted
            )
        }
    }
}
