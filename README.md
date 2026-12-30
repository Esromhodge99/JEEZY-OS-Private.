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
- Provider settings: OpenAI, Gemini, and Grok presets; account model discovery where supported; custom OpenAI-compatible LLM endpoint.
- API keys: encrypted with an AES-GCM key held in Android Keystore; ciphertext and IV are stored in private app preferences.
- Voice Studio: separate Jeezy and Spy voice selections from installed Android TTS voices that declare no network requirement; optional Spy speech animation.
- Original HTML: retained at repository root for reference, not packaged or executed by the app.

## Privacy and limits
- Cleartext traffic is disabled; the native AI client requires HTTPS.
- The app requests Internet, microphone, and optional camera permissions.
- Endpoint/model preferences are stored locally. API keys are encrypted using Android Keystore AES-GCM. If the Keystore key becomes unavailable (for example after device credential/key reset), the app safely requests the key again.
- Cloud AI providers receive the prompt history sent to their endpoint. Use a trusted local HTTPS endpoint for local-network inference.
- Android speech recognition behavior and availability depend on the device's installed speech service and its own privacy/network configuration.
- This is a personal debug build workflow, not a signed production release. Release signing and real-device acceptance testing remain separate release gates.

## Voice implementation scope

The current Voice Studio uses installed Android speech engines and filters for voices that report no network requirement. It does not yet bundle or download standalone voice-model packages into the app's private storage, and it does not clone/import a voice from an audio sample. Microphone transcription uses the device's installed Android speech-recognition service; offline recognition depends on that service and its installed language packs.

## Current implementation scope
The 30 systems are represented in the native workspace hub. Each workspace currently supports local notes and sending a task to Jeezy; the hub does not imply that every legacy HTML subsystem has already been ported into a fully independent native feature. The night scene includes looping pedestrians, traffic, rain, a moving UFO, Jeezy's facial animation, and the optional Spy speech reaction. The Enki-style boot relief is a stylized original line-art motif rather than a scanned historical artifact. The native migration should be completed system-by-system with regression tests before production release.


## Video and knowledge library update
Video chat uses Android's local face detector for presence only. It does not identify people or infer their emotions. Character reactions use simple cues from conversation text; they are not a visual understanding of the person. Camera frames are not uploaded. Detection depends on lighting, camera orientation and device support.

Settings includes a UTF-8 text/Markdown reference import (20,000 character limit) and clear control. The imported reference is stored in app-private preferences and included in AI requests to the selected provider. This is retrieval by direct context inclusion, not model training. Do not import sensitive information unless you intend to share it with that provider.

The animated street scene includes wind-blown debris, a distant pursuit and an argument. These are illustrative, non-graphic animations. Physical-device testing remains necessary for camera, microphone, performance and touch behavior.
