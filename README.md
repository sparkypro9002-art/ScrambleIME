# ScrambleIME

100% offline, zero-permission Android scrambled keyboard (`com.scramble.ime`) using Gboard dark-theme 5-row geometry, a persistent fixed cryptographic scramble layout, and anti-leakage protections built with pure Android Views.

## Security Properties
- **Zero permissions**: No `<uses-permission>` entries (no network, vibration, or storage).
- **Direct Boot ready**: `android:directBootAware="true"` with the fixed layout persisted in `createDeviceProtectedStorageContext()`.
- **No backups**: `android:allowBackup="false"`.
- **Persistent fixed scramble**: Generates one `SecureRandom` permutation each for `0-9`, `a-z`, and all 32 standard printable ASCII symbols on first launch, and keeps it fixed until you tap **Generate New Fixed Layout** in `MainActivity`.
- **Anti-leakage UI**: Flat non-stateful `GradientDrawable` keycaps (`#1B1B1B` tray, `#2F3133` keys, `#252729` modifiers, `#1A73E8` Enter pill) with no sound, no haptics, no key-preview popups, no ripple/pressed highlight, no autocorrect/suggestions/clipboard bar, no logging, and `FLAG_SECURE` on both the setup activity and IME window.

## 5-Row Layout
- **Row 1 (38dp)**: Fixed scrambled `0-9` number row (always shown).
- **Row 2 (46dp)**: 10 scrambled letters / Page 1 symbols (or 6 remaining symbols centered on Page 2).
- **Row 3 (46dp)**: 9 scrambled letters / Page 1 symbols centered with `0.5` key-width margins.
- **Row 4 (46dp)**: `⇧` / `=\<` / `?123` (`1.5x`) + 7 keys + `⌫` (`1.5x`, tap or hold repeat delete).
- **Row 5 (46dp)**: `?123` / `ABC` (`1.5x`) + globe switch (`1x`) + spacebar (`4.5x`) + `.` (`1x`) + `↵` Enter pill (`1.8x`).

## Build
```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```
