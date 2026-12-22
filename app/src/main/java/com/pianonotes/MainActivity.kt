package com.pianonotes

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pianonotes.game.AppScreen
import com.pianonotes.game.PianoNotesViewModel
import com.pianonotes.model.DifficultyLevel
import com.pianonotes.model.GameMode
import com.pianonotes.ui.components.SettingsDialog
import com.pianonotes.ui.screens.CalibrationScreen
import com.pianonotes.ui.screens.GameScreen
import com.pianonotes.ui.screens.HomeScreen
import com.pianonotes.ui.screens.ResultScreen
import com.pianonotes.ui.screens.ScoreLibraryScreen
import com.pianonotes.ui.screens.ScorePlayScreen
import com.pianonotes.ui.screens.TreeScreen
import com.pianonotes.ui.theme.PianoNotesTheme

private sealed interface IncomingScoreImport {
    data class FromUri(val uri: Uri) : IncomingScoreImport
    data class FromLink(val link: String) : IncomingScoreImport
}

class MainActivity : ComponentActivity() {

    private var pendingIncomingImport by mutableStateOf<IncomingScoreImport?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)
        setContent {
            PianoNotesTheme {
                PianoNotesApp(
                    incomingImport = pendingIncomingImport,
                    onConsumeIncomingImport = { pendingIncomingImport = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    @Suppress("DEPRECATION")
    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                intent.data?.let { uri ->
                    pendingIncomingImport = IncomingScoreImport.FromUri(uri)
                }
            }

            Intent.ACTION_SEND -> {
                val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (streamUri != null) {
                    pendingIncomingImport = IncomingScoreImport.FromUri(streamUri)
                } else {
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                    if (!sharedText.isNullOrBlank()) {
                        pendingIncomingImport = IncomingScoreImport.FromLink(sharedText)
                    }
                }
            }
        }
    }
}

private sealed interface PendingMicAction {
    data class StartMode(val mode: GameMode, val difficulty: DifficultyLevel) : PendingMicAction
    data class StartScore(val scoreId: String) : PendingMicAction
    data object OpenCalibration : PendingMicAction
}

