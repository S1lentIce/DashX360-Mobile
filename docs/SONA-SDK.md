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

## Release candidate: Android HTTP transport and owner build
Android SDK has no built-in HTTP layer; SonaTransport forwards SDK requests via Android HTTPS and completes each reply. Requests are limited to the provider hosts, no credential or asset logs/caching, no licence bypass. Classic Avatar Studio opens directly on SDK-enabled builds, while the optional GLB gallery explicitly rejects SDK ZIPs and explains malformed imports.

For a cloud build, the owner may set repository Actions secret `SONA_APP_KEY` to their own 360sona app key (Settings > Secrets and variables > Actions). Never post the key in chat. Run **Licensed Avatar Studio lab** manually on main. The workflow uses the documented authenticated SDK download, checks app/version/platforms, builds the integrated lab APK and uploads only the product APK, not the SDK archive. Review the provider's distribution terms before running this workflow on a public repository. The lab uses a separate package ID and does not modify existing saves. The native-core artifact is pinned to successful 0.9.9 CI and expires; refresh its run ID after expiration. For local builds the previously supplied ZIP is still accepted with exact SHA-256. Runtime licence, rendering, and account operations remain unverified until device testing.

The manual cloud workflow includes an explicit owner confirmation for the test product APK artifact; the Gradle cache is disabled in this licensed job. The repository is public, so GitHub Actions artifacts may be accessible to other authenticated users. Do not run it unless distribution of the SDK inside this product APK is permitted. For local-only testing, run `powershell -ExecutionPolicy Bypass -File tools/build-sona-lab.ps1 -SdkZip "C:\path\to\360sona-native-sdk-1.2.0-android.zip"` with the documented prerequisites. It fetches the pinned successful core artifact if missing, prepares dashboard resources and builds the isolated APK. No SDK or secrets are added to Git.
