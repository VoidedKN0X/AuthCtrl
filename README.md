# AuthCtrl

**An offline two-factor authenticator: your sign-in codes in an encrypted vault that never leaves your phone.**

[![Latest release](https://img.shields.io/github/v/release/VoidedKN0X/AuthCtrl?label=download)](https://github.com/VoidedKN0X/AuthCtrl/releases/latest) ![Android 15+](https://img.shields.io/badge/Android-15%2B-3DDC84?logo=android&logoColor=white) [![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE) ![Telemetry-free](https://img.shields.io/badge/telemetry-none-brightgreen) ![Offline](https://img.shields.io/badge/internet-none-brightgreen) [![Sponsor](https://img.shields.io/badge/sponsor-GitHub-ea4aaa?logo=githubsponsors&logoColor=white)](https://github.com/sponsors/VoidedKN0X)

AuthCtrl makes the six-digit codes websites ask for when you sign in with two-factor authentication (2FA). Scan the QR code a site shows, and AuthCtrl keeps the account in a vault encrypted with your password, with optional fingerprint unlock. It has no internet permission at all, backs up to a folder you choose, and reads and writes the same vault format as [Aegis](https://github.com/beemdevelopment/Aegis), so you can move between the two whenever you like.

Part of the [Ctrl series](#the-ctrl-series) by VKNXWorks.

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/VoidedKN0X/AuthCtrl"><img src=".github/assets/badge_obtainium.png" alt="Get it on Obtainium" height="80"></a> <a href="https://voidedkn0x.github.io/CtrlF-Droid/"><img src=".github/assets/badge_ctrlf-droid.png" alt="Get it from our F-Droid repo" height="80"></a>

## Screenshots

<p>
<img src=".github/assets/screenshots/1-codes.png" width="200" alt="Codes">
<img src=".github/assets/screenshots/2-new-account.png" width="200" alt="New account">
<img src=".github/assets/screenshots/3-vault.png" width="200" alt="Vault">
<img src=".github/assets/screenshots/4-codes-light.png" width="200" alt="Codes light">
</p>

## Features

- **Works fully offline.** AuthCtrl doesn't have the internet permission and never goes online. Your secrets stay on the phone, encrypted
- **Every common code type:** TOTP (time-based; SHA-1, SHA-256 or SHA-512, 6 to 8 digits, any period), HOTP (counter-based, with a button for the next code), Steam Guard, Yandex Key and mOTP
- **The code list:** service, account, the current code with a countdown ring, tap to copy (or double-tap, or only from the menu). Search (service, account, note or group), groups (and a "No group" filter), favourites on top, seven sort orders including **most used** and **recently used**, or your own order: **drag to reorder**, or Move up and Move down. Optional: **tap to reveal** (codes show as dots until tapped, for 10 seconds to 2 minutes), **show the next code**, codes split in two (`123 456`), **highlight** the tapped account, **pause** the tapped code, **leave after copying**
- **Copying is careful:** copied codes are marked as sensitive, so Android hides them in clipboard previews, and they're cleared from the clipboard after 30 seconds (or the time you choose)
- **Short vibrations** when a code is copied or an account is held. The setting **Vibrate** turns those two off. Tabs and switches tick through Android's own touch feedback, which has its setting in Android
- **Add accounts** by scanning a QR code with the camera, from a screenshot or photo, by typing the secret in, or by tapping an `otpauth://` link. Every scanned account is shown for you to check before it's saved
- **Import** from **Aegis** (plain and encrypted), **2FAS** (`.2fas`, plain and encrypted, with its groups), **andOTP** (plain and encrypted, tags become groups), **FreeOTP** (encrypted FreeOTP 2 backups and FreeOTP 1's `tokens.xml`), **FreeOTP+**, **Bitwarden** (unencrypted JSON or CSV; folders become groups), **Proton Authenticator** (plain and encrypted), **Stratum / Authenticator Pro** (plain and encrypted backups; categories become groups), **Ente Auth** (plain export; tags become groups) and **Google Authenticator** (its "Transfer accounts" QR codes), plus text files with `otpauth://` links. Accounts you already have start unticked
- **Encrypted vault:** AES-256-GCM, unlocked with your password and optionally your fingerprint. Details under [Security](#security)
- **Automatic encrypted backups** to a folder you pick: after every change or once a day, keeping the last 10 (or 3 to 50). Each backup is a complete vault in the Aegis format, read back and checked after it's written. **Check a backup** tells whether a backup file opens and what's in it, without importing. A reminder shows when backups are off and changes aren't backed up yet
- **Export** an encrypted file, or (after a clear warning and your password) a plain file or a list of `otpauth://` links. **Show as QR code** moves one account, or all of them, to another phone. **Export to Google Authenticator** shows its transfer QR codes, 10 accounts per code
- **Edit and delete:** service, account, secret, type and settings, groups, favourite and a note. Delete means deleted: there is no bin
- **Pictures and icon packs:** add icon packs in Aegis's format (for example [aegis-icons](https://github.com/aegis-icons/aegis-icons), a ZIP file you download yourself) and AuthCtrl suggests a picture for each account by its service name; or pick a picture from your phone. Pictures are stored the way Aegis stores them, so they survive a trip to Aegis and back. Without a picture, an account shows its first letter on a coloured tile
- **Clock warning:** a note when your phone doesn't set its time automatically, because codes depend on the exact time
- **English, Dutch, French and German**, following your phone's language
- **Ctrl Tonal look**, shared by every Ctrl app: dark and light, following your phone's dark theme setting, one accent colour per app (or your wallpaper's) and your phone's own font

## Requirements

- Android 15 or newer, on a 64-bit ARM phone (nearly every phone from the last several years)
- **Google-free and de-Googled:** no Google Play services, Firebase, ML Kit or other Google libraries, and the app never contacts Google. QR codes are read on the phone by the open-source [zxing-cpp](https://github.com/zxing-cpp/zxing-cpp) decoder. It works the same on de-Googled phones (GrapheneOS, CalyxOS, /e/OS, LineageOS without Google apps). The only library with a Google name in the app is `com.google.guava:listenablefuture`, a single Java interface the camera library (CameraX) is written against; it contains no code that runs and nothing from Google's services.

## Install

1. Open the [latest release](https://github.com/VoidedKN0X/AuthCtrl/releases/latest) on your phone, scroll down to **Assets** and tap the file that ends in `.apk` (for example `AuthCtrl-v0.1.0.apk`). The "Source code" zip and tar.gz files are not the app; you don't need them.
2. Open it on your phone. Android may ask you to allow installing apps from your browser or file manager.
3. Updates install over the old version. Your vault and settings are kept.

**Automatic updates:** on your phone, tap one of the buttons above.

- **Obtainium:** install [Obtainium](https://github.com/ImranR98/Obtainium) first. The button adds AuthCtrl and installs every new release for you.
- **F-Droid:** adds the [CtrlF-Droid repo](https://voidedkn0x.github.io/CtrlF-Droid/) to F-Droid, Droid-ify or Neo Store, with every Ctrl app and automatic updates.

If the Obtainium button doesn't open the app, add `https://github.com/VoidedKN0X/AuthCtrl` in Obtainium by hand.

## Is it safe to install?

- **Open source.** All of AuthCtrl's code is in this repo, under the GPL-3.0 licence. Anyone can read it. The code generation, scrypt, the vault format and every importer are covered by unit tests (RFC 4226, 6238 and 7914 test vectors and sample files from the Aegis project) that run on every build.
- **Built by GitHub, not on a personal computer.** Every release on the Releases page is built by [the build workflow](.github/workflows/build.yml) on GitHub Actions, straight from the code in this repo. Each build also checks that the app has no network permission and no Google libraries. The signing key is kept away from the build: one job builds the APK without any secrets, and a separate job that runs no code from this repo signs it and checks the signature against the fingerprint below.
- **Always signed with the same key.** Android refuses to install an update signed with a different key over AuthCtrl, and the CtrlF-Droid repo only accepts APKs signed with this key. The SHA-256 fingerprint of AuthCtrl's signing certificate is:

  ```
  95:EA:1E:8B:DB:EC:EE:FF:C4:88:1C:AB:37:9E:1B:86:8A:44:F3:78:71:E6:16:7C:7B:58:E1:AD:73:B1:13:F3
  ```

  Advanced users can check it with [AppVerifier](https://github.com/soupslurpr/AppVerifier).

**Check a download.** Every release is built and published by GitHub Actions, never on a personal computer:

- The release notes end with the APK's **SHA-256** checksum. Compare it with `sha256sum AuthCtrl-vX.Y.Z.apk` (or `Get-FileHash` on Windows).
- Each release APK has a signed **build provenance attestation**. With the [GitHub CLI](https://cli.github.com/), `gh attestation verify AuthCtrl-vX.Y.Z.apk -R VoidedKN0X/AuthCtrl` proves it was built by this repo's workflow from the tagged commit.
- The signing-certificate fingerprint above stays the same for every release.

**Permissions.** AuthCtrl has **no internet permission** (and no network-state permission): it can't go online at all.

| Permission | What AuthCtrl uses it for |
| --- | --- |
| Camera | Scanning QR codes, only while the scanner is open. Frames stay in memory and are never saved. Asked for the first time you scan. |
| Use biometric hardware | Optional fingerprint unlock of the vault. |
| App-internal broadcasts (`com.vknxworks.authctrl.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`) | Added by AndroidX so that only AuthCtrl itself can send to its own internal receivers. It isn't something you grant and gives no access to anything. |
| Hide other apps' floating windows | While the lock screen or a confirmation is showing, other apps' floating windows are hidden over it. No prompt. |

No storage permission: files and the backup folder are picked with Android's own file picker, which gives AuthCtrl only what you pick. No contacts, phone, location or notification permission.

## Getting started

1. **Choose a password** of at least 8 characters, and turn on fingerprint unlock if you like. **Write the password down somewhere safe: it can't be recovered.**
2. **Moving from another app?** On the **Vault** tab, tap **Import from a file** and pick the export of Aegis, 2FAS, andOTP, FreeOTP, FreeOTP+, Bitwarden, Proton Authenticator, Stratum or Ente Auth, or **Scan a Google Authenticator export**.
3. **Adding an account:** tap **+** on the Codes tab, scan the QR code the website shows, check the name and tap **Add account**. Then type the code AuthCtrl shows into the website to finish turning on 2FA there.
4. **Set up backups:** on the Vault tab, tap **Backup folder** and pick a folder (ideally one that is itself backed up or synced). AuthCtrl writes an encrypted backup there after every change.

Touch and hold an account for copy, edit, favourite, move (or **Reorder by dragging**), reset usage count, QR code and delete. For pictures, add an icon pack on the Vault tab (**Icon packs**), then tap **Picture** on an account's edit screen. Settings and About are behind your profile picture at the top right of every tab.

Tap the tab you are on (Codes or Vault) to go back to the top of its page; the side rail in landscape does the same.

**Moving from Aegis:** import its export (plain or encrypted) on the Vault tab. **Going back to Aegis:** in Aegis, import an AuthCtrl backup or export as an "Aegis" file; it opens with your AuthCtrl password.

## Privacy

**Telemetry-free.** AuthCtrl has no analytics, crash reporting, usage stats or tracking of any kind. It has **no internet permission**, works fully offline and never connects to the internet.

- Your accounts stay in the encrypted vault on the phone. AuthCtrl is left out of Android's cloud backup and its phone-to-phone transfer: use its own encrypted backups instead.
- Website pictures (icons) are never downloaded by AuthCtrl: they come from icon packs you add yourself, pictures you pick, or an Aegis import. Icon packs are checked before they're unpacked (sizes, number of files, no paths outside the pack's folder), and SVG icons are only drawn when they have no scripts and no links to anything outside the file.
- Usage counts for the "most used" and "recently used" orders stay in AuthCtrl's private storage (account IDs and numbers only), like Aegis keeps them; they're not in backups.
- The Support, Report a bug, Source code and Licence links on the You page open in your browser, only when you tap them.

## Security

- **The vault is always encrypted** with AES-256-GCM under a random 256-bit master key. The master key is stored only wrapped ("slots", as in Aegis and LUKS): once by a key made from your password with **scrypt** (N = 2^15, r = 8, p = 1, a random 256-bit salt; the same parameters as Aegis), and, if you turn it on, once by a key in the phone's secure hardware (Android Keystore) that only works right after a **strong biometric** match and stops working when a fingerprint is added to the phone.
- **Locked means locked:** while AuthCtrl is locked, the master key and your accounts are wiped from memory. Nothing of the app is shown behind the lock screen.
- **Lock again:** as soon as you leave the app by default (or after 1, 5 or 15 minutes, 1 hour, or only on restart), and whenever the screen turns off (a setting, on by default).
- **Password reminder:** every two weeks by default (or weekly, monthly, never) the lock screen asks for your password instead of the fingerprint, so you don't forget it.
- **Wrong passwords:** after 5 tries you wait 30 seconds, doubling up to 15 minutes. Restarting the app or the phone, or changing the clock, doesn't skip the wait.
- **Forgot your password?** It can't be recovered, by anyone. The lock screen offers to delete the vault and start again, after confirming with your phone's screen lock. Your backups stay in their folder but need the old password too.
- **Showing secrets** (an account as a QR code, a plain export) asks for your password or fingerprint again. QR codes and the lock screen are always kept out of screenshots and the recent-apps view.
- **Hide in screenshots** is on by default in AuthCtrl, so your codes stay out of screenshots, screen recordings and the recent-apps preview. **Hide in recent apps** (a blank card in Recents) is off by default. Both are under **Settings > Privacy and security**.

Found a security problem? Please don't open a public issue: [report it privately](https://github.com/VoidedKN0X/AuthCtrl/security/advisories/new). [SECURITY.md](SECURITY.md) says what counts, which versions get fixes and how releases are built and protected.

## Not (yet) in AuthCtrl

- **Widgets and Quick Settings tiles:** none, on purpose (every Ctrl app dropped them).
- **Autofill, cloud sync or anything online:** AuthCtrl has no internet permission and keeps it that way.
- **Importers without test files:** Authy, Microsoft Authenticator, Duo, Battle.net, Steam, TOTP Authenticator, WinAuth, Authenticator Plus and app databases that need root aren't supported; password-protected Bitwarden exports and encrypted Ente Auth exports aren't either. Most apps can export to Aegis's format or to `otpauth://` links, which AuthCtrl reads.
- From Aegis: multi-select actions (several accounts at once), the compact and tile list views, the panic trigger, and the PIN keyboard aren't in AuthCtrl.

## How AuthCtrl is made

AuthCtrl is a one-person project by VoidedKN0X (VKNXWorks). Much of the code is written with the help of AI (Claude, by Anthropic). I decide what the app does, review the changes and use the app myself. Every change is listed in the [changelog](CHANGELOG.md), and you can read every line of code here. The vault format and the code algorithms follow Aegis's documentation and its GPL-3.0 source; AuthCtrl's code is its own.

## Build from source

You need [Android Studio](https://developer.android.com/studio), or JDK 17 and the Android SDK.

1. Clone the repo:
   ```bash
   git clone https://github.com/VoidedKN0X/AuthCtrl.git
   cd AuthCtrl
   ```
2. Build the app and run the tests:
   ```bash
   ./gradlew assembleDebug testDebugUnitTest
   ```
   On Windows, use `gradlew.bat assembleDebug testDebugUnitTest`.
3. The APK is in `app/build/outputs/apk/debug/`. Copy it to your phone and install it.

Or open the folder in Android Studio and press **Run** with your phone connected.

**Dependency verification.** Every library and build plugin download is checked against the sha256 checksums in `gradle/verification-metadata.xml`, and the build fails on any mismatch. When you change a dependency, a plugin or the Gradle version, run the **Dependency verification metadata** workflow (Actions tab, *Run workflow*), check the diff of the file it prints and commit it in the same push.

## Credits

AuthCtrl is an independent app by VKNXWorks. It is **not affiliated with or endorsed by Aegis Authenticator or Beem Development**. "Aegis" is their name; AuthCtrl doesn't use Aegis's logo or icons, and no icon pack is included in the app.

- AuthCtrl reads and writes the [Aegis vault format](https://github.com/beemdevelopment/Aegis/blob/master/docs/vault.md) as documented by Aegis, for compatibility, and uses the same scrypt parameters for the vault password.
- [Aegis](https://github.com/beemdevelopment/Aegis) (GPL-3.0, Copyright (C) Beem Development) was used as a reference for the file formats of the importers, the icon pack format and its matching rule, the icon hash, and how features behave. Where AuthCtrl's code follows Aegis's code closely (the importers, and the parser for FreeOTP 2 backups, which is ported from Aegis's), the source file says so in a header comment. AuthCtrl is GPL-3.0 as well.
- The importer test files come from Aegis's and Stratum's test data (both GPL-3.0); see [the test files' README](app/src/test/resources/importers/README.md). [Stratum](https://github.com/stratumauth/app) was also the reference for Bitwarden folders and Stratum categories.
- SVG icons are drawn by [AndroidSVG](https://github.com/BigBadaboom/androidsvg) (Apache-2.0); QR codes are read by [zxing-cpp](https://github.com/zxing-cpp/zxing-cpp) (Apache-2.0) and drawn by [Project Nayuki's QR code generator](https://github.com/nayuki/QR-Code-generator) (MIT).
- Argon2id and BLAKE2b (for Proton Authenticator and Stratum's encrypted exports) are written from RFC 9106 and RFC 7693.

## Support the project

AuthCtrl is free and open source. If it's useful to you, you can support development on [GitHub Sponsors](https://github.com/sponsors/VoidedKN0X). In the app, tap your profile picture: **About** at the bottom of the You page has **Support AuthCtrl** and **Report a bug**, which opens the [issue tracker](https://github.com/VoidedKN0X/AuthCtrl/issues). Please report bugs and ideas with the [bug report and feature request forms](https://github.com/VoidedKN0X/AuthCtrl/issues/new/choose). Starring the repo helps too.

## The Ctrl series

Native apps for self-hosted services and everyday tools, all with the same design. Most of them exist for Android and for Linux phones (postmarketOS / Phosh). The Android apps install from their Releases page or the [CtrlF-Droid](https://github.com/VoidedKN0X/CtrlF-Droid) F-Droid repo, the Linux apps with apk from the [Ctrl apk repository](https://github.com/VoidedKN0X/ctrl-apk).

| App | What it's for | Android | Linux |
| --- | --- | --- | --- |
| AdCtrl | Control your AdGuard Home DNS server | [AdCtrl](https://github.com/VoidedKN0X/AdCtrl) | [AdCtrl-Linux](https://github.com/VoidedKN0X/AdCtrl-Linux) |
| ArrCtrl | Radarr, Sonarr, Prowlarr, Bazarr, qBittorrent, autobrr and Cleanuparr in one app | [ArrCtrl](https://github.com/VoidedKN0X/ArrCtrl) | [ArrCtrl-Linux](https://github.com/VoidedKN0X/ArrCtrl-Linux) |
| AskCtrl | Chat with Claude, OpenAI and your own AI servers, with your own keys | [AskCtrl](https://github.com/VoidedKN0X/AskCtrl) | [AskCtrl-Linux](https://github.com/VoidedKN0X/AskCtrl-Linux) |
| **AuthCtrl** (this app) | Offline two-factor authenticator with an encrypted vault | [AuthCtrl](https://github.com/VoidedKN0X/AuthCtrl) | [AuthCtrl-Linux](https://github.com/VoidedKN0X/AuthCtrl-Linux) |
| BeamCtrl | TV remote for phones with an IR blaster | [BeamCtrl](https://github.com/VoidedKN0X/BeamCtrl) | – |
| BinCtrl | Waste collection calendar for Belgium, with reminders | [BinCtrl](https://github.com/VoidedKN0X/BinCtrl) | [BinCtrl-Linux](https://github.com/VoidedKN0X/BinCtrl-Linux) |
| CallCtrl | Phone app: dialer, call history and in-call screen | [CallCtrl](https://github.com/VoidedKN0X/CallCtrl) | – |
| CameraCtrl | Private camera with RAW (DNG) on every lens | [CameraCtrl](https://github.com/VoidedKN0X/CameraCtrl) | [CameraCtrl-Linux](https://github.com/VoidedKN0X/CameraCtrl-Linux) |
| ChatCtrl | Matrix chat client for matrix.org and self-hosted Synapse | [ChatCtrl](https://github.com/VoidedKN0X/ChatCtrl) | [ChatCtrl-Linux](https://github.com/VoidedKN0X/ChatCtrl-Linux) |
| ClockCtrl | Alarms, timers, stopwatch and world clock | [ClockCtrl](https://github.com/VoidedKN0X/ClockCtrl) | [ClockCtrl-Linux](https://github.com/VoidedKN0X/ClockCtrl-Linux) |
| ContactCtrl | Contacts: browse, edit, import and export | [ContactCtrl](https://github.com/VoidedKN0X/ContactCtrl) | – |
| CordCtrl | Unofficial, native Discord client | [CordCtrl](https://github.com/VoidedKN0X/CordCtrl) | [CordCtrl-Linux](https://github.com/VoidedKN0X/CordCtrl-Linux) |
| CraftyCtrl | Manage Minecraft servers on Crafty Controller | [CraftyCtrl](https://github.com/VoidedKN0X/CraftyCtrl) | [CraftyCtrl-Linux](https://github.com/VoidedKN0X/CraftyCtrl-Linux) |
| DateCtrl | Calendar for the calendars on your phone and your accounts | [DateCtrl](https://github.com/VoidedKN0X/DateCtrl) | [DateCtrl-Linux](https://github.com/VoidedKN0X/DateCtrl-Linux) |
| DiagCtrl | Offline phone tests and reports | [DiagCtrl](https://github.com/VoidedKN0X/DiagCtrl) | – |
| DocCtrl | Private, offline viewer for PDFs, e-books and comics | [DocCtrl](https://github.com/VoidedKN0X/DocCtrl) | [DocCtrl-Linux](https://github.com/VoidedKN0X/DocCtrl-Linux) |
| FilesCtrl | File manager with NFS, SMB, SFTP, FTP and WebDAV | [FilesCtrl](https://github.com/VoidedKN0X/FilesCtrl) | [FilesCtrl-Linux](https://github.com/VoidedKN0X/FilesCtrl-Linux) |
| FluxCtrl | Native Fluxer chat client with voice and video calls | [FluxCtrl](https://github.com/VoidedKN0X/FluxCtrl) | [FluxCtrl-Linux](https://github.com/VoidedKN0X/FluxCtrl-Linux) |
| FrigateCtrl | Watch and review your Frigate NVR cameras | [FrigateCtrl](https://github.com/VoidedKN0X/FrigateCtrl) | [FrigateCtrl-Linux](https://github.com/VoidedKN0X/FrigateCtrl-Linux) |
| GalleryCtrl | Private, offline gallery with an encrypted vault | [GalleryCtrl](https://github.com/VoidedKN0X/GalleryCtrl) | [GalleryCtrl-Linux](https://github.com/VoidedKN0X/GalleryCtrl-Linux) |
| HomeCtrl | Native app for your Home Assistant | [HomeCtrl](https://github.com/VoidedKN0X/HomeCtrl) | [HomeCtrl-Linux](https://github.com/VoidedKN0X/HomeCtrl-Linux) |
| ImmichCtrl | Photos and backup for your Immich server | [ImmichCtrl](https://github.com/VoidedKN0X/ImmichCtrl) | [ImmichCtrl-Linux](https://github.com/VoidedKN0X/ImmichCtrl-Linux) |
| JellyCtrl | Movies, shows, music and Live TV from Jellyfin | [JellyCtrl](https://github.com/VoidedKN0X/JellyCtrl) | [JellyCtrl-Linux](https://github.com/VoidedKN0X/JellyCtrl-Linux) |
| LijnCtrl | Live De Lijn bus and tram departures | [LijnCtrl](https://github.com/VoidedKN0X/LijnCtrl) | [LijnCtrl-Linux](https://github.com/VoidedKN0X/LijnCtrl-Linux) |
| LinkCtrl | Connect your phone and computer (KDE Connect) | [LinkCtrl](https://github.com/VoidedKN0X/LinkCtrl) | [LinkCtrl-Linux](https://github.com/VoidedKN0X/LinkCtrl-Linux) |
| LumenCtrl | Private, offline photo and video editor | [LumenCtrl](https://github.com/VoidedKN0X/LumenCtrl) | [LumenCtrl-Linux](https://github.com/VoidedKN0X/LumenCtrl-Linux) |
| MailCtrl | Email for Gmail and Proton Mail | [MailCtrl](https://github.com/VoidedKN0X/MailCtrl) | [MailCtrl-Linux](https://github.com/VoidedKN0X/MailCtrl-Linux) |
| MapsCtrl | Private, offline maps and navigation | [MapsCtrl](https://github.com/VoidedKN0X/MapsCtrl) | [MapsCtrl-Linux](https://github.com/VoidedKN0X/MapsCtrl-Linux) |
| MemoCtrl | Notes on your Memos server | [MemoCtrl](https://github.com/VoidedKN0X/MemoCtrl) | [MemoCtrl-Linux](https://github.com/VoidedKN0X/MemoCtrl-Linux) |
| NaviCtrl | Music player for Navidrome servers | [NaviCtrl](https://github.com/VoidedKN0X/NaviCtrl) | [NaviCtrl-Linux](https://github.com/VoidedKN0X/NaviCtrl-Linux) |
| NtfyCtrl | Shared ntfy push service for the Ctrl apps, with topics and history | – | [NtfyCtrl-Linux](https://github.com/VoidedKN0X/NtfyCtrl-Linux) |
| PaperCtrl | Scan and browse documents on Paperless-ngx | [PaperCtrl](https://github.com/VoidedKN0X/PaperCtrl) | [PaperCtrl-Linux](https://github.com/VoidedKN0X/PaperCtrl-Linux) |
| PrintCtrl | Bambu Lab printers through Bambuddy, and Spoolman spools | [PrintCtrl](https://github.com/VoidedKN0X/PrintCtrl) | [PrintCtrl-Linux](https://github.com/VoidedKN0X/PrintCtrl-Linux) |
| ProxCtrl | Manage your Proxmox VE server | [ProxCtrl](https://github.com/VoidedKN0X/ProxCtrl) | [ProxCtrl-Linux](https://github.com/VoidedKN0X/ProxCtrl-Linux) |
| RecorderCtrl | Private, offline voice recorder | [RecorderCtrl](https://github.com/VoidedKN0X/RecorderCtrl) | [RecorderCtrl-Linux](https://github.com/VoidedKN0X/RecorderCtrl-Linux) |
| ReelCtrl | Video and music player for the files on your phone and network streams | [ReelCtrl](https://github.com/VoidedKN0X/ReelCtrl) | [ReelCtrl-Linux](https://github.com/VoidedKN0X/ReelCtrl-Linux) |
| RideCtrl | Offline maintenance, fuel and mod log for your vehicles | [RideCtrl](https://github.com/VoidedKN0X/RideCtrl) | [RideCtrl-Linux](https://github.com/VoidedKN0X/RideCtrl-Linux) |
| SeerrCtrl | Request movies and shows on Seerr / Jellyseerr | [SeerrCtrl](https://github.com/VoidedKN0X/SeerrCtrl) | [SeerrCtrl-Linux](https://github.com/VoidedKN0X/SeerrCtrl-Linux) |
| SendCtrl | Send files and text to nearby devices with LocalSend | [SendCtrl](https://github.com/VoidedKN0X/SendCtrl) | [SendCtrl-Linux](https://github.com/VoidedKN0X/SendCtrl-Linux) |
| ShutterCtrl | Remote control and photo transfer for Canon cameras | [ShutterCtrl](https://github.com/VoidedKN0X/ShutterCtrl) | – |
| SkyCtrl | Weather, air quality, pollen and warnings for your places | [SkyCtrl](https://github.com/VoidedKN0X/SkyCtrl) | [SkyCtrl-Linux](https://github.com/VoidedKN0X/SkyCtrl-Linux) |
| SoundCtrl | JBL headphones and speakers, without the account | [SoundCtrl](https://github.com/VoidedKN0X/SoundCtrl) | – |
| SumCtrl | Offline calculator, unit converter and work tools | [SumCtrl](https://github.com/VoidedKN0X/SumCtrl) | [SumCtrl-Linux](https://github.com/VoidedKN0X/SumCtrl-Linux) |
| SynapseCtrl | Administer your Matrix Synapse server | [SynapseCtrl](https://github.com/VoidedKN0X/SynapseCtrl) | [SynapseCtrl-Linux](https://github.com/VoidedKN0X/SynapseCtrl-Linux) |
| TalkCtrl | Cardo intercom settings, radio and updates | [TalkCtrl](https://github.com/VoidedKN0X/TalkCtrl) | – |
| TapoCtrl | Tapo plugs, bulbs and cameras on your home network | [TapoCtrl](https://github.com/VoidedKN0X/TapoCtrl) | [TapoCtrl-Linux](https://github.com/VoidedKN0X/TapoCtrl-Linux) |
| TextCtrl | Private SMS and MMS messaging | [TextCtrl](https://github.com/VoidedKN0X/TextCtrl) | – |
| TrueCtrl | Monitor and manage your TrueNAS server | [TrueCtrl](https://github.com/VoidedKN0X/TrueCtrl) | [TrueCtrl-Linux](https://github.com/VoidedKN0X/TrueCtrl-Linux) |
| TubeCtrl | YouTube without ads, with SponsorBlock, Return YouTube Dislike and DeArrow | [TubeCtrl](https://github.com/VoidedKN0X/TubeCtrl) | [TubeCtrl-Linux](https://github.com/VoidedKN0X/TubeCtrl-Linux) |
| VaultCtrl | Bitwarden and Vaultwarden password manager | [VaultCtrl](https://github.com/VoidedKN0X/VaultCtrl) | [VaultCtrl-Linux](https://github.com/VoidedKN0X/VaultCtrl-Linux) |
| WakeCtrl | Keep the screen awake, per app or while charging | [WakeCtrl](https://github.com/VoidedKN0X/WakeCtrl) | – |
| WrtCtrl | Manage your OpenWrt router | [WrtCtrl](https://github.com/VoidedKN0X/WrtCtrl) | [WrtCtrl-Linux](https://github.com/VoidedKN0X/WrtCtrl-Linux) |

## License

AuthCtrl is licensed under the [GNU General Public License v3.0](LICENSE). © VKNXWorks
