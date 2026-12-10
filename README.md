# Screen Lock

A tiny Android app (around 20 KB) that turns the screen off as soon as you tap its icon.

## How it works

Each tap tries these in order and stops at the first that works:

1. **Root** (`su`)
2. **Shizuku** `newProcess`
3. **Shizuku** `UserService`
4. **Accessibility** lock-screen action (Android 9 or newer)

Sui is supported as well as Shizuku.

## Shortcuts

- **Quick Settings tile:** edit your Quick Settings panel and drag **Screen Lock** in.
  On the lock screen, the tile turns the screen off without asking you to unlock.
- **Widget:** add the **Screen Lock** widget to your home screen and resize it. It is fully transparent, so be mindful of where you put it.

## Setup

- **Root:** allow Screen Lock when your root manager asks. Some managers never ask, so enable it there.
- **Shizuku:** start Shizuku and allow the permission request. If you deny it, the app may not ask again. To use Shizuku later, allow the app inside Shizuku or clear the app's storage.
- **Accessibility:** if nothing else works, the app opens Accessibility settings. Enable **Screen Lock**, then tap the icon again. For a sideloaded APK on Android 13 or newer, you may first need **Allow restricted settings** on the app's info page.

The accessibility service is only used to lock the screen. It does not read screen content.

## Install / Update

In order to keep the app size small, no update checker has been built into the app. It is recommended that you add it to Obtainium for easy installation and automatic updates.

## Building

Open **Actions → Build APK → Run workflow**. Nothing builds on push or merge. The signed APK appears under the run's artifacts as:

```
ScreenLock-v1.0.0-1-universal.apk
```

- `1.0.0` is the version, taken from the `VERSION` file.
- `1` is the build number, taken from the GitHub run number. It is also the Android `versionCode`.

To build locally you need a JDK, the Android SDK (build tools and one platform) and `zip`:

```sh
ANDROID_HOME=/path/to/sdk bash build.sh 1
```

## Signing

Add these under **Settings → Secrets and variables → Actions**:

| Secret | Value |
|---|---|
| `KEYSTORE_BASE64` | Your keystore, Base64 encoded |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Key alias |
| `KEY_PASSWORD` | Key password (same as the keystore password for PKCS12) |

If none of the secrets are set, the build is signed with `keys/test.p12`. That key is **public**, so anyone can sign with it. Use your own key for anything you share. Switching keys means uninstalling the app before installing the new build.

## Credits

- This project was vibecoded with [Claude](https://claude.com/).
- The Shizuku connection follows the protocol of [Shizuku](https://github.com/RikkaApps/Shizuku) and [Shizuku-API](https://github.com/RikkaApps/Shizuku-API) by RikkaW and contributors.

## License

[MIT](LICENSE)
