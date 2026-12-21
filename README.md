# Piano de Noël (Android)

Application Android native (**Kotlin + Jetpack Compose**, 100 % hors ligne) sur le thème de **Noël** pour apprendre la lecture de notes au piano sur double portée (clé de sol + clé de fa) avec détection temps réel par microphone.

## 3 niveaux de difficulté

1. **Niveau 1 • Fa3 à Sol4** : touches blanches (`Fa3` → `Do4` en **clé de fa** + `Do4` → `Sol4` en **clé de sol**)
2. **Niveau 2 • Fa3 à Sol4 (♯ / ♭)** : `Fa3` → `Sol4` avec touches noires (**dièses `♯` et bémols `♭`**)
3. **Niveau 3 • Do3 à Do5 (♯ / ♭)** : **2 octaves complètes** (`Do3` → `Do4` en clé de fa + `Do4` → `Do5` en clé de sol) avec touches noires (`♯` et `♭`)

## Notation & modes de jeu

- **Systèmes de notation** (réglables dans ⚙️ *Configuration*) : **Français** (`Do, Ré, Mi, Fa, Sol, La, Si`) ou **Allemand + animaux** (`C = Clown 🤡`, `D = Dino 🦕`, `E = Elefant 🐘`, `F = Frosch 🐸`, `G = Giraffe 🦒`, `A = Affe 🐵`, `H = Hund 🐶`), avec affichage optionnel du nom de la note sous les portées.
- **3 modes** : *Entraînement libre*, *Défi 60 secondes* et *Sprint 15 notes*, plus un écran de **calibration micro**.

## Scène de Noël en 24 étapes

- Chaque bonne note d'affilée fait avancer la scène de Noël (`+1` jusqu'à **24** : boules du sapin `1–11`, grande étoile `12`, 4 cadeaux `13–16`, bonhomme de neige `17`, grand traîneau `18`, 4 rennes dont Rudolphe `19–22`, lutin dans le traîneau `23`, Père Noël aux rênes `24`).
- Une fausse note remet la scène en cours à `0`, tout en conservant le record personnel.
- **Rangs de Lutin** : *Petit Flocon* → *Lutin Apprenti* → *Décorateur du Sapin* → *Ami des Rennes* → *Virtuose du Père Noël*.

## Télécharger & installer sur Android

- **Téléchargement (dernière version GitHub Releases)** : https://github.com/poupipi/piano_notes/releases/latest
- Ou compiler localement :
  ```bash
  ./gradlew testDebugUnitTest assembleDebug --no-daemon
  ```
  (sous Windows : `.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon`)
