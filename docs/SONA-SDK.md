# Classic Avatar Studio — licensed 360sona SDK

The owner-provided Android 1.2.0 package was reviewed. It is stamped for dashx360-mobile, contains Android ARM64 and x86_64 native libraries and a 4,144,777-byte offline catalogue. The native SDK license requires attribution and prohibits sharing the SDK outside the owner's product, extracting avatar assets or bypassing gate controls. Do not commit, upload as a separate release asset, or redistribute the SDK or its licence. No app key is required by this local prototype. Confirm the native app distribution terms with the provider before publishing an SDK-enabled APK.

## Build locally
Install JDK 17, Android SDK, NDK 29.0.14206865 and CMake 3.30.3. From the repository root:
```powershell
python tools/install_sona_sdk.py "C:\path\to\360sona-native-sdk-1.2.0-android.zip"
gradle :app:assembleDebug -PdashSona=true
```
Use the repository's existing Gradle installation and artwork preparation workflow; for an integrated emulator build retain the separately built app/libs/xendroid-core.aar and existing native components. The normal Actions workflow still builds without the private SDK, intentionally. This local preview is not signed with the installed release's key unless the owner arranges compatible signing; do not uninstall your existing app without a validated backup.

The C++ bridge uses public sona.h declarations, GLES 3, the SDK's own gate and native licence check, idle animations, stock-only random looks and stock wardrobe changes. Catalogue data is not a local copy of all original models: the gate still requires connectivity and approval. It stores only the user's selected 1000-byte appearance manifest, not geometry, textures or animations. Attribution is retained. No Xbox/360sona login, avatar store purchases, user entitlements, cloud saving, or profile/dashboard embedding yet. The optional desktop editor module is not assumed to exist on Android. Native compilation/linking and phone execution need the owner's SDK-enabled local build and validation. 

## Isolated SDK lab
`-PdashSona=true` now uses the separate Android application ID `com.zivvoz.dashx360.sonalab`. It does not replace existing installs or share their private library/saves, and normal release updates are disabled for it. The registered 360sona app id remains dashx360-mobile. Confirm the provider permits this test packaging before redistribution. This separation avoids an ordinary update silently removing the SDK.
