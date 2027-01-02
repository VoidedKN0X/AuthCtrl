# Changelog

What changed in each AuthCtrl release. Every release on the [Releases page](https://github.com/VoidedKN0X/AuthCtrl/releases) also lists the exact changes in that build.

To publish a new version: bump `versionCode` and `versionName` in `app/build.gradle.kts`, add a section here, and push to `main`. Pushes without a version bump only build; they don't make a release.

## v0.2.11 (2027-01-01)

Checked before this release was published, without any accounts in the app, with builds that can't use the network and are shrunk like the released one, and without a crash. **On a Samsung Galaxy S9:** updated from 0.2.10, where a wrong password was refused and the right one opened the vault. Also there: the list for clearing copied codes, in six text sizes on its side and in three upright: opened, an entry tapped, scrolled to its last line and closed with Back. Not tried: real accounts and a real fingerprint.

### Fixed
- **A panel that fills almost the whole screen reacts to taps.** In two of the Ctrl apps, such a panel took no tap and didn't close with Back, with the phone on its side or with large text. AuthCtrl has the same kind of panel; a narrow strip above it stays free now.

## v0.2.10 (2026-12-31)

Checked before this release was published, with made-up accounts, without a crash of AuthCtrl.

On a Samsung Galaxy S9, with a build shrunk like the released one: the update from 0.2.9, where both accounts were kept and showed the right codes; a wrong password refused; a new password, and the fingerprint after it; a vault as 0.2.9 could leave it, saved under a wiped key, that 0.2.9 could no longer open and this version opened with the password and with the fingerprint; and AuthCtrl locking while a new password was being saved, in a copy that saves slowly on purpose: the old password still opened the vault, and the lock screen said so.

On an Android emulator: the lock screen with that sentence and "Wrong password" in German and French with text twice as large, upright and on its side with the keyboard open; the phone turned while a new password was being saved; the search on the Codes tab and in the list of account pictures; every field of an account and the settings after a new start; an encrypted Aegis file imported; and exports with and without a password, the first also opened outside the app.

For the fingerprint a stand-in was used, not a real finger.

**Not tried:** a real fingerprint, scanning a QR code with the camera, a phone whose storage is full, and a tablet or an unfolded phone.

### Fixed
- **Locking at the very moment AuthCtrl saves can no longer make the vault impossible to open.** Locking wipes the key from memory. If that happened while the entries were just being encrypted, they were saved under a wiped key, and then the right password no longer opened the vault. That moment is very short. It was found by reading the code, and shown in a test that saves and locks at the same time. Now every save uses its own copy of the key, and the new file is opened again before it takes the place of the old one.
- If this has happened to your vault, install this version over the old one and don't uninstall AuthCtrl: your password or your fingerprint opens the vault again, with all accounts.
- When AuthCtrl locks before a change is saved, nothing of that change is saved. That also goes for a new password: the old one stays. The lock screen then says which of the two counts.
- Turning the phone while a new password is being saved no longer leaves you without knowing whether it was.
- With the phone on its side, the question for a new password scrolls to its message, such as "Wrong password". It stood below what was in sight.
- An export made at the moment of locking is whole, or it fails. It could be empty.
- With the phone on its side and the keyboard open, a question with a field to type in shows the field, and its buttons can be scrolled to.
- With the phone on its side and the keyboard open, the word you type to search is in sight, on the Codes tab and in the list of account pictures. It stood behind the keyboard.

## v0.2.9 (2026-12-30)

Checked before this release was published, with made-up accounts, without a crash of this version. **On a Samsung Galaxy S9, with a test copy shrunk like the released one:** updated from 0.2.8 with six accounts: a wrong password was refused, the right one opened the vault and the codes were right, also after AuthCtrl had been ended. A backup made to do harm closed 0.2.8, right after the import and again at the next start; this version installed over it opened the vault, with all 14 accounts and their right codes, and importing such a backup in this version didn't close it. With eight accounts whose drawings are heavy, the codes stayed right and the phone wasn't kept busy. An account with a picture was imported, an icon pack was added, pictures were given to all accounts, and an export was written and imported into a new vault with another password. **On an Android emulator, with a test copy shrunk like the released one:** updated from 0.2.8 with fingerprint unlock on, with a made-up finger: a finger nobody had saved was refused, the right one opened the vault, and so did the password. **On an Android emulator, with a test build that isn't shrunk:** the pages, lists and questions the test could open, with the largest text, in German upright and on its side and in French upright; an account's menu down to "Delete"; and a picture chosen from an icon pack, searched and scrolled to the last one. **Not tried:** a real finger, and an update on other phones than these.

### Fixed
- **A backup made to do harm could close AuthCtrl for good.** A picture of an account can be a drawing (SVG), and some drawings make Android's part that shows them stop the whole app. On an Android emulator and on a Samsung Galaxy S9, a backup made for this closed 0.2.8 right after the import, and again when it was opened the next time. If that happens to you, install this version over it and don't uninstall AuthCtrl: the vault opens again with all accounts. AuthCtrl now looks at a drawing first and shows only simple ones; for the others you see the letter of the account. Nothing in your vault is changed or deleted. Only import files you trust: a backup like this can only come from someone who made it on purpose.
- Some other drawings kept the processor busy, even with AuthCtrl in the background. They aren't shown any more either.
- With large text, the two buttons of the note about backups stand below each other when there is no room beside each other. In French a word was broken in two.
- With large text or the phone on its side, the last rows of "Add account", of an account's menu and of the list for its picture can be reached. They were cut off, "Import from a file" for example.
- Names and explanations in lists get more lines before they are cut off.

## v0.2.8 (2026-12-30)

Checked before this release was published, with made-up accounts, with test copies shrunk like the released one, without a crash of AuthCtrl. **On a Samsung Galaxy S9:** updated from 0.2.7 with two accounts: a wrong password was refused, the right one opened both, also after AuthCtrl had been ended; "Forgot password?" could be read to its last letter and had whole buttons, in four languages, in normal and the largest text, upright and on its side; a backup was made and checked, with the new sentence; the status bar behind an open list followed a change between light and dark; the icon in the list of apps and on the home page, by day and by night, and in Android's themed icons. **On an Android emulator:** with a made-up finger, a second one was added in Android's settings while the lock screen was open: the message came, "Use fingerprint" was gone, and the password opened the vault. With fingerprint unlock turned on again, the button was back and the new finger opened it. **Not tried:** a real finger, and other home screens than the one of the test phone.

### Fixed
- After a finger is added on the phone, fingerprint unlock is turned off as before, and "Use fingerprint" goes away at the same moment. It stayed on the lock screen and did nothing.
- With large text, a question uses more of the screen and scrolls as a whole, also with the phone upright. So far it did that only on its side.
- While a list is open at the bottom of the screen, the letters of the status bar follow a change between light and dark.
- English: "It opens. Kind of file: Aegis." in place of "It opens: a Aegis file."
- The app's icon stands in the middle of the round shape that Android cuts out.

## v0.2.7 (2026-12-29)

Checked before this release was published, with made-up accounts, in test copies shrunk like the released ones, without internet permission as always, and without a crash. **On a Samsung Galaxy S9, "Forgot password?"** with automatic backup on: afterwards automatic backup was off, the folder forgotten and given back, and the backups in it unchanged, also after a new vault and an account were made. The same when AuthCtrl was ended right after the settings were reset (the old password still opened the vault, and "Forgot password?" could be done again) and right after the vault was deleted. When the settings couldn't be saved, nothing was deleted and the message was shown; with a damaged settings file it still finished. **With 0.2.6** the old settings were seen to stay. The deleted backup was seen in a test build of this version before its last change, not in 0.2.6 itself, where the order in the code is the same. **Last:** updating from 0.2.6 with two accounts; both stayed, a wrong password was refused, and the right one opened the vault, also after a restart. **On an Android emulator,** with its made-up fingerprint reader and the fingerprint's key as in the released app: a fingerprint turned on in 0.2.6 still opened the vault after the update; a finger nobody had saved was refused, and the password still worked. After another finger was added to the phone, AuthCtrl said so and asked for the password. "Forgot password?" kept the vault when the phone's screen lock wasn't given, and made a new one when it was. That question could be read to its last word in German, French and Dutch at the largest text with the phone on its side, and "Check a backup" was opened at the largest text, upright and on its side. **Not tried:** a real fingerprint sensor, a full phone, and Android itself ending AuthCtrl at such a moment (the test ended the app).

### Fixed
- **"Forgot password?" no longer leaves automatic backup on for the next vault.** Before, the old settings could stay. If AuthCtrl was closed at the wrong moment, the next vault was then backed up into the old vault's folder, and the oldest backup there was deleted. Now automatic backup is turned off and the folder forgotten before the vault is deleted. If that can't be saved, nothing is deleted and AuthCtrl says so. Backups you already have are not touched.
- With large text and the phone on its side, the words of a question can be scrolled. Before, their end was cut off. The question is also wider there. Long buttons no longer touch each other.

## v0.2.6 (2026-12-23)

Seen on a Galaxy S9 with the code of this version: importing a list with four broken links (no part of them is shown), updating from 0.2.4 with both test accounts kept, two new vaults that opened straight away, and a copied code gone from the clipboard 60 seconds after copying although Android had ended AuthCtrl. The other import formats are checked by automatic tests only. The countdown was looked at in four languages, light, large text and landscape on an earlier test build. Not tried: turning on the fingerprint right after creating the vault, TalkBack, and the setting names at the largest text size.

### Fixed
- **Importing could show a secret on screen.** When a file of otpauth links had a line AuthCtrl couldn't read, the list of problems showed the start of that line, which could be (part of) the account's secret. The list now says which line it was and what is wrong, never what the line holds: "Line 3: The link has no secret". The same goes for imports from other apps and for the message after scanning or opening a broken link. It was only shown on your own screen: AuthCtrl has no internet access and writes no log.
- **A damaged link with a secret in the place of the name** is refused; the secret would have become the account's name. If an imported account has a name that looks like a link, rename it.
- **Right after creating the vault, AuthCtrl could show its lock screen** instead of your codes, and it then didn't offer to turn on the fingerprint. The vault and its password were fine: the password you had just chosen opened it. If this happened to you, turn on fingerprint unlock in the Vault tab.
- **A copied code could stay on the clipboard** when Android ended AuthCtrl before the chosen time was over. Android now starts the clearing itself in that case. It can come later than the chosen time: 10 to 20 seconds in our tests, possibly longer on a busy phone.
- **First start:** TalkBack says whether "Also unlock with fingerprint" is on or off.
- **Largest text sizes:** the names of settings are no longer cut after two lines.

### Changed
- README: tapping the tab you are on (Codes or Vault) goes back to the top of its page.

## v0.2.4 (2026-12-22)

Checked on a test phone (Galaxy S9, Android 16): the update from 0.2.3 with a vault of 14 accounts (all kept), the code list measured frame by frame before and after, the two tabs, sideways.

### Fixed
- **The code list no longer stutters or drains the battery while it is open.** The countdown rings were redrawn five times a second, and every redraw also made the blurred tab bar blur again: on the test phone the open list kept a fifth of a processor core busy and every one of those frames took longer than the screen's refresh. The numbers, rings and codes now all change together once a second, on the second.
- **Turning the phone keeps the page as it was.** Sideways the app switches to the side bar, and the page started over: the list jumped to the top and a search you were typing was gone.
- **Side bar (sideways and tablets):** tab names have room at the sides.

### New
- **Tap the tab you are on to go back to the top** of the code list or the Vault page; in the side bar too.

## v0.2.3 (2026-12-16)

Checked on a test phone (Galaxy S9, Android 16) before this release: updating from 0.2.2 with a vault (accounts kept), the codes list in large text, landscape, light mode and Dutch, German and French, wrong passwords in the "confirm it's you" dialog, and frame timings of the codes list with an optimised build before and after.

### Security
- **Wrong passwords in the "confirm it's you" dialog now start the waiting time.** The dialog that asks for your password before an unencrypted export, a transfer by QR code or a password change counted wrong tries but never made you wait, so someone holding the unlocked app could keep guessing. From the fifth wrong try it now waits 30 seconds, doubling up to 15 minutes, exactly like the lock screen (and the two count together).

- **Release checks.** Every release build now also fails when the app would ask for a permission that isn't on its reviewed list, when one of its libraries has a known vulnerability, or when a logging call slips into the app. Releases are signed with APK Signature Scheme v3 next to v2, with the same key as before (it installs as a normal update); v3 is what would let the key be replaced one day without reinstalling.

### Fixed
- **The codes list no longer stutters.** Five times a second the whole list was worked out and drawn again just to move the countdown rings. Now only the rings are redrawn; a code is worked out once per period and the seconds once a second. On the test phone the work per tick on the main thread went from about 22 ms to under 10 ms (typically from 20 ms to 3 ms).
- **A code is never cut off.** With large text or an eight-digit code it gets smaller until it fits; names that are too long end in "…".

## v0.2.2 (2026-12-16)

Checked on phones with a debug build and made-up accounts before this release was published: creating the vault, adding accounts from otpauth:// links (also one opened before the vault existed), the codes list, the vault page, Back, the app being closed by Android in the background, large text and display size, landscape and every language.

### Fixed
- **Back tapped twice quickly** (for example on Settings or the profile page) no longer closes the main screen too: it used to leave an empty screen with only the tab bar until you switched tabs.
- **Switch explanations in Settings are never cut short.** With larger text or a longer translation they ended in "…" after three lines; they now show in full.

### Changed
- **Large text and display size:** every tab in the tab bar keeps its full size, and the selected tab shows its name only when it fits whole (otherwise just its icon). Empty and error messages keep clear of the tab bar and scroll when they don't fit.
- **Landscape:** screens keep clear of side navigation buttons and the camera cutout on phones that have them at the side.
- **Other apps' autofill** (a password manager) is no longer offered AuthCtrl's screens, so it doesn't propose to save the vault password, a secret key or a backup password as a login.

## v0.2.1 (2026-12-15)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Changed
- **The floating tab bar sits lower.** It is now 12 dp above the navigation bar instead of 28 dp, so it sits closer to the bottom edge and covers less of the screen. Everything that floats above it (buttons and pop-up messages) and the room left at the end of lists move down with it, so the gaps stay the same.

## v0.2.0 (2026-12-14)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### New
- **Icon packs.** Vault tab > Icon packs > Add an icon pack: pick a ZIP file in Aegis's icon pack format (for example the aegis-icons pack, downloaded in your browser; AuthCtrl itself still never goes online). Installed packs are listed with their number of icons and can be removed. SVG, PNG and JPEG icons are supported; SVG icons are drawn by the AndroidSVG library.
- **Pictures for accounts.** On the edit screen, tap **Picture**: icons from your packs that match the service name come first (Aegis's matching rule), you can search all icons, pick a PNG or JPEG from your phone (made at most 512 by 512 pixels, like Aegis), or go back to the letter tile. The picture is stored in the account exactly as Aegis stores it (picture, type and hash), so backups with pictures still open in Aegis, and removing a pack doesn't change accounts that already got a picture.
- **Suggested pictures:** new accounts (scanned or typed in) and imported accounts get the best match from your icon packs automatically (Settings: Vault tab > Icon packs > Suggest pictures, on by default; the import screen also has a switch). **Give pictures to all accounts** does the same for every account that has none yet.
- **Drag to reorder.** In your own order (no search or group filter), touch and hold an account and pick **Reorder by dragging**: every account gets a handle; touch and hold a handle and drag it to its new place, the list scrolls when you reach the top or bottom. Favourites stay on top. Move up and Move down are still in the menu.
- **More importers** (Vault tab > Import from a file, or the + button):
  - **FreeOTP** backups (FreeOTP 2's encrypted backup, with its password) and FreeOTP 1's `tokens.xml`.
  - **FreeOTP+** JSON exports.
  - **Bitwarden** unencrypted JSON and CSV exports: every login with a TOTP field (otpauth links, `steam://` links and bare secrets); folders become groups and favourites stay favourites. Password-protected Bitwarden exports aren't supported.
  - **Proton Authenticator** exports, plain and encrypted (Argon2id, built into AuthCtrl).
  - **Stratum (Authenticator Pro)** backups: plain JSON, encrypted (Argon2id) and the older encrypted format; categories become groups.
  - **Ente Auth** plain exports; its tags become groups.
- **Groups from 2FAS and andOTP:** 2FAS groups and andOTP tags now come along as AuthCtrl groups (an account with several andOTP tags gets several groups). The import screen shows each account's groups.
- **Export to Google Authenticator:** Vault tab > Export > Export to Google Authenticator shows transfer QR codes (10 accounts per code) that Google Authenticator's "Import accounts" scans. Only accounts Google Authenticator can handle go along (TOTP with a 30-second period or HOTP, 6 digits, SHA-1, the same rule as Aegis); the screen says how many were left out. It asks for your password or fingerprint first and is always kept out of screenshots.
- **Most used / recently used orders:** two new sort orders. Copying a code counts as using it. The counts stay on the phone (like Aegis, they're not in the vault or backups); touch and hold an account for **Reset usage count**.
- **Check a backup:** Vault tab > Import > Check a backup opens a backup or export file (with its password if it's encrypted) and tells what's in it and how many of its accounts are in your vault, without importing anything.
- **Copying options** (Settings > Codes): copy with a tap (default), a double tap, or only from the menu; **Leave after copying** goes back to the previous app right after a code is copied.
- **Tap to reveal** now has a choice of how long a revealed code stays visible (10 or 30 seconds, 1 or 2 minutes).
- **Highlight tapped account** (the others are dimmed until you tap it again) and **Pause tapped code** (a tapped account keeps showing the code it had, with a pause sign, until you tap it again). Both off by default, as in Aegis.
- **Show pictures** (off: only letter tiles), **Vibrate** (the buzz on copy and touch-and-hold) and **Search on open** switches.
- **No group** filter chip, for accounts that aren't in any group. Search now also finds accounts by the name of their groups.
- **Reminders** (Settings > Reminders, both on by default): a note on the Codes tab when the phone doesn't set its date and time automatically (codes depend on the clock), with a button to the phone's date settings; and a note when automatic backups are off and you changed accounts since your last backup or encrypted/plain export, with a button to the Vault tab.

### Changed
- **Automatic backups are checked:** after writing a backup AuthCtrl reads it back; it must be exactly what was written and open with the vault's key. A backup that doesn't is deleted again and shown as failed, so the older backups are kept.
- Account pictures are now drawn off the main thread and kept in a small memory cache that is emptied when AuthCtrl locks. SVG pictures (from Aegis or icon packs) are now shown instead of the letter tile.
- Added the AndroidSVG library (Cave Rock Software, Apache-2.0, no other dependencies, not from Google) to draw SVG icons. CI still checks that the APK has no Google library and no internet permission.
- README: the feature list, import list and "Not (yet) in AuthCtrl" are brought up to date, and a new Credits section about Aegis (AuthCtrl is independent of Aegis and not endorsed by it; it reads and writes Aegis's documented vault format and uses Aegis's code as a reference), and where the importer test files come from.

### Security
- Icon packs are checked before anything is unpacked: at most 64 MB, 20 000 files and 10 000 icons, 512 KB per icon and 128 MB in all; only the files `pack.json` lists are unpacked, and never outside the pack's own folder (paths with `..`, absolute paths and backslashes are refused). PNG and JPEG files must really be PNG or JPEG.
- SVG icons (from packs and from imported vaults) are only drawn when they contain no DOCTYPE or entity declarations, no scripts, no event handlers, no `foreignObject`, and no links or `url(...)` to anything outside the file itself; anything else shows the letter tile.
- FreeOTP 2 backups are read without Java deserialization: only the exact layout of a map of strings is accepted. FreeOTP 1 files with DOCTYPE or entity declarations are refused.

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
