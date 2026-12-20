# Piano Notes (Android)

Application Android native (**Kotlin + Jetpack Compose**) pour apprendre la lecture de notes en **clé de sol** (`Do4` du milieu au `Do5` du 3ᵉ interligne) en jouant sur un vrai piano (acoustique ou numérique) grâce à la détection en temps réel par microphone.

## Fonctionnalités

- **Plage de notes** : les 8 notes naturelles `Do, Ré, Mi, Fa, Sol, La, Si, Do` (`Do4` → `Do5`), affichées en clé de sol avec ligne supplémentaire pour le Do du milieu et hampes conformes au solfège.
- **Détection piano temps réel** : algorithme **YIN** (Kotlin pur, 100 % hors-ligne) avec interpolation parabolique, filtrage anti-bruit, anti-rebond et gestion de la résonance (sustain) du piano.
- **Modes de jeu** :
  - **Entraînement libre** : sans chrono, avec bouton *Indice* discret si besoin.
  - **Défi 60 secondes** : maximum de points en 1 minute.
  - **Sprint 15 notes** : jouer 15 notes le plus rapidement possible.
- **Score & motivation** : points de base + bonus de rapidité + multiplicateur de séries (combos) + étoiles (1 à 3) + sauvegarde locale des records.
- **Écran Test micro & réglages** : VU-mètre en direct, affichage de la note entendue + portée en direct, réglage du seuil anti-bruit et activation/désactivation des vibrations.

## Installer l'application sur un smartphone Android

Après compilation, le fichier APK se trouve dans :
`app/build/outputs/apk/debug/app-debug.apk`

### Option 1 : Copie directe du fichier `.apk`
1. Copie `app-debug.apk` sur ton smartphone Android (via câble USB, Google Drive, email ou partage local).
2. Ouvre le fichier depuis l'application **Fichiers** du smartphone.
3. Autorise l'installation depuis cette source si Android le demande, puis appuie sur **Installer**.

### Option 2 : Installation via câble USB (`adb`)
1. Active le **Débogage USB** dans les Options pour les développeurs du smartphone.
2. Branche le téléphone au PC puis lance :
   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk
   ```

## Compiler et tester depuis ce PC

```powershell
# Lancer les tests unitaires (détection YIN, stabilisateur sustain, scoring, générateur)
.\gradlew.bat testDebugUnitTest

# Générer l'APK debug
.\gradlew.bat assembleDebug
```

## Premier test devant le piano

1. Ouvre **Piano Notes** et appuie sur **Tester le micro & accorder le piano** (autorise l'accès au microphone).
2. Pose le smartphone sur le pupitre du piano.
3. Joue les 8 touches du `Do4` (Do du milieu) au `Do5` : chaque note doit s'afficher en vert sur la portée.
4. Si le bruit ambiant déclenche des détections parasites, augmente légèrement le curseur **Seuil anti-bruit**.
