# Divoc — dictée vocale hors-ligne pour Android

Application Android minimale de dictée vocale **100 % embarquée** : la reconnaissance
tourne sur le téléphone avec [whisper.cpp](https://github.com/ggml-org/whisper.cpp)
(modèle Whisper `small-q5_1`, français). Aucun audio n'est envoyé sur un serveur.

## Fonctionnement

1. Appui sur **🎤 Dicter** → enregistrement micro (16 kHz mono).
2. Appui sur **⏹ Arrêter** → transcription locale par whisper.cpp.
3. Le texte apparaît dans une zone **modifiable** (correction avant envoi).
4. **📋 Copier le texte** → presse-papiers, prêt à coller dans WhatsApp, SMS, etc.

Au premier lancement, le modèle (`ggml-small-q5_1.bin`, ~190 Mo) est téléchargé
depuis Hugging Face, puis chargé en mémoire. Les lancements suivants sont immédiats.

## Installation sur le téléphone

1. Récupérer `app-debug.apk` sur la [dernière release](../../releases/latest)
   (générée automatiquement à chaque push sur `main`).
2. Autoriser l'installation depuis des « sources inconnues » quand Android le demande.
3. **Désinstaller la version précédente** avant chaque mise à jour : l'APK debug est
   signée avec une clé éphémère propre à chaque build CI.

## Structure

```
app/src/main/java/fr/prosperototo/divoc/
├── MainActivity.kt       # écran unique, enregistrement micro, machine à états
├── ModelDownloader.kt    # téléchargement du modèle au premier lancement
└── WhisperNative.kt      # déclarations JNI
app/src/main/cpp/
├── CMakeLists.txt        # build whisper.cpp + library JNI
├── whisper_jni.cpp       # pont C++ (init / transcription / libération)
└── whispercpp/           # submodule whisper.cpp épinglé à v1.9.6
.github/workflows/build-apk.yml  # compilation CI + publication de l'APK
```

## Build local (optionnel)

Prérequis : JDK 17, SDK Android 35, NDK `27.1.12297006`, CMake `3.22.1`, Gradle 8.9.

```bash
git clone --recurse-submodules https://github.com/prosperototo/divoc.git
cd divoc
gradle assembleDebug
```

## Personnalisation

- **Changer de modèle** (précision / taille / vitesse) : modifier `MODEL_NAME` et
  `MODEL_URL` dans `ModelDownloader.kt` (ex. `ggml-medium-q5_1.bin` pour plus de
  précision, ~600 Mo, transcription plus lente).
- **Langue** : modifier `params.language` dans `whisper_jni.cpp`.

## Pistes d'amélioration

- Signature release stable (keystore stocké en secrets GitHub) pour des mises à
  jour sans désinstallation.
- Bouton « Partager » direct vers une autre application.
- Choix du modèle dans l'interface.
- Mode dictée continue (reconnaissance au fil de la parole).
