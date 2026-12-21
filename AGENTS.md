# AGENTS.md — Piano de Noël (`poupipi/piano_notes`)

## Project Overview
Native Android application (**Kotlin + Jetpack Compose**, `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`, `jvmTarget = 17` — CI uses JDK 17, also builds on JDK 21) designed to teach a child piano sight-reading using real-time smartphone microphone pitch detection (100% offline).

The user primarily communicates in **French**.

## Repository Structure
- `app/build.gradle.kts` — Android app config (`versionCode`, `versionName`, Compose BOM, DataStore).
- `app/src/main/java/com/pianonotes/`
  - `MainActivity.kt` — Activity entry point, `RECORD_AUDIO` permission handling, haptics, `SettingsDialog` host.
  - `model/`
    - `MusicalNote.kt` — `StaffNote`, `NoteCatalog`, `DifficultyLevel` (3 levels), `Clef`, `Accidental`, `NoteNotationSystem` (French & German + animal mascots), `DetectedNote`.
    - `GameMode.kt` — `GameMode` (`FREE_PRACTICE`, `TIMED_60S`, `SPRINT_15_NOTES`), `ScoreCalculator`, `SessionSummary`.
    - `ChristmasRewards.kt` — 24-stage streak-based Christmas scene reward metadata (`ChristmasOrnament`) and `ElfRank`.
  - `audio/`
    - `MicrophoneEngine.kt` — Real-time `AudioRecord` (`44.1 kHz` mono PCM 16-bit, `UNPROCESSED` preferred), 4096-sample ring buffer with 512-sample hop (~11.6 ms).
    - `YinPitchDetector.kt` — Pure-Kotlin YIN monophonic pitch detector on the latest 2048 samples.
    - `PolyphonicTargetDetector.kt` — Goertzel harmonic detector (4096 samples, Hann window) enabling true **legato overlap** (detecting the new target note even while the previous key is still held) with strict octave/harmonic rejection.
    - `NoteStabilizer.kt` — Adaptive ambient noise floor, asymmetric strictness (fast on target, strict before punishing wrong notes), pitch-jitter rejection (blocks human speech), and held previous-key / overtone suppression.
  - `game/`
    - `NoteGenerator.kt` — Shuffled-bag note generator avoiding consecutive identical MIDI pitches (including enharmonics).
    - `GameViewModel.kt` — `PianoNotesViewModel` MVVM state holder for Home, Game, Result, Calibration, and Tree screens.
  - `data/PreferencesStore.kt` — DataStore persistence (difficulty, notation system, note-caption toggle, mic sensitivity threshold, haptics, current/best tree stages, per-mode/per-level high scores).
  - `ui/`
    - `theme/Theme.kt` — Christmas palette (ChristmasRed, PineGreen, FestiveGold, WinterNight, SnowyBackground).
    - `components/MusicStaff.kt` — `MusicStaff` vector **Piano Grand Staff** (Treble + Bass clefs always drawn together with piano brace, upper/lower Middle C ledger lines, sharp `♯` and flat `♭` vectors, hit sparkles).
    - `components/ChristmasDecor.kt` — `ChristmasTreeGraphic` unified 24-stage **vector Canvas** Christmas storybook scene + `SnowfallOverlay`.
    - `components/SettingsDialog.kt` — Configuration modal (French vs. German notation + animal legend, show note name under staves toggle, haptics).
    - `screens/` — `HomeScreen.kt`, `GameScreen.kt`, `ResultScreen.kt`, `CalibrationScreen.kt`, `TreeScreen.kt`.
- `app/src/test/java/com/pianonotes/` — Pure JVM JUnit 4 unit tests (`YinPitchDetectorTest`, `PolyphonicTargetDetectorTest`, `NoteStabilizerTest`, `GameLogicTest`).
- `.agents/environment.json` — Cloud environment setup (Android SDK 35 check, Gradle wrapper & dependency warm-up).
- `.github/workflows/build-apk.yml` — CI workflow running unit tests, building Debug APK, and publishing GitHub Releases.

## Product & Design Invariants (Do Not Regress)
1. **Grand Staff & Clef Rules**:
   - Always render BOTH staves together (Treble on top, Bass on bottom, connected by a brace).
   - Notes `< C4` (MIDI `< 60`) are strictly in **Bass Clef**; notes `> C4` (MIDI `> 60`) are strictly in **Treble Clef**; **Middle C (`C4`, MIDI 60)** appears in **both clefs**.
