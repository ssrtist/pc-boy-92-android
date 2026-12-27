# PC-Boy (1992 → Android)

Native Android (Kotlin) port of **PC-Boy**, originally coded in Turbo Pascal in 1992 and converted to Python/Pygame in 2025.

## Repository Structure

```text
pc-boy-92-android/
├── android/            # Native Android (Kotlin) project
├── dist/               # Signed Android release APKs
├── original-pascal/    # Original 1992 Turbo Pascal source (pac-boy_1992.pas)
└── python-version/     # Final Python/Pygame edition (pyth-man.py + assets/)
```

## Version 1.0 — Vanilla Pristine

- Faithfully preserves 100% of the original mazes (`4` levels), ghost AI (`FOLLOW`, `AROUND`, `FLEE`, `DEAD`), scoring, lives, classic outline sprites, and all MP3 audio effects.
- Centered `4:3` playfield in both Landscape and Portrait with a solid low-contrast dark outer background (`#0B101E`).
- Swipe-anywhere steering, **double-tap to pause/unpause**, floating `SFX` mute toggle, persistent high scores, and hardware keyboard/D-pad support.

### Download Signed APK
- **Version 1.0:** [`dist/PC-Boy-v1.0-android.apk`](https://github.com/ssrtist/pc-boy-92-android/raw/v1.0/dist/PC-Boy-v1.0-android.apk)

### Build & Test from Source

Requires JDK 17+ and Android SDK (API 35):

```bash
cd android
./gradlew testDebugUnitTest assembleRelease
```

### Run the Historical Python Edition

```bash
cd python-version
pip install pygame
python3 pyth-man.py
```
