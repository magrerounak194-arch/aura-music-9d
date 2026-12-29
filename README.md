# Aura Music 9D

Modern Android music player (Kotlin, Media3 ExoPlayer, custom real-time PCM DSP) combining three distinct UI themes, a 3D tilted drawer, live 2D–9D visualizers, Dolby Atmos–style spatial surround, noise reduction, optional headphone ANC, and a 10-band graphic equalizer.

## Download APK

- **Direct Download (`v1.0.0`, 12 MB, Android 7.0–15 / API 24–35):** [Download AuraMusic9D.apk](https://github.com/magrerounak194-arch/aura-music-9d/raw/main/release/AuraMusic9D.apk)
- File path in repo: `release/AuraMusic9D.apk`

## Themes Included

1. **Glass Frost** — Frosted lavender glassmorphism, floating glowing arcs, rounded-square album art halo, coral-red Play/Pause button, Collections carousel, and floating glass mini-player.
2. **Mint Neo** — Soft mint pastel neumorphism, 3D tilted side drawer, circular album art with concentric ring & floating heart badge, live 3D ribbon wave visualizer, and bottom lyrics mini-player sheet.
3. **Electric Violet** — Deep electric purple/indigo neumorphism with dark crisp shadows, luminous magenta glow accents, 3D tilted drawer, and neon wave visualizer.

## Audio Studio & DSP Features

Powered by a custom zero-allocation Media3 `AudioProcessor` (`AuraDspCore` + `AuraDspAudioProcessor`) running directly on decoded PCM samples so every effect works reliably across Android devices:

- **Spatial Dimensions (`Off`, `2D` – `9D`):** Stereo Wide, Binaural Haas 3D, Dynamic Depth 4D, Virtual 5-Speaker Cinema 5D, Multi-Tap Immersive 6D, Concert Hall 7D, 360° Orbital Audio 8D (adjustable orbit speed), and Counter-Rotating Sphere Matrix 9D.
- **Dolby Atmos / Spatial Surround Presets:** Off, Music, Movie, Dynamic, Voice, Concert.
- **Noise Reduction & Headphone ANC:**
  - DSP Noise Reduction (48 Hz hum high-pass + ultrasonic hiss roll-off + adaptive noise gate: Off / Low / Medium / High).
  - Optional Headphone Active Noise Cancellation mode (low-frequency rumble phase shield; activates only when toggled on, `RECORD_AUDIO` granted, and wired/Bluetooth headphones connected).
- **10-Band Graphic Equalizer + 14 Presets:** Flat, Bass+, Desi Bass, Crystal HD, Vocal, Pop, Rock, EDM, Hip-Hop, Classical, Jazz, Acoustic, Lo-Fi, Night.
- **Enhancement FX:** Deep Bass Boost, Crystal Treble Clarity, Stereo Width, Vocal Boost, Preamp Gain, **True-Peak Soft Limiter** (prevents clipping/distortion), Room Reverb (Room / Studio / Hall / Stadium / Cathedral), and Speed & Pitch controls (`Slowed + Reverb` and `Nightcore` presets).

## Build from Source

Requirements: JDK 17+, Android SDK (`compileSdk 35`, `buildTools 35.0.0`), Gradle 8.8+.

```bash
gradle testDebugUnitTest assembleRelease
```

The release APK is written to `app/build/outputs/apk/release/app-release.apk`.

## Verification

- `gradle testDebugUnitTest assembleRelease` builds cleanly (`lintVitalRelease` passes).
- Unit tests in `AuraDspCoreTest` verify finite bounded audio across all `off`–`9d` modes, real stereo panning swing in 8D mode, and soft-limiter clipping protection.
