# AuthCtrl

Offline two-factor authenticator (TOTP, HOTP, Steam, Yandex, mOTP) in the VKNXWorks Ctrl series, made to replace Aegis. Kotlin, Jetpack Compose, Material 3, manual DI (`AppContainer`), DataStore for settings. The vault is one encrypted file in the **Aegis vault format** (`docs/vault.md` in the Aegis repo). CameraX + zxing-cpp scan QR codes; nayuki qrcodegen draws them; AndroidSVG draws SVG icons.

## Layout

- `core/`: plain Kotlin, no Android imports, all unit-tested. `Otp.kt` (code generation), `Codec.kt` (Base32, hex, Base64), `Json.kt` (small JSON reader/writer; org.json isn't available in JVM tests), `Scrypt.kt` (scrypt + PBKDF2/HMAC-SHA256), `AegisFormat.kt` (vault file, slots, contents), `OtpUri.kt` (otpauth links), `Migration.kt` (Google Authenticator transfer protobuf, read and write), `Importers.kt` (format detection; Aegis, 2FAS with groups, andOTP with tags, link lists incl. Ente), `MoreImporters.kt` (FreeOTP 1/2, FreeOTP+, Bitwarden, Proton Authenticator, Stratum; ported in part from Aegis, see its header), `Argon2.kt` (Argon2id + BLAKE2b from the RFCs), `IconPacks.kt` (Aegis icon pack format, matching, safe unpacking, `SvgSafety`, Aegis's icon hash), `Arrange.kt` (filter, sort incl. usage orders, move, merge), `Model.kt`.
- `data/vault/VaultStore.kt`: the vault file (`files/vault.json`), master key in memory only while unlocked, password and biometric slots, wrong-password wait, password reminder. `data/vault/Backups.kt`: SAF folder backups. `data/CodeClipboard.kt`, `data/settings/AppSettings.kt`, `data/UsageStore.kt` (copy counts and last-used times, SharedPreferences, like Aegis: not in the vault), `data/icons/IconPackStore.kt` (installed packs under `files/icons/<uuid>/<version>`).
- `ui/lock/`: `AppLock` (state, timeouts, biometric prompts), `LockScreens.kt` (gate, set-up, lock screen, `PasswordField`, `ReauthDialog`), `ScreenGuard`.
- `ui/codes/` (Codes tab), `ui/vault/` (Vault tab, groups), `ui/add/` (scan, image, file import, import preview), `ui/edit/`, `ui/transfer/` (QR codes, Google Authenticator export), `ui/settings/` (You and Settings), `ui/icons/` (icon packs screen, picture picker, `IconImages`: PNG/JPEG/SVG decoding with AndroidSVG, cache cleared on lock).
- `ui/theme/` and `ui/components/`: the shared Ctrl UI files (Tonal, Island, Pulse, EasterEgg, Ctrl, Ui, Forms), copied from DiagCtrl. Keep them in step with the other apps; AuthCtrl's own colour is amber `#FBBF24` (light ink `#B45309`).

## Hard rules

