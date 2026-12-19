# VoiceReminder (100% Offline Android App)

A native Android (**Kotlin + Jetpack Compose**) offline voice reminder application built for stability, exact alarm reliability, sentence repair, and off-screen recording.

## Architecture Chosen for Maximum Stability

- **UI:** Jetpack Compose + Material 3 (strict 8dp grid, aligned icons, Overdue / Today / Upcoming / Completed sections, swipe-to-delete with Undo).
- **Offline Speech + VAD:** `sherpa-onnx` (`OfflineRecognizer` with Whisper quantized ONNX + `VoiceActivityDetector` with Silero VAD).
- **Offline Sentence Repair & Time Parser:**
  - `SentenceCorrector.kt`: Repairs common speech-to-text dropouts (`"remind to"` → `"remind me to"`), split words (`"two morrow"` → `"tomorrow"`), spoken numbers/clocks (`"seven thirty p m"` → `"7:30 PM"`), stuttered words, and user-defined personal vocabulary rules.
  - `ReminderCommandParser.kt`: Extracts `ADD` or `REMOVE` commands, exact date/time, recurrence (`Once`, `Daily`, `Weekly`), and a clean task title.
- **Storage & Exact Alarms:** Room SQLite database + `AlarmManager.setAlarmClock()` + `BOOT_COMPLETED` reboot recovery + notification **Done / Snooze 10m / Snooze 1h** actions.
- **Off-Screen Recording:** `OffScreenRecordingService` (`foregroundServiceType="microphone"`) with haptic + beep start/stop cues, automatic silence stop, **Quick Settings Tile** (`QuickRecordTileService`), and optional **Volume-Down double-press** (`VolumeButtonAccessibilityService`).
- **Offline Privacy:** `AndroidManifest.xml` declares **zero** `INTERNET` permission.

## Adding the Offline Voice Model

To keep the source project lightweight, the binary `.onnx` model files are not bundled in git. Choose either option:

1. **Bundle inside the APK:** Place Whisper ONNX files (`*encoder*.onnx`, `*decoder*.onnx`, `*tokens.txt`) and `silero_vad.onnx` from the `k2-fsa/sherpa-onnx` releases into `app/src/main/assets/models/` before building.
2. **Import on the phone:** Install the APK, open **Settings (gear icon)** → **Import Offline Model Files**, and select the downloaded `.onnx` and `tokens.txt` files from your phone storage.

## Building the APK

This machine did not have JDK / Android SDK / Gradle installed when the project was scaffolded, so the `.apk` binary has not been compiled yet.

To compile the APK on a machine with **Android Studio** (or Android SDK + JDK 17):
1. Open `C:\Users\Jarvis\.gemini\antigravity\scratch\VoiceReminder` in **Android Studio**.
2. Let Gradle sync (requires internet once during build time to download Maven/JitPack dependencies; the resulting APK runs 100% offline).
3. Select **Build → Build Bundle(s) / APK(s) → Build APK(s)** (or run `./gradlew assembleDebug` in a Gradle-enabled environment).
