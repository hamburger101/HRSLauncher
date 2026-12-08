# HRSLauncher

A console-style game launcher for Android. Pick one of three looks in **Settings → UI Template**:

- **PS5 UI**: the PlayStation 5 home, users and Game Library, after the community "PS5 Interactive UI" Figma prototype.
- **Nintendo Switch Inspired UI**: a dark home with a round-icon side menu and large box-art cards, after the "Nintendo Switch UI Design" Figma file.
- **Nintendo Switch UI**: the light Switch 2 home, with square tiles, a rainbow cursor and a round-icon dock, after the "Nintendo Switch 2 UI Design" Figma file.

The template changes the boot screen, the user picker and the home screen. Every other screen (library, Add Game, Search, Settings, the keyboard, menus) takes on its colors and cursor.

The feature list below uses the PS5 names. The Nintendo templates have the same features, reached from their side menu or dock.

- **Boot screen**: "Press any button to start" over the light beam and gold bokeh.
- **Unlimited local users**: the PS5 "Welcome Back / Who's using this controller?" screen.
  - Each user has a name and a photo from the gallery or camera.
  - Use **Options** (or long-press) on a user to edit or delete them.
- **Home**: the PS5 home screen, with **Games | Media** tabs.
  - The focused tile grows and shows its name. The hero art, **Play Game** and the stats card follow it.
  - Every user has their own library, recently-played order and play time.
- **Add Game**: works like Steam's "Add a Non-Steam Game", in the PS5 Game Library look.
  - The grid lists every installed app. Tick as many as you like, then press **Add Selected**.
  - **Browse APK…** installs an `.apk` file from storage and adds it.
- **Customize**: rename an entry, add a description, set a custom icon and background art, or move it between Games and Media.
- **PS5-style on-screen keyboard**: every text box uses HRSLauncher's own keyboard, never Android's.
  - It works with a controller, touch, or a hardware keyboard.
- **Controllers**: PlayStation (DualSense / DualShock), Xbox and Nintendo Switch controllers are detected automatically.
  - On-screen button icons match your controller.
  - Switch controllers confirm with **A** (right button) and go back with **B**, like on a Switch.
  - **Settings → Controller** lets you remap every button, separately for each controller brand.
- **Coming back to HRSLauncher** (like the Epic Games launcher reopening when you close Fortnite):
  - When you leave a game you started from HRSLauncher, HRSLauncher opens again. This works for Back, Home or swipe-up, and swiping the game away in Recents.
  - Just opening Recents doesn't count, because the game is still running.
  - Apps opened anywhere else (home screen, app drawer, notifications) are never affected.
  - HRSLauncher is **not** a Home app and never replaces your phone's home screen.
  - It needs two Android permissions, **Usage access** and **Display over other apps**. HRSLauncher asks before your first game, and you can also open this from **Settings → Return to HRSLauncher After Playing**, where you can turn it off.
  - While a game runs, a silent "Playing …" notification shows that HRSLauncher is waiting for it to close.
- **Opens by itself**: **Settings → Open HRSLauncher Automatically** has three choices:
  - **When the Device Starts** (the default): HRSLauncher opens as soon as the device has started.
  - **Every Time You Unlock**: it also opens after each unlock. A game you started from HRSLauncher stays on screen, and a silent notification shows while this mode is on.
  - **Off**.
  - Like coming back after a game, this needs **Display over other apps**. HRSLauncher asks for it when you pick a mode.
  - Some phones (Xiaomi, Oppo, Vivo, Huawei and some Samsungs) also block apps from starting at boot. If HRSLauncher doesn't open after a restart, allow **Autostart** for it and set its battery use to **Unrestricted** in Android Settings.
- **Keeps your library safe** (users, their games and apps, settings and pictures):
  - Updates never touch it. Before every update HRSLauncher also saves a copy, plus one a day and one after every change.
  - If the library file can't be read at start-up, HRSLauncher brings back the newest copy by itself. If the library is ever empty while a copy has apps, it asks **Restore Your Library?**
  - A backup file, `Download/HRSLauncher/HRSLauncher-backup.zip` (Android 10+), is refreshed before every update and when you leave HRSLauncher after a change. Uninstalling an app erases its data, but this file stays.
  - After a reinstall, press **Restore Backup** on the welcome screen and pick that file.
  - **Settings → Back Up Library** saves the backup file now. **Settings → Restore Library** lists the copies kept on the device, or opens a backup file.