- **No `INTERNET` permission, ever**, nor `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE` or `CHANGE_NETWORK_STATE` (the manifest removes them; CI fails the build if the APK has one).
- **Google-free:** no Google libraries, services or SDKs, including transitive ones (CI checks `releaseRuntimeClasspath`). The only allowed exception is `com.google.guava:listenablefuture` (one interface CameraX's API uses); full Guava is excluded. No ML Kit, no WebView. The phone's own fonts.
- **Telemetry-free**, no logs: `proguard-rules.pro` strips every `android.util.Log` call. Never log secrets, codes, passwords or vault contents anywhere.
- arm64-v8a only. minSdk 35. Every user-facing string goes in `strings.xml` in all four languages (en, nl Flemish with "je", fr with "vous", de with "du").
- Settings open only from the profile picture. No settings tab or gear icon. No widgets, no Quick Settings tiles.
- **Vault format compatibility with Aegis is a feature.** New password slots use exactly Aegis's scrypt parameters (N=2^15, r=8, p=1). Backups and exports contain only password slots (`VaultFile.forExport()`); the biometric slot only works on this phone. Don't add fields Aegis would reject; keep `db` version 3 and file version 1.
- **Never store the password or the master key** outside memory; `VaultStore.close()` wipes the key on every lock. Writes go through a temp file and one rename.
- Showing secrets (QR transfer) and plain exports ask for the password or fingerprint again (`ReauthDialog`) and set `AppLock.secureScreens`, which forces FLAG_SECURE.
- **Hide in screenshots is ON by default** in AuthCtrl (owner's choice, Dec 2026; an exception to the series rule). Hide in recent apps stays off by default. The lock and set-up screens and QR codes are always secure.
- **Lock again defaults to "immediately"** (owner's choice): leaving the app locks it, except trips the app starts itself (file picker, camera permission, fingerprint prompt).
- "Forgot password?" can only wipe the vault (after the phone's screen lock), never bypass it. Easter eggs are visual only.
- Importers: only formats with sample files in `app/src/test/resources/importers` (from the Aegis repo and, in `stratum/`, the Stratum repo; both GPL-3.0). Add a test with every importer change. Code ported from Aegis keeps a header comment with Aegis's copyright line (GPL-3.0).
- **Icons:** pictures are stored in the entry as Aegis does (`icon` Base64, `icon_mime` only `image/svg+xml`, `image/png` or `image/jpeg`, `icon_hash` = SHA-256 of MIME + bytes); Aegis rejects other MIME types. Never bundle an icon pack (Aegis's or anyone's) in the APK. Every SVG goes through `SvgSafety` before AndroidSVG sees it; icon packs only through `IconPackFormat.install` (limits, path checks).
- Usage counts stay app-side (Aegis keeps them in its preferences, not in the vault); don't add them to the vault format.

## Tests

`app/src/test` has JUnit 4 tests for everything in `core/` (RFC 4226/6238/7914/6070/4231 vectors, Aegis's mOTP and Yandex vectors, every importer against its sample file, vault round trips). CI runs `:app:testDebugUnitTest` in the build job. Locally without Gradle: compile `core/*.kt` and the tests with plain `kotlinc` (2.x) plus `junit-4.13.2.jar`, put `src/test/resources` on the classpath and run `org.junit.runner.JUnitCore`.

## Testing on a phone

The cloud workspace can't build or reach a phone. CI builds the APK; test it over ADB from a terminal on the user's PC (`adb shell pm grant com.vknxworks.authctrl android.permission.CAMERA`).

## Build toolchain

- AGP 9.5.1, Gradle 9.9.2, Kotlin 2.4.21, Compose BOM 2026.09.00, `compileSdk` 37, `minSdk` 35, `targetSdk` 36, CameraX 1.4.2, zxing-cpp 2.3.0, qrcodegen 1.8.0, AndroidSVG 1.4 (`com.caverock:androidsvg-aar`, Apache-2.0). All versions are in `gradle/libs.versions.toml`. R8 runs in full mode (AGP's default).
- AGP 9 has built-in Kotlin: no `org.jetbrains.kotlin.android` plugin. The Kotlin version is pinned by the `kotlin-gradle-plugin` classpath entry in the root `build.gradle.kts`.
- AGP 9's R8 is stricter: keep rules must name the members they need (`-keep class zxingcpp.** { *; }` is needed: the decoder builds its results from JNI), and resources must be referenced through `R`.

## Dependency verification

Gradle checks every download against `gradle/verification-metadata.xml` (sha256 only). When a dependency, plugin or the Gradle version changes, start the `verification-metadata.yml` workflow (`gh api -X POST repos/VoidedKN0X/AuthCtrl/actions/workflows/verification-metadata.yml/dispatches -f ref=main`), take the file from its log (gzipped and base64 between the BEGIN/END markers; `/home/claude/scripts/fetch-verification-metadata.sh` does it), check the diff and commit it. Never turn verification off or make it lenient. `settings.gradle.kts` lists only `google()` and `mavenCentral()` for plugins.

## Build and signing (CI)

`.github/workflows/build.yml`: `version` (is this a release?), `build` (Gradle, **no secrets**, `UNSIGNED_RELEASE=true`, unit tests, Google-free and offline checks), `sign` (no checkout, no Gradle: `zipalign` + `apksigner`, signer must be `EXPECTED_CERT_SHA256`), `release`.

- Never give the `build` job a secret, and never run Gradle or check out the repo in `sign`.
- `EXPECTED_CERT_SHA256` must match the fingerprint in `SECURITY.md` and `README.md` (`95:EA:1E:8B:...:13:F3`); the build fails if it doesn't. Secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_PASSWORD`, `KEY_ALIAS` (`authctrl`).
- No Gradle cache in any workflow (`cache-disabled: true`).

## Releasing

- A release is published only when `versionName` in `app/build.gradle.kts` is bumped; bump `versionCode` by 1 at the same time. Tags are `vX.Y.Z`, releases "AuthCtrl X.Y.Z".
- Push straight to `main`; no branches or pull requests.

## Changelog

Every push needs a detailed entry at the top of `CHANGELOG.md`: under the new version's heading for a release, otherwise under `## Unreleased`. Write for people using the app, one bullet per change, grouped with `### New`, `### Changed`, `### Fixed`, `### Security`.
