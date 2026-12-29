# JEEZY OS — Private Android APK project

This is an Android Studio project that packages the existing JEEZY OS 30-system HTML edition in a local Android WebView using AndroidX WebKit's local HTTPS asset origin. It does not replace the HTML app.

## Build the APK
1. On a computer, install Android Studio (current stable) and Android SDK Platform 35.
2. Extract this ZIP.
3. Open the `JEEZY_OS_Android_Private` folder in Android Studio.
4. Let Gradle sync and install any requested Android SDK components.
5. Select **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
6. Android Studio will produce a debug APK under `app/build/outputs/apk/debug/`.

This environment does not contain the Android SDK/Gradle build chain, so no installable APK has been compiled here. The project source is prepared for Android Studio.

## Privacy choices included
- App requires a PIN on every launch. First launch asks you to create a PIN of at least six digits.
- PIN verifier uses PBKDF2-HMAC-SHA256 with a random salt; the PIN itself is not stored.
- Screenshots/recents previews are blocked with Android FLAG_SECURE.
- Android backup and device-transfer backup are disabled for the app.
- Cleartext HTTP is blocked.
- Cookies and third-party cookies are disabled.
- Camera and microphone permissions are requested only when a web feature asks for them.
- Imported files use Android's system document picker.
- The HTML and its data stores are kept in the app's private WebView data directory.

## Important privacy limitations
- The current HTML app uses WebView localStorage and IndexedDB. Those stores are private to this app sandbox, but are not individually encrypted by this wrapper. The PIN gate protects casual access; it is not equivalent to full-disk or per-record encryption.
- The app still needs internet access when you choose a cloud AI provider. The provider receives prompts and context sent by the existing app. For maximum privacy, use a trusted local model endpoint on your own network/device where supported, and do not enter secrets into prompts.
- The Knowledge Vault's PDF, DOCX, and ZIP parsing currently references PDF.js, Mammoth, and JSZip CDNs. Those optional import features need internet access until those libraries are bundled locally. Normal app shell and core HTML are packaged locally.
- Android speech recognition availability depends on the device's installed speech service and its privacy settings.
- The private PIN is app-level access control, not biometric authentication. If you forget it, clearing app data resets it and also erases the app's local data.

## Package details
- Application ID: `com.eazy.jeezyos`
- App name: `JEEZY OS`
- Minimum Android: Android 8.0 (API 26)
- Target SDK: 35


## Build from your phone using GitHub Actions
If you do not have a computer:
1. Create a private repository on GitHub.
2. Upload the contents of this project ZIP to the repository (not the ZIP file itself).
3. Open the repository's **Actions** tab and run **Build JEEZY OS APK** (or push to `main`).
4. Open the completed workflow run and download the `JEEZY-OS-debug-APK` artifact.
5. Extract the downloaded artifact ZIP; it contains `app-debug.apk`.
6. Transfer/install the APK on your Android phone. Android may ask you to allow installs from the browser or file manager you used.

Keep the GitHub repository private. The workflow builds a debug APK for personal testing; a release APK with your own signing key is a separate step. Never share your signing key or passwords.
