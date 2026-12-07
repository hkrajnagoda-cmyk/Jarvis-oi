# Jarvis Launcher — Step 1 (HUD home screen)

## Run
1. Android Studio (Koala+ / JDK 17) -> File > Open -> this folder. Let Gradle sync.
2. Run on a phone/emulator (API 26+).
3. Press the Home button -> choose "Jarvis Launcher" -> "Always".

## What is done
- Launcher manifest (HOME/DEFAULT)
- Animated reactor orb (idle / listening / thinking / speaking)
- Radial menu, red alert card, status row, curved dock, hold-to-talk demo

## Next steps
2. Assistant: SpeechRecognizer + TTS + LLM + ActionExecutor, BiometricPrompt, encrypted storage
3. App drawer (PackageManager), smart folders, hide/lock apps
4. Widgets (weather, music player), themes, foldable layouts
AndroidManifest.xml ko app/src/main/AndroidManifest.xml bana do.
strings.xml ko app/src/main/res/values/strings.xml bana do.
themes.xml ko app/src/main/res/values/themes.xml bana do.