- **Updates itself** from [GitHub Releases](https://github.com/hamburger101/HRSLauncher/releases):
  - It checks twice a day, and when you open it, and downloads a new version in the background.
  - When one is ready it asks **Update Available — Restart Now / Restart Later**:
    - **Restart Now** installs it. HRSLauncher closes for a few seconds and opens again on the new version.
    - **Restart Later** installs it on Android 12 and newer, by itself, the next time HRSLauncher has been out of use for a few minutes and no game you started from it is running. It asks again the next time HRSLauncher starts if it's still waiting.
  - On Android 8–11, Android also shows its own "Update?" prompt.
  - **Settings → Software Update** checks now, or brings the question back for an update that's waiting.
  - **Settings → Automatic Updates** turns the automatic checks and downloads off.
  - Installing without Android's own prompt needs **Install unknown apps** allowed for HRSLauncher, the same permission Browse APK uses.
- **Extras**: Game/App Library (sortable), Search, Settings, Control Center, and navigation sounds.

## Install

1. Download `HRSLauncher-x.y.apk` from the [latest release](https://github.com/hamburger101/HRSLauncher/releases/latest) and open it on your device. Allow "Install unknown apps" if Android asks.
   - If you installed a build from before version 1.1, uninstall it first. Version 1.1 switched to a permanent signing key, so Android won't install it over the old one. Your users and libraries have to be set up again once.
2. Open **HRSLauncher** from the app drawer.
3. The first time you start a game, HRSLauncher explains the **Come back to HRSLauncher after playing** feature.
   - Press **Allow** next to each permission and switch HRSLauncher on in the Android page that opens. Then come back.
   - You can also choose **Not Now**. Pressing Back in a game still returns you to HRSLauncher.

To use **Browse APK…**, Android asks once to let HRSLauncher install apps. HRSLauncher opens that settings page for you.

## Controls (default layout)

| Action | PlayStation | Xbox | Nintendo Switch | Touch |
|---|---|---|---|---|
| Move | D-pad / left stick | D-pad / left stick | D-pad / left stick | Tap / swipe |
| Select | ✕ | A | A | Tap |
| Back | ○ | B | B | Tap the **Back** hint |
| Options menu | Options | Menu | + | Long-press |
| Search | △ | Y | X | Search icon |
| Change user (Nintendo templates) | □ | X | Y | User icon |
| Previous / next tab | L1 / R1 | LB / RB | L / R | Tap Games / Media |
| Control Center | PS / Create | Xbox / View | Home / − | Bar at bottom of Home |

### On-screen keyboard

| Action | PlayStation | Xbox | Nintendo Switch |
|---|---|---|---|
| Backspace | □ | X | Y |
| Space | △ | Y | X |
| Shift / Caps | L2 | LT | ZL |
| Done | R2 or Options | RT or Menu | ZR or + |
| Letters / symbols | L3 | LS | Left stick |
| Move the cursor | L1 / R1 | LB / RB | L / R |
| Close | ○ | B | B |

You can change all of these in **Settings → Controller**.

## Build

These tools are needed:
- JDK 17 or newer (JDK 25 is too new for this Android Gradle Plugin)
- Android SDK platform 35 and build-tools 35.0.0. Point Gradle at the SDK with a `local.properties` file (`sdk.dir=...`) or the `ANDROID_HOME` variable.

Anyone can make a debug build:

```bash
./gradlew :app:assembleDebug
```

It lands in `app/build/outputs/apk/debug/app-debug.apk`. It's signed with your own debug key, so it can't update the official HRSLauncher: uninstall that first (Settings → Back Up Library before you do).

Official releases need the HRSLauncher release key in `signing/`, which isn't in this repository (see below):

```bash
./gradlew :app:assembleRelease
```

The APK lands in `app/build/outputs/apk/release/app-release.apk`, minified with R8 and signed with the release key. Without the key it comes out unsigned.

`testapp/` is a tiny "Sample Game" used only to test the Browse APK → install flow.

## Publishing an update

```bash
./release.sh "What's new in this version"
```

This raises the version number in `version.properties`, builds and signs the APK, and publishes it with an `update.json` feed as a new release on `hamburger101/HRSLauncher`. It needs the GitHub CLI logged in (`gh auth login`). Installed copies pick the release up within about 12 hours, or right away from **Settings → Software Update**.

## The signing key: back it up

`signing/hrslauncher-release.jks` and `signing/keystore.properties` (with its passwords) are the HRSLauncher release key.
- Every update must be signed with this key. If it's lost, installed copies can never be updated again, and everyone would have to uninstall and reinstall.
- Keep a copy somewhere safe and private, such as a password manager or an encrypted USB drive.
- Never upload it or share it. Anyone with it could publish updates that replace HRSLauncher. `.gitignore` already excludes it.
