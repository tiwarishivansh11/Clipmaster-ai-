# ClipMaster — Create More. Edit Smarter.

A complete Native Android AI-powered video editing application built with **Kotlin**, **Jetpack Compose**, **Material 3**, **AndroidX Media3 (ExoPlayer + Transformer + Effects)**, **Room**, **DataStore**, **WorkManager**, and **Firebase AI Logic**.

---

## Core Features

- **Brand Identity & Custom Theme Engine**: Custom ClipMaster geometric vector branding, animated splash screen, Light-default UI (`#F8FAFF` / `#FFFFFF` / `#6657E8` / `#38BDF8`), Dark & System modes, 5 preset accent themes + custom RGB color picker, and background customization persisted via DataStore.
- **AI Auto Clip Generator**: Extracts compact audio (`M4A`) and evenly spaced video keyframes and analyzes them with Gemini via Firebase AI Logic (`gemini-4-hydrogen` with `gemini-3.5-flash-lite` failover) to surface scored highlights across Viral, Educational, and Motivational modes (15s, 30s, 45s, 60s, or custom duration) with reasoning, timestamps, preview, edit, delete, and export.
- **Professional Manual Video Editor**: Multi-clip timeline with Media3 `ExoPlayer` preview, trim, cut, split at playhead, merge clips, crop, rotate, resize/aspect ratio (9:16, 16:9, 1:1), speed control (0.5x–3.0x), reverse clip rendering, color filters + brightness/contrast/saturation, text overlays, stickers, image overlays, background music mixing with fade-in/fade-out, transitions, and 25-step Undo/Redo.
- **Separate ClipMaster AI Studio**: Dedicated automated editing pipeline (AI captions, automatic music selection, smart transitions, visual effects, audio enhancement, auto framing, smart cropping, AI title, auto subtitles) with toggleable modules and preview/modify/remove controls.
- **AI Assistant**: Conversational editing assistant that parses natural-language commands (e.g., *"Find the best 5 moments"*, *"Add Hindi subtitles"*, *"Make an Instagram Reel"*) and executes the corresponding operations on the active project.
- **Auto Captions & Subtitles**: English & Hindi (Devanagari) AI speech-to-text, manual cue editing, font/size/color/background/position/timing controls, and burned-in MP4 export via Media3 `OverlayEffect`.
- **Thumbnail Maker**: Frame extraction at any timestamp or image import via Photo Picker, custom fonts, stickers, borders, gradient overlays, crop/zoom, and high-resolution PNG export to `Pictures/ClipMaster`.
- **My Projects & Media Library**: Room-backed persistence with search, date/name sort, rename, duplicate, multi-select batch delete (without deleting original source videos), and full media playback/share/rename/delete.
- **Export Center**: Probes real device `MediaCodecList` capabilities for supported resolutions (480p, 720p, 1080p Full HD, plus 1440p/4K where supported), frame rates (24/30/60 FPS where supported), H.264/H.265, adjustable bitrate, audio quality, WorkManager background progress, cancel support, Gallery save (`Movies/ClipMaster`), and Share.

---

## API & Firebase Configuration

ClipMaster uses **Firebase AI Logic** (`com.google.firebase:firebase-ai`) protected by **Firebase App Check** (no client-side Gemini API key is embedded in the APK):

1. `app/google-services.json` links the package `com.aistudio.clipmaster.qrxvkt` to your provisioned Firebase project.
2. Debug builds use `DebugAppCheckProviderFactory` (with `FIREBASE_APPCHECK_DEBUG_TOKEN` intent extra wiring in `MainActivity.onCreate()`).
3. Release builds use `RecaptchaAppCheckProviderFactory` reading `@string/recaptcha_site_key` from `app/src/main/res/values/firebase_applet_config.xml`.

To configure a release reCAPTCHA Enterprise site key:
```bash
gcloud recaptcha keys create --display-name="ClipMaster Release" \
  --android --package-names="com.aistudio.clipmaster.qrxvkt" \
  --project=<YOUR_FIREBASE_PROJECT_ID>
```
Place the generated key in `recaptcha_site_key` inside `app/src/main/res/values/firebase_applet_config.xml`.

---

## Opening & Building in Android Studio

1. Open the root folder in **Android Studio** (Ladybug or newer with JDK 17+ / AGP 9.x support).
2. Let Gradle sync using the included `gradle/wrapper`.
3. Select a physical device or emulator (API 24+, recommended API 34–36) and click **Run**.

### Build a Debug APK via CLI
```bash
./gradlew :app:assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

### Build & Sign a Release APK / AAB for Google Play
1. Generate a release upload keystore (if you do not already have one):
   ```bash
   keytool -genkey -v -keystore my-upload-key.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload
   ```
2. Export signing environment variables (never commit passwords or keystores to Git):
   ```bash
   export KEYSTORE_PATH="/absolute/path/to/my-upload-key.jks"
   export STORE_PASSWORD="<your_keystore_password>"
   export KEY_PASSWORD="<your_key_password>"
   ```
3. Build a signed Release APK or Android App Bundle (`.aab` recommended for Play Store):
   ```bash
   ./gradlew :app:assembleRelease
   ./gradlew :app:bundleRelease
   ```
4. Outputs:
   - Signed Release APK: `app/build/outputs/apk/release/app-release.apk`
   - Signed Play Store AAB: `app/build/outputs/bundle/release/app-release.aab`
