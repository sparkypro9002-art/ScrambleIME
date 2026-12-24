# ScrambleIME

100% offline, zero-permission Android scrambled keyboard (`com.scramble.ime`) built with pure Android Views to defend against video and audio-based password / lock-screen inference attacks.

## Security Properties
- **Zero permissions**: No `<uses-permission>` entries (no network, vibration, or storage).
- **Direct Boot ready**: `android:directBootAware="true"` with all preferences stored in `createDeviceProtectedStorageContext()`.
- **No backups**: `android:allowBackup="false"`.
- **Anti-leakage UI**: Flat OLED-dark keys (`#0E0E0E` background, `#1F1F1F` keys, `#FFFFFF` text) with no sound, no haptics, no popups, no pressed highlight/ripple/elevation, no autocorrect, no clipboard strip, and `FLAG_SECURE` on the setup activity and IME window.
- **Cryptographic shuffling**: `KeyShuffler` uses `java.security.SecureRandom` and Fisher-Yates. Shuffles on every `onStartInputView()` and after every character tap by default.

## Layouts
- **Main mode (36 keys, 4×9)**: `0-9` and `a-z` (`A-Z` when shifted).
- **Symbols mode (39 keys, 10/10/10/9 centered)**: `0-9`, `!@#$%^&*()-_=+[]{}|;:',.<>?/`, and space (`SP`). All 39 requested characters are preserved rather than dropping 3 symbols to force 36.
- **Bottom control row**: `SHIFT`, `SYM`/`ABC`, `KB`, `DEL` (tap or hold to repeat), `ENTER` (editor action + `KEYCODE_ENTER`).

## Build
```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```
