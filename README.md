# Piano de Noël (Android)

Application Android native (**Kotlin + Jetpack Compose**) ludique sur le thème de **Noël** pour apprendre la lecture de notes au piano avec détection temps réel par microphone.

## 4 niveaux de difficulté

1. **Niveau 1 • Clé de sol** : `Do4` → `Do5` (touches blanches)
2. **Niveau 2 • 2 octaves** : `Do3` → `Do4` en **clé de fa** + `Do4` → `Do5` en **clé de sol** (touches blanches)
3. **Niveau 3 • Touches noires** : `Do4` → `Do5` en clé de sol avec mélange de **dièses (`♯`) et bémols (`♭`)**
4. **Niveau 4 • Grand défi Noël** : **2 octaves** (`Do3` → `Do5`, clé de fa + clé de sol) avec touches noires (`♯` et `♭`)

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
