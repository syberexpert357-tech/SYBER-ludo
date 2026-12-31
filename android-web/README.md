# SYBER LUDO 3D — Android wrapper (offline WebGL edition)

Clean Kotlin WebView wrapper around the True 3D WebGL game in `../web`.

- Package: `com.syber.ludo.web3d` (separate app from the Godot edition
  `com.syber.ludo.godot`, so both can be installed side by side)
- Fullscreen, portrait-locked, hardware-accelerated WebView (GPU WebGL)
- 100% offline: no `INTERNET` permission. At build time the Gradle
  `copyWebAssets` task copies `../web` into `assets/web`, and
  `WebViewAssetLoader` serves it on a virtual https origin so ES modules
  and `localStorage` (coins/gems/theme/skins) work without any network.
- Signed with the fixed SYBER Ludo keystore from GitHub Secrets
  (`ANDROID_KEYSTORE_BASE64` / `ANDROID_KEYSTORE_PASSWORD`, alias
  `syberludo`) so updates install over previous builds.

## Build

GitHub Actions: `.github/workflows/build-web-apk.yml` builds
`app-debug.apk` on every push touching `web/` or `android-web/`, verifies
the bundled offline assets and signer, and publishes a
`web3d-build-<run>` GitHub Release.

Locally: `cd android-web && gradle assembleDebug`
