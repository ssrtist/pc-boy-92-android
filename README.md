# PC-Boy (1992 → Android)

Native Android (Kotlin) port of **PC-Boy**, originally coded in Turbo Pascal in 1992 and converted to Python/Pygame in 2025.

## Repository Structure

```text
pc-boy-92-android/
├── android/            # Native Android (Kotlin) project
├── dist/               # Signed Android release APK
├── original-pascal/    # Original 1992 Turbo Pascal source (pac-boy_1992.pas)
└── python-version/     # Final Python/Pygame edition (pyth-man.py + assets/)
```

## Version 2.0 (Latest)

- Faithfully preserves 100% of the original mazes (`4` levels), ghost AI (`FOLLOW`, `AROUND`, `FLEE`, `DEAD`), scoring, lives, and all MP3 audio effects.
- **Brief Launch Splash Screen:** Retro `PC-BOY` intro card (~2.0s, skippable by tap) with game info, character parade, and segmented loading bar.
- **Solid-Filled Sprites:** Solid yellow **PC-Boy** and solid red/green ghosts with white eyes and directional dark pupils (matching the original 1992 Pascal `FLOODFILL`).
- **Centered Viewport & Retro Blueprint Backdrop:** Midnight-navy radial vignette with major/minor blueprint grid lines, intersection dots, and a glowing light-blue arcade bezel with **open Row 6 side portals**.
- **Clean Touch Controls:** Swipe anywhere to steer, **double-tap to pause/unpause**, floating `SFX` mute toggle, persistent high scores, and hardware keyboard/D-pad support.

> The cleaned-up vanilla outline edition (**Version 1.0**) is preserved at Commit 1 on branch `v1-vanilla` and tag `v1.0`.

### Download Signed APKs
- **Version 2.0 (Latest):** [`PC-Boy-v2.0-android.apk`](https://github.com/ssrtist/pc-boy-92-android/raw/v2.0/dist/PC-Boy-v2.0-android.apk)
- **Version 1.0 (Vanilla Pristine):** [`PC-Boy-v1.0-android.apk`](https://github.com/ssrtist/pc-boy-92-android/raw/v1.0/dist/PC-Boy-v1.0-android.apk)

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
