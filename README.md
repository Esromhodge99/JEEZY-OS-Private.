# JEEZY OS — Native Android project

JEEZY OS is being migrated to a native Android application using Kotlin and Jetpack Compose. The original Eazy Expanded Edition 30-system HTML file remains in the repository as a reference/source archive; it is not loaded by the Android app.

## Build the APK
1. Open this repository in Android Studio or use the GitHub Actions workflow.
2. Use JDK 17 and Android SDK Platform 35.
3. Run `gradle lintDebug testDebugUnitTest assembleDebug`.
4. The debug APK is produced at `app/build/outputs/apk/debug/app-debug.apk`.

The `jeezy-compose-build` branch runs lint, JVM unit tests, and Debug APK assembly on every push. The workflow uploads the APK as an Actions artifact.

## Native architecture
- Launcher: `NativeActivity` (Jetpack Compose).
- Character scene: layered SVG assets rendered natively and animated with Compose frame updates.
- 30-system hub: native Compose system browser with local workspace notes and task handoff.
- AI chat: native HTTPS client with an OpenAI-compatible chat-completions endpoint.
- Speech input: Android speech recognition intent; availability depends on the device's installed speech service.
- Camera: Android camera preview capture flow.
- Settings: endpoint and model are stored in app preferences; the API key field is session-only.
- Original HTML: retained at repository root for reference, not packaged or executed by the app.

## Privacy and limits
- Cleartext traffic is disabled; the native AI client requires HTTPS.
- The app requests Internet, microphone, and optional camera permissions.
- Endpoint/model preferences are stored locally. The API key currently remains in memory for the app session and is not persisted.
- Cloud AI providers receive the prompt history sent to their endpoint. Use a trusted local HTTPS endpoint for local-network inference.
- Android speech recognition behavior and availability depend on the device's installed speech service and its own privacy/network configuration.
- This is a personal debug build workflow, not a signed production release. Release signing and real-device acceptance testing remain separate release gates.

## Current implementation scope
The 30 systems are represented in the native workspace hub. Each workspace currently supports local notes and sending a task to Jeezy; the hub does not imply that every legacy HTML subsystem has already been ported into a fully independent native feature. The native migration should be completed system-by-system with regression tests before production release.
