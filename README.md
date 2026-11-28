# Match Delay

An Android app that delays selected apps' notifications, with a global wait and optional per-app wait. The interface is in Polish. The project targets Android 15/16 (API 35/36) and supports Android 8.0 and newer.

## Build

Install JDK 17 and Android SDK platform 36 plus build tools 36. Then run:

```sh
./gradlew assembleDebug
```

Install `app/build/outputs/apk/debug/app-debug.apk` on a device. Open the app, grant notification access in Android Settings, and allow Match Delay to post notifications on Android 13 and newer.

## Notes

- No internet permission is declared. App selection and delay preferences are stored locally; notification content is held in process memory only while queued and is discarded if Android stops the service.
- The notification listener can only react after Android posts an alert, so the original may briefly appear before Match Delay cancels it. If notification posting permission or the app's delayed-notification channel is disabled, Match Delay leaves incoming notifications alone.
- Delayed alerts are rebuilt with their title and text, and retain the original content intent when supplied. Some source-specific actions, styling, grouping, and media controls are not retained.
- Queued content is volatile. Rebooting, force-stopping the app, or process/service termination can discard it.

On OxygenOS, disable battery optimization for Match Delay and allow it to run in the background (Settings → Battery → More settings / App battery management), because aggressive background limits may stop the in-memory queue.

## Verification status

This source has not been successfully compiled or tested on an Android device. Do not rely on it to prevent spoilers or deliver important notifications until it has been built, reviewed and tested. The merged APK manifest has not been inspected. On OxygenOS, allow notification access and consider enabling unrestricted battery use and auto-launch in system settings; availability and wording vary by version. No background operation is guaranteed.
