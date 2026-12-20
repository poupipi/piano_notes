# Piano de Noël (Android)

Application Android native (**Kotlin + Jetpack Compose**) ludique sur le thème de **Noël** pour apprendre la lecture de notes au piano avec détection temps réel par microphone.

## 3 niveaux de difficulté

1. **Niveau 1 • Fa3 à Sol4** : touches blanches (`Fa3` → `Do4` en **clé de fa** + `Do4` → `Sol4` en **clé de sol**)
2. **Niveau 2 • Fa3 à Sol4 (♯ / ♭)** : `Fa3` → `Sol4` avec touches noires (**dièses `♯` et bémols `♭`**)
3. **Niveau 3 • Do3 à Do5 (♯ / ♭)** : **2 octaves complètes** (`Do3` → `Do4` en clé de fa + `Do4` → `Do5` en clé de sol) avec touches noires (`♯` et `♭`)

## Système de récompenses de Noël

- Chaque bonne note et chaque défi rapporte des **Étoiles de Noël ⭐** (avec bonus sur les séries de 5 et les niveaux avancés).
- **Mon Sapin de Noël 🎄** : 12 décorations festives à débloquer (*Boule Rubis*, *Sucre d'Orge*, *Clochette d'Or*, *Flocon Magique*, *Petit Renne*, *Traîneau Magique*, *Grande Étoile du Sapin*…) qui apparaissent directement sur le sapin interactif.
- **Rangs de Lutin** : *Petit Flocon* → *Lutin Apprenti* → *Lutin Mélodiste* → *Chef d'Orchestre de Noël* → *Virtuose du Père Noël*.

## Télécharger & installer sur Android

- **Téléchargement direct (dernière version GitHub Actions)** : https://github.com/poupipi/piano_notes/releases/download/latest/PianoNotes-debug.apk
- Ou compiler localement :
  ```powershell
  .\gradlew.bat testDebugUnitTest assembleDebug
  ```
