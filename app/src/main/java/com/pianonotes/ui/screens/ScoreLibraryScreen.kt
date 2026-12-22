package com.pianonotes.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pianonotes.game.ScoreLibraryUiState
import com.pianonotes.model.ScoreLibraryEntry
import com.pianonotes.ui.components.SnowfallOverlay
import com.pianonotes.ui.theme.CardSurface
import com.pianonotes.ui.theme.ChristmasRed
import com.pianonotes.ui.theme.ChristmasRedSoft
import com.pianonotes.ui.theme.FestiveGoldSoft
import com.pianonotes.ui.theme.PineGreen
import com.pianonotes.ui.theme.PineGreenSoft
import com.pianonotes.ui.theme.SlateDark
import com.pianonotes.ui.theme.SlateMuted
import com.pianonotes.ui.theme.SnowyBackground
import com.pianonotes.ui.theme.WarmAmber
import com.pianonotes.ui.theme.WarmAmberSoft

@Composable
fun ScoreLibraryScreen(
    state: ScoreLibraryUiState,
    onBack: () -> Unit,
    onImportUri: (Uri) -> Unit,
    onOpenScore: (String) -> Unit,
    onDeleteImported: (String) -> Unit,
    onDismissMessages: () -> Unit
) {
    // Use */* so Amazon Fire / Android file pickers always allow selecting .musicxml, .xml, and .mxl
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportUri(uri)
        }
    }

    val builtInEntries = state.entries.filter { it.isBuiltIn }
    val importedEntries = state.entries.filter { !it.isBuiltIn }

    Scaffold(containerColor = SnowyBackground) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            SnowfallOverlay(flakeColor = Color(0xFF93C5FD), flakeCount = 16)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                // Header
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
                    Spacer(modifier = Modifier.width(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "🎼 Mes partitions",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = SlateDark
                        )
                        Text(
                            text = "Joue note par note sans stress de rythme",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Import MusicXML CTA
                Button(
                    onClick = { filePicker.launch(arrayOf("*/*")) },
                    enabled = !state.isImporting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PineGreen,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    if (state.isImporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.5.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Importation en cours…", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.FileUpload,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Importer une partition MusicXML (.musicxml / .mxl)",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
                        )
                    }
                }

                // Import feedback banners
                if (state.importError != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = WarmAmberSoft,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "⚠️ ${state.importError}",
                                color = WarmAmber,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onDismissMessages, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Fermer", tint = WarmAmber, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                if (state.importNotice != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = PineGreenSoft,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "✓ ${state.importNotice}",
                                color = PineGreen,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onDismissMessages, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Fermer", tint = PineGreen, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Built-in starter scores
                Text(
                    text = "🎄 Partitions intégrées (prêtes à jouer)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = SlateDark
                )
                Spacer(modifier = Modifier.height(8.dp))

                builtInEntries.forEach { entry ->
                    ScoreEntryCard(
                        entry = entry,
                        onOpen = { onOpenScore(entry.id) },
                        onDelete = null
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Imported user scores
                Text(
                    text = "📂 Mes partitions importées",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = SlateDark
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (importedEntries.isEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = CardSurface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Aucune partition importée pour l'instant",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = SlateDark
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Exporte un morceau simple depuis MuseScore ou Flat.io au format MusicXML (.musicxml, .xml ou .mxl), copie-le sur ta tablette puis clique sur le bouton vert ci-dessus.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SlateMuted
                            )
                        }
                    }
                } else {
                    importedEntries.forEach { entry ->
                        ScoreEntryCard(
                            entry = entry,
                            onOpen = { onOpenScore(entry.id) },
                            onDelete = { onDeleteImported(entry.id) }
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun ScoreEntryCard(
    entry: ScoreLibraryEntry,
    onOpen: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (entry.isBuiltIn) ChristmasRedSoft else FestiveGoldSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (entry.isBuiltIn) Icons.Rounded.MusicNote else Icons.Rounded.LibraryMusic,
                    contentDescription = null,
                    tint = if (entry.isBuiltIn) ChristmasRed else Color(0xFFB45309),
                    modifier = Modifier.size(26.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = SlateDark
                )
                Text(
                    text = entry.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateMuted
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        color = PineGreenSoft,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "${entry.measureCount} mesures",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = PineGreen,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        color = Color(0xFFDBEAFE),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = if (entry.hasTwoHands) "👐 2 mains" else "1 main",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1D4ED8),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (onDelete != null) {
                IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Supprimer",
                        tint = SlateMuted
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(PineGreenSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Jouer",
                    tint = PineGreen,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}
