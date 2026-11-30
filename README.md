# TV Backlight

<div align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.webp" alt="TV Backlight app icon" width="96">

  **Adjust Android TV brightness from your remote.**

  [Download 1.0.0](https://github.com/pedromrtz/TVBacklightController/releases/tag/v1.0.0) · [Original project](https://github.com/DenysSepta/TVBacklightController)
</div>

TV Backlight maps the remote's **Channel Up** and **Channel Down** buttons to brightness adjustments. Each press changes the saved level by exactly 5 percentage points; holding a button repeats the change.

This app is based on [DenysSepta/TVBacklightController](https://github.com/DenysSepta/TVBacklightController). This version adapts the brightness setting for the maintainer's Xiaomi Android TV and adds a saved brightness target and a streaming-app overlay.

## Features

- Adjust brightness with Channel Up and Channel Down.
- Keep your selected level when streaming apps change Android's brightness setting.
- Apply an accessibility overlay to compensate for per-window brightness in supported streaming apps.
- Show a temporary on-screen percentage while adjusting.
- Restore the app's service after boot, subject to Android TV firmware restrictions.

The selected percentage is saved independently and converted to Android's `Settings.System.screen_brightness` range (1–255). For streaming apps, a black accessibility overlay dims the displayed image to match the selected level. This changes the image's apparent brightness rather than the TV panel's physical backlight.

Supported streaming app package IDs include Netflix (`com.netflix.ninja`), Crunchyroll (`com.crunchyroll.crunchyroid`), Disney+ (`com.disney.disneyplus`), Max (`com.wbd.stream`), Prime Video, YouTube TV, Twitch, Plex, Hulu, and XCIPTV.

> [!NOTE]
> Tested on a Xiaomi Android TV running Android 10+. Remote key events and brightness behavior vary by TV firmware. Some TVs may ignore `screen_brightness`, and some streaming apps may hide accessibility overlays.

## Install on Android TV

1. Download the APK from the [1.0.0 release](https://github.com/pedromrtz/TVBacklightController/releases/tag/v1.0.0) and install it on the TV, or use ADB:

   ```sh
   adb install -r tv-backlight-1.0.0.apk
   ```

2. Allow the app to change system brightness:

   ```sh
   adb shell appops set com.tv.backlight WRITE_SETTINGS allow
   ```

3. On the TV, enable **TV Backlight** under **Settings → Device Preferences → Accessibility**. The exact menu path varies by firmware.

4. Press Channel Up or Channel Down on the remote. The app displays the selected percentage for about three seconds.

> [!IMPORTANT]
> The 1.0.0 APK is signed with the maintainer's local Android debug certificate. To install an update signed with a different certificate, uninstall the existing app first.

## Build from source

Requirements: Android SDK, JDK compatible with the Gradle wrapper, and ADB for device installation.

```sh
git clone https://github.com/pedromrtz/TVBacklightController.git
cd TVBacklightController
./gradlew assembleDebug
```

On Windows, run `gradlew.bat assembleDebug`. The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Permissions

- **Accessibility service:** receives Channel Up/Down key events and draws the overlay over supported streaming apps.
- **Modify system settings:** writes the TV's `screen_brightness` setting.

The app does not capture the screen, analyze video, or use a network connection for its brightness controls.
