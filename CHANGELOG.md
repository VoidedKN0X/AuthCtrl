# Changelog

What changed in each AuthCtrl release. Every release on the [Releases page](https://github.com/VoidedKN0X/AuthCtrl/releases) also lists the exact changes in that build.

To publish a new version: bump `versionCode` and `versionName` in `app/build.gradle.kts`, add a section here, and push to `main`. Pushes without a version bump only build; they don't make a release.

## Unreleased

### Changed
- Added the AndroidSVG library (Cave Rock Software, Apache-2.0, no other dependencies, not from Google) so icon packs with SVG icons can be shown. The work that uses it follows in the next changes.

## v0.1.1 (2026-12-14)

### Changed
- **Hide in screenshots is now on by default.** Codes no longer show up in screenshots, screen recordings or the recent-apps preview unless you switch it off under Settings > Privacy and security. This is different from the other Ctrl apps on purpose: an authenticator's screen is a secret. If you already installed 0.1.0 and changed any setting, your saved choice (off) stays; switch it on yourself once.
- **The app now locks as soon as you leave it** (Lock again: immediately) instead of after 1 minute. Trips the app starts itself, like the file picker, the camera permission or the fingerprint prompt, don't count. Copying a code and switching to your browser now means unlocking again when you come back; pick 1 minute under Settings if that's too strict. Same note as above for settings you already saved.

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

## v0.1.0 (2026-12-14)

The first release of AuthCtrl: an offline two-factor authenticator with an encrypted vault, made to replace Aegis.

Built and checked by CI only: nothing in this release had been run on a phone when it was published. The code generation, the encryption, the vault format and every importer are covered by unit tests that run on every build.

### New
- **Codes for every common type:** TOTP (SHA-1, SHA-256 or SHA-512, 6 to 8 digits, any period), HOTP with a button for the next code, Steam Guard, Yandex Key and mOTP. Checked against the official RFC 4226 and RFC 6238 test values and Aegis's test values for Yandex and mOTP.
- **The Codes tab:** each account with its service, account name, current code and a countdown ring that turns amber in the last 5 seconds. Tap to copy; touch and hold for copy, edit, favourite, move up or down, show as QR code and delete. Search (service, account or note), group filter, favourites always on top, and five sort orders (your own order, service A to Z or Z to A, account A to Z or Z to A).
- **Copying:** copied codes are marked as sensitive, so Android hides them in clipboard previews, and they're cleared from the clipboard after 30 seconds (or 15 seconds, 1 or 2 minutes, or never).
- **Code options** under Settings: tap to reveal (codes show as dots until tapped, for 30 seconds), show the next code under the current one, and codes split in two (`123 456`, on by default).
- **Adding accounts:** scan a QR code with the camera, read one from a screenshot or photo, type the secret in, or tap an `otpauth://` link in another app. A scanned account opens on the edit screen to check before it's saved. QR codes are read on the phone by the open-source zxing-cpp decoder.
- **Importing** (Vault tab, or the + button): Aegis vault files (plain and encrypted), 2FAS `.2fas` files (plain and encrypted, schema 1 to 4), andOTP backups (plain JSON, and encrypted in both the current and the old format), Google Authenticator's "Transfer accounts" QR codes, and text files with one `otpauth://` link per line. You pick the accounts to add; ones you already have start unticked, and anything that couldn't be read is listed. Aegis groups come along.
- **Editing:** service, account, type, secret, hash function, digits, period or counter, PIN (Yandex and mOTP), groups, favourite and a note. Delete means deleted: there is no bin.
- **Groups:** make, rename and delete groups on the Vault tab; an account can be in several.
- **Automatic backups** to a folder you pick with Android's file picker: after every change (a few seconds later) or once a day when you open AuthCtrl, keeping the last 10 (3 to 50). Each backup is a complete encrypted vault in the Aegis format that both AuthCtrl and Aegis can open with your password. **Back up now** makes one straight away; a failed backup is shown on the Vault tab.
- **Exports:** an encrypted file (Aegis format, your vault password), and after a warning and your password, a plain Aegis file or a text file of `otpauth://` links.
- **Move to another phone:** show one account, or all of them, as QR codes, one per page. Asks for your password or fingerprint first.
- **Letter tiles** for every account, and the PNG or JPEG pictures that come with an Aegis import (other pictures are kept for a trip back to Aegis).
- **Easter eggs:** visual only; they never touch your accounts and never get past the lock.
- **English, Dutch, French and German**, following your phone's language.
- **Ctrl Tonal look**, shared by every Ctrl app: dark and light following your phone, AuthCtrl's own amber (or your wallpaper's colour), the floating tab bar, and your phone's own font. Settings and About are behind your profile picture.

### Security
- **The vault is always encrypted:** AES-256-GCM under a random 256-bit master key, in the Aegis vault format. The master key is wrapped by your password through scrypt (N = 2^15, r = 8, p = 1, 256-bit salt, the same as Aegis) and, if you turn it on, by an Android Keystore key that needs a strong biometric match for every use and stops working when a fingerprint is added. Passwords need at least 8 characters.
- **Locking wipes the master key and your accounts from memory.** AuthCtrl locks after 1 minute away by default (as soon as you leave, after 5 or 15 minutes, 1 hour, or only on restart), and when the screen turns off (on by default).
- **Password reminder:** every two weeks (weekly, monthly or never) the lock screen asks for the password instead of the fingerprint.
- **Wrong passwords:** after 5 tries a wait of 30 seconds, doubling up to 15 minutes; restarts and clock changes don't skip it.
- **Forgot password:** it can't be recovered. The lock screen offers to delete the vault and start again, after confirming with the phone's screen lock.
- **No internet permission, at all** (nor network-state or Wi-Fi-state permissions); every build checks the APK for them. No Google libraries (checked on every build), no telemetry, no logging in release builds, and AuthCtrl is left out of Android's cloud backup and device transfer.
- The lock screen, the set-up screen and the QR codes are always kept out of screenshots and the recent-apps view. **Hide in screenshots** and **Hide in recent apps** cover the rest of the app; both are off by default, as in every Ctrl app.
- Other apps' floating windows are hidden over the lock screen and confirmations.
