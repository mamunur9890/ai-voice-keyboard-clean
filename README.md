# AI Voice Keyboard

An Android Input Method (IME) built with Kotlin, XML, Android SpeechRecognizer (`bn-BD`), and Gemini (`gemini-2.5-flash`) for voice typing in Bangla with optional AI cleanup and English translation.

## Features

- **NORMAL mode**: Commits raw Bangla voice transcription directly into the focused input field.
- **REFINE mode**: Removes spoken fillers, fixes phrasing, and adds clean Bangla punctuation via Gemini.
- **TRANSLATE mode**: Translates spoken Bangla directly into natural English via Gemini.
- **Device-local API key**: Stores your own Gemini API key inside `SharedPreferences` (`AIKeyboardPrefs`, key `GEMINI_API_KEY`).
- **Safe fallback**: Returns the original recognized text whenever the API key is blank or a network/API error occurs.

## Setup on Android

1. Install the built `app-debug.apk` (from GitHub Actions Artifacts or Android Studio).
2. Open **AI Voice Keyboard**.
3. Paste your Gemini API key and tap **Save Key**.
4. Tap **Grant Microphone Permission** and allow `RECORD_AUDIO`.
5. Tap **Open Input Method Settings** and enable **AI Voice Keyboard**.
6. Switch your active keyboard to **AI Voice Keyboard**, select **NORMAL**, **REFINE**, or **TRANSLATE**, and tap the mic button to dictate.

## Building with GitHub Actions

Push all files from this directory directly to the root of your GitHub repository (no nested duplicate folders). The workflow at `.github/workflows/build-apk.yml` will:

1. Generate Gradle wrapper `8.7` automatically if `gradlew` is missing.
2. Run `./gradlew assembleDebug`.
3. Upload `app/build/outputs/apk/debug/app-debug.apk` as a downloadable artifact named `ai-voice-keyboard-debug-apk`.
