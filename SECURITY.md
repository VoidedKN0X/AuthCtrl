# Security policy

Thank you for helping keep AuthCtrl and its users safe.

## Reporting a problem

**Please don't report security problems in a public issue.** Report them privately instead:

1. Go to the [Security tab](https://github.com/VoidedKN0X/AuthCtrl/security) of this repo.
2. Click **Report a vulnerability** and describe what you found, how to reproduce it, and which version of AuthCtrl you used.

Only the maintainer can see the report. I'll reply as soon as I can, work on a fix, and credit you in the changelog if you'd like.

## Supported versions

Only the latest release gets security fixes. Please update before reporting, and check the [changelog](CHANGELOG.md) to see whether it's already fixed.

## What counts

AuthCtrl has no server and no internet permission: everything stays on your phone. So these count:

- Any way to get a secret, a code or the vault's contents out of AuthCtrl without the password or fingerprint
- Weaknesses in the vault encryption (AES-256-GCM, the scrypt password slot, the Keystore fingerprint slot) or in how keys are kept in memory
- Ways around the lock screen, the password reminder, the wrong-password wait or the extra check before secrets are shown
- Secrets ending up somewhere they shouldn't: logs, the clipboard after it should be cleared, screenshots of the lock screen or QR codes, Android's backups, a file you didn't ask for
- A crafted file, QR code or link that makes AuthCtrl crash, hang, use huge amounts of memory, or add or change accounts without you confirming
- Another app on the phone being able to read AuthCtrl's data or make AuthCtrl do something you didn't ask for
- Anything that lets someone run code or read files they shouldn't

## How releases are protected

Every release is built from this repo by GitHub Actions and signed with the same release key. Its SHA-256 certificate fingerprint is:

```
95:EA:1E:8B:DB:EC:EE:FF:C4:88:1C:AB:37:9E:1B:86:8A:44:F3:78:71:E6:16:7C:7B:58:E1:AD:73:B1:13:F3
```

The key never meets the build: the job that runs Gradle (and with it every plugin and library) has no secrets and produces an unsigned APK. A separate job that checks out nothing and runs no build code signs that APK, then refuses to pass it on unless it is signed by exactly this certificate and its contents are unchanged.

The [CtrlF-Droid repo](https://voidedkn0x.github.io/CtrlF-Droid/) only accepts APKs signed with this key.
