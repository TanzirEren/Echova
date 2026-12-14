# Echova (com.echova.trim)

Import audio/video (or a Pinterest video link) -> enhance -> trim -> save named SFX clips.
Java + XML, Claymorphism UI, English app language. minSdk 24, targetSdk 34.

## Build with GitHub Actions
1. Create a GitHub repo and upload this whole folder (keep `.github/workflows/build.yml`).
2. Push to `main` -> open Actions -> "Build Echova APK" -> download artifact **Echova-APK**.
3. Optional signed release: add repo secrets `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.

## Build with Android Studio
Open the folder, let Gradle sync (AGP 8.5.2, Gradle 8.7, JDK 17), then Build > Build APK.

## Notes
- Clips are saved as WAV in the folder chosen in Settings (default: app Music/Echova folder).
- Enhancement is on-device DSP (Clean / SFX focus), not an AI separator.
- Fonts: Poppins (headings/buttons) + Varela Round (body), both OFL licensed.