2. **3 Difficulty Levels**:
   - **Level 1**: `F3`–`G4` natural notes (`Fa3–Do4` Bass + `Do4–Sol4` Treble).
   - **Level 2**: `F3`–`G4` with black keys mixing `♯` and `♭`.
   - **Level 3**: `C3`–`C5` (2 full octaves) with black keys mixing `♯` and `♭`.
3. **Note Name Display & Notation Systems**:
   - Show the target note name right under the staves by default (toggleable in ⚙️ Settings).
   - **French**: `Do, Ré, Mi, Fa, Sol, La, Si`.
   - **German**: `C, D, E, F, G, A, H` with mascots: `C = Clown 🤡`, `D = Dino 🦕`, `E = Elefant 🐘`, `F = Frosch 🐸`, `G = Giraffe 🦒`, `A = Affe 🐵`, `H = Hund 🐶` (`H♭ (B)` for B-flat).
4. **24-Stage Cohesive Vector Christmas Scene**:
   - Drawn as one unified vector Canvas scene (`ChristmasTreeGraphic`, keyed solely off `ornaments.size` `0..24`; `ChristmasRewards.ornaments` supplies UI titles/descriptions/emojis while its `treeXFraction`/`treeYFraction`/`zone` fields are not read by the Canvas):
     - `1..11`: glossy tree baubles; `12`: 5-pointed golden star on top.
     - `13..16`: 4 ribbon-wrapped gifts piled at the foot of the tree; `17`: vector snowman beside the tree.
     - `18`: big red & gold curved sleigh with runners and gift sack in the sky.
     - `19..22`: 4 galloping reindeer hitched directly in front of the sleigh by golden reins (ending with glowing-nose Rudolphe).
     - `23`: Christmas elf seated **inside** the sleigh.
     - `24`: Santa Claus seated **inside** the front of the sleigh holding the golden reins.
   - Each consecutive correct note advances `+1` (up to 24); **any wrong note resets the current scene to `0`** (while preserving `bestTreeDecorations`).
5. **Audio DSP Safeguards**:
   - Preserve legato overlap detection (`PolyphonicTargetDetector`) AND strict rejection of octave-up (`Fa3` vs `Fa4`), octave-down (`Fa4` vs `Fa3`), and 12th harmonics (`Do3` vs `Sol4`).
   - Preserve adaptive ambient noise floor, vocal pitch-jitter rejection, and asymmetric wrong-note strictness so room noise or held previous keys never cause unfair resets.
6. **UI Copy, Persistence & Testing Conventions**:
   - All user-facing copy (labels, buttons, feedback, ranks, dialogs) is written directly in **French** in Kotlin/Compose (`res/values/strings.xml` only defines `app_name`); keep code identifiers and comments in English.
   - Do not rename existing DataStore keys in `PreferencesStore.kt` (e.g., `mic_rms_threshold_v2`, `best_tree_decorations`, `best_<MODE>_<DIFFICULTY>`) so upgrades preserve user progress.
   - Only JVM unit tests exist (`app/src/test`; no `androidTest` instrumented UI tests), so always run both `testDebugUnitTest` and `assembleDebug` after UI or logic changes.

## Build, Test & Release Commands
```bash
# Run all unit tests (JVM, no Android emulator required)
./gradlew testDebugUnitTest --no-daemon

# Build debug APK
./gradlew assembleDebug --no-daemon
```

### Releasing a New Version on GitHub
1. Increment `versionCode` and `versionName` (e.g., `"0.3.2"`) in `app/build.gradle.kts`.
2. Commit changes to `main`, create an annotated tag matching `versionName` (`git tag -a 0.3.2 -m "Version 0.3.2 ..."`), and push both together (`git push origin main 0.3.2`).
3. `.github/workflows/build-apk.yml` triggers only on `push` to `main` (not on standalone tag pushes): it fetches tags, detects the exact tag on `HEAD`, runs unit tests, builds the APK, and publishes `PianoNotes-<tag>.apk` on the GitHub Release page (`make_latest: true`). Pushing an untagged commit to `main` without `[skip ci]` publishes a `build-<run_number>` release as `latest`.
4. For docs-only commits where you do not want to overwrite the latest GitHub Release, include `[skip ci]` in the commit message.
