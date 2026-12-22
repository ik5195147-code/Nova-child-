# NOVA GUARD Child (child application) - v1.0

The child-side app of the consent-based NOVA GUARD parental control system. It pairs with the
NOVA GUARD Control Panel (parent app) and makes the parent's settings work on this phone.

- Kotlin, Jetpack Compose, Material 3, Firebase (anonymous auth + Firestore)
- minSdk 28, targetSdk 34, compileSdk 35, Java 17
- Package: `com.novaguard.child` - Application id: `com.novaguard.childapp`

## What works in v1.0

| Feature | How |
|---|---|
| Pairing | Scan the parent's QR code (Google code scanner, no camera permission) or type the code, then a clear consent screen |
| Device status | Phone name, battery, charging and (optionally) Wi-Fi name, sent every minute |
| App limits (per app and whole phone) | Time counted with Usage access, enforced by a visible "Time is up" screen |
| Study mode, Sleep mode, custom schedules | Blocked hours from the parent app; all apps except essentials are blocked |
| Warnings and events to the parent | 5-minute warning, limit reached, low battery, connected/disconnected, "Ask for more time" |
| Settings delivery | Limits pushed from the parent are stored on the child, applied offline, and acknowledged |
| Uninstall protection (optional) | Device Admin: removing the app asks to turn this off first. The parent is told if it is turned off. Visible and reversible, like any permission |
| Tamper alerts | The parent is told if Usage access, the time-limit accessibility service, or uninstall protection is turned off on the child phone |

Never blocked: this app, the home screen, phone/emergency, the keyboard, system UI and Settings.

## Not in v1.0 (be honest about it)

- Camera, screen sharing, screen recording and voice sessions. Those need a live-video channel
  (WebRTC) plus the consent, visible indicator and stop control; they are the next module.
- Approving an "extra time" request from the parent app (the request arrives as a notification).
- Hiding the app icon, or anything that stops the child device owner from uninstalling it outright. Android has no supported way to do either without the device being enrolled as a company-owned device under the owner's control, and an app that hides itself or blocks removal is the definition security tools use for stalkerware, whatever it is called. NOVA GUARD stays visible by design: named icon, a permanent notification while running, a visible consent screen, and a Disconnect button the child can always use.
- Tamper protection: the child can disconnect from the home screen, uninstall the app or turn off
  the accessibility service. The parent is told when the app disconnects, and a PIN or device-admin
  lock is a later step.
- Allowing chosen apps during Study mode (v1.0 blocks everything except the essentials).

## Setup and build

1. Follow `FIREBASE_SETUP.md` (Firebase project, `app/google-services.json`, rules).
2. Push to GitHub. `.github/workflows/android-build.yml` builds the debug APK
   (artifact **nova-guard-child-debug-apk**) and runs unit tests.
3. On the child phone: install the APK, pair, then finish the Setup list on the home screen:
   **Usage access** and **Accessibility > NOVA GUARD time limits** are required for limits to work.

## Verification status

This project was written without access to the Android SDK or the network, so it has **not been
compiled yet**. Treat the first GitHub Actions run as the real compile check and send any errors.