@Composable
private fun PianoNotesApp(
    incomingImport: IncomingScoreImport?,
    onConsumeIncomingImport: () -> Unit,
    viewModel: PianoNotesViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val screen by viewModel.screen.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val gameState by viewModel.gameState.collectAsStateWithLifecycle()
    val calibrationState by viewModel.calibrationState.collectAsStateWithLifecycle()
    val scoreLibraryState by viewModel.scoreLibraryState.collectAsStateWithLifecycle()
    val scorePlayState by viewModel.scorePlayState.collectAsStateWithLifecycle()

    var pendingAction by remember { mutableStateOf<PendingMicAction?>(null) }
    var showPermissionDeniedDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    // Automatically open ScoreLibrary and import when user shares a Drive link or MusicXML file into the app
    LaunchedEffect(incomingImport) {
        when (incomingImport) {
            is IncomingScoreImport.FromUri -> {
                viewModel.openScoreLibrary()
                viewModel.importMusicXml(incomingImport.uri)
                onConsumeIncomingImport()
            }

            is IncomingScoreImport.FromLink -> {
                viewModel.openScoreLibrary()
                viewModel.importMusicXmlFromGoogleDrive(incomingImport.link)
                onConsumeIncomingImport()
            }

            null -> Unit
        }
    }

    // Pause audio capture automatically when the app goes to background (NOT on screen rotation!)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                val isConfigChange = (context as? android.app.Activity)?.isChangingConfigurations == true
                if (!isConfigChange) {
                    when (viewModel.screen.value) {
                        is AppScreen.Game,
                        is AppScreen.Calibration -> viewModel.returnHome()
                        is AppScreen.ScorePlay -> viewModel.returnToScoreLibrary()
                        else -> Unit
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Play short haptic feedback on detected hits
    LaunchedEffect(viewModel) {
        viewModel.hapticEvents.collect { isSuccess ->
            triggerHaptic(context, isSuccess)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingAction
        pendingAction = null
        if (granted && action != null) {
            when (action) {
                is PendingMicAction.StartMode -> viewModel.startGame(action.mode, action.difficulty)
                is PendingMicAction.StartScore -> viewModel.startScorePiece(action.scoreId)
                PendingMicAction.OpenCalibration -> viewModel.openCalibration()
            }
        } else if (!granted) {
            showPermissionDeniedDialog = true
        }
    }

    fun runWithMicPermission(action: PendingMicAction) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            when (action) {
                is PendingMicAction.StartMode -> viewModel.startGame(action.mode, action.difficulty)
                is PendingMicAction.StartScore -> viewModel.startScorePiece(action.scoreId)
                PendingMicAction.OpenCalibration -> viewModel.openCalibration()
            }
        } else {
            pendingAction = action
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    BackHandler(enabled = screen !is AppScreen.Home) {
        if (screen is AppScreen.ScorePlay) {
            viewModel.returnToScoreLibrary()
        } else {
            viewModel.returnHome()
        }
    }

    when (val current = screen) {
        AppScreen.Home -> HomeScreen(
            settings = settings,
            onSelectDifficulty = viewModel::selectDifficulty,
            onSelectMode = { mode ->
                runWithMicPermission(PendingMicAction.StartMode(mode, settings.selectedDifficulty))
            },
            onOpenScoreLibrary = viewModel::openScoreLibrary,
            onOpenChristmasTree = viewModel::openChristmasTree,
            onOpenCalibration = { runWithMicPermission(PendingMicAction.OpenCalibration) },
            onOpenSettings = { showSettingsDialog = true }
        )

        AppScreen.Game -> GameScreen(
            state = gameState,
            settings = settings,
            onBack = viewModel::returnHome,
            onOpenSettings = { showSettingsDialog = true },
            onFinishPractice = viewModel::finishCurrentGame,
            onRequestHint = viewModel::revealHintForCurrentNote
        )

        is AppScreen.Result -> ResultScreen(
            summary = current.summary,
            onPlayAgain = {
                runWithMicPermission(
                    PendingMicAction.StartMode(current.summary.mode, current.summary.difficulty)
                )
            },
            onOpenChristmasTree = viewModel::openChristmasTree,
            onReturnHome = viewModel::returnHome
        )

        AppScreen.Calibration -> CalibrationScreen(
            state = calibrationState,
            settings = settings,
            onBack = viewModel::returnHome,
            onSensitivityChange = viewModel::updateMicSensitivity,
            onToggleHaptics = viewModel::toggleHapticFeedback
        )

        AppScreen.Tree -> TreeScreen(
            settings = settings,
            onResetTree = viewModel::resetTreeManually,
            onBack = viewModel::returnHome
        )

        AppScreen.ScoreLibrary -> ScoreLibraryScreen(
            state = scoreLibraryState,
            onBack = viewModel::returnHome,
            onImportUri = viewModel::importMusicXml,
            onImportGoogleDriveLink = viewModel::importMusicXmlFromGoogleDrive,
            onOpenScore = { scoreId ->
                runWithMicPermission(PendingMicAction.StartScore(scoreId))
            },
            onDeleteImported = viewModel::deleteImportedScore,
            onDismissMessages = viewModel::dismissScoreLibraryMessages
        )

        AppScreen.ScorePlay -> ScorePlayScreen(
            state = scorePlayState,
            micLevelFlow = viewModel.scoreMicLevel,
            settings = settings,
            onBack = viewModel::returnToScoreLibrary,
            onOpenSettings = { showSettingsDialog = true },
            onRestart = viewModel::restartCurrentScore,
            onMeasuresPerPageChange = viewModel::setScoreMeasuresPerPage,
            onPlayModeChange = viewModel::setScorePlayMode,
            onJumpPage = viewModel::jumpToScorePage
        )
    }

    if (showSettingsDialog) {
        SettingsDialog(
            settings = settings,
            onSelectNotation = viewModel::setNotationSystem,
            onToggleShowNoteName = viewModel::setShowNoteNameUnderStaff,
            onToggleHaptics = viewModel::toggleHapticFeedback,
            onDismiss = { showSettingsDialog = false }
        )
    }

    if (showPermissionDeniedDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionDeniedDialog = false },
            title = { Text("Accès au microphone requis") },
            text = {
                Text(
                    "Piano de Noël a besoin du microphone pour entendre les notes jouées sur le piano. " +
                        "Aucun audio n'est enregistré ni envoyé sur Internet."
                )
            },
            confirmButton = {
                TextButton(onClick = { showPermissionDeniedDialog = false }) {
                    Text("Compris")
                }
            }
        )
    }
}

@Suppress("DEPRECATION")
private fun triggerHaptic(context: Context, isSuccess: Boolean) {
    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator
    } else {
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    } ?: return

    if (!vibrator.hasVibrator()) return
    val durationMs = if (isSuccess) 35L else 18L
    val amplitude = if (isSuccess) 140 else 70
    vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
}
