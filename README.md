# O Dialer

A full-featured phone app for Android 10+ with a clean ColorOS-style design: dialer, call log,
contacts, in-call screen, call recording, call blocking and dual-SIM support.

Package: `com.kushal.odialer` · minSdk 29 (Android 10) · targetSdk 35 (Android 15)

**Ready-to-install APK:** [`release/ODialer-v1.1.0.apk`](release/ODialer-v1.1.0.apk)

## Features

**Phone tab**
- Recent calls, grouped by number and day, with All / Missed filter
- Call type icons, SIM badge, call count, tap to call back, (i) for details
- Multi-select delete, clear call log
- Slide-up dialpad with touch tones and haptics, T9 smart search over contacts and recents
- Number formatting as you type, long-press `0` for `+`, `*` for pause, `#` for wait
- Speed dial on keys 2–9, long-press `1` for voicemail
- Dual-SIM call buttons (SIM 1 / SIM 2) or a remembered default SIM
- Secret codes: `*#06#` (IMEI, where Android allows it) and `*#*#code#*#*`

**Contacts tab**
- Alphabetical list with fast-scroll index, favorites section, search
- Contact details: call, message, video call, email, call history, recordings for the contact
- Create, edit, delete, share (vCard), favorite, block, per-contact ringtone
- Import and export all contacts as a `.vcf` file

**WhatsApp from inside O Dialer**
- For contacts that are on WhatsApp: **WhatsApp message, WhatsApp voice call and WhatsApp video call**
  right on the contact page, plus a WhatsApp button next to Call / Message / Video
- Also from the contact long-press menu and the dialpad menu (for a typed number)
- Works with WhatsApp and WhatsApp Business, and shows the same actions for other apps that
  publish them to Android contacts (Telegram, Signal, Google Meet, Viber, …)
- Numbers that aren't saved: "Message on WhatsApp" opens the chat directly; WhatsApp only allows
  direct voice/video calls for saved contacts, so O Dialer offers to save the contact or opens the
  chat where the call button is one tap away

**Mark numbers**
- Tag unknown numbers as Spam, Fraud, Delivery, Taxi … or a custom label
- The tag shows in recents, on the number's details and on the incoming call screen

**In-call screen**
- Incoming call screen and heads-up notification with Answer / Decline
- Decline with a quick SMS reply, or "Remind me" in 10 minutes
- Mute, speaker, Bluetooth / wired headset routing, hold, keypad (DTMF)
- Add call, merge, swap, conference management (split / end a participant)
- Call waiting: end & answer, or hold & answer
- One-tap call recording with a live indicator
- Blurred contact photo background, proximity sensor, flip to silence, volume key to silence

**Call recording**
- Manual or automatic: all calls, unknown numbers only, or a list of specified numbers
- Selectable audio source, optional auto-speaker
- Saved to `Music/Recordings/Call Recordings/` as `.m4a`; built-in player with share and delete

**Settings**
- Theme (system / light / dark), contact sort and name format, grouping of recents
- Blocked numbers, block unknown and hidden numbers
- Quick responses, speed dial, default SIM, voicemail and carrier call settings
- Shortcut to ringtone & vibration settings

## Install

1. Download `release/ODialer-v1.1.0.apk` to the phone and install it (allow "Install unknown apps").
2. Open **O Dialer** and tap **Set as default**. Android only gives the in-call screen,
   call blocking and the call log to the default phone app.
3. Grant the requested permissions (phone, call log, contacts, microphone, notifications).

### About call recording on Android

Since Android 9, Android blocks call audio for apps that are not part of the system image.
O Dialer always records your side through the microphone. Whether the other person
is captured depends on the phone:

- Many phones also capture the other side with the **Voice communication** source.
- Otherwise turn on **Settings → Turn on speaker when recording**.
- If O Dialer is installed as a privileged system app (rooted or custom ROM) with
  `CAPTURE_AUDIO_OUTPUT`, it uses the true **Voice call** source and records both sides.

Recording laws differ by country. Make sure you have consent where it is required.

## Build

### Option A: Android Studio / Gradle

Open the project in Android Studio, or run:

```bash
./gradlew assembleRelease
# -> app/build/outputs/apk/release/app-release.apk
```

### Option B: no Android SDK (script)

The APK in `release/` was built this way. It needs only Debian/Ubuntu packages:

```bash
sudo apt install openjdk-17-jdk aapt apksigner zipalign dalvik-exchange
scripts/build-apk.sh
# -> release/ODialer-v1.1.0.apk
```

The code uses Java 8 syntax with framework APIs only (no AndroidX, no lambdas), so it also builds with the old `dx` dexer.

### Signing key

`keystore/odialer-release.jks` (alias `odialer`, password `odialer123`) is a **public sample key**, there so the
project builds without setup. Create your own key before you publish:

```bash
keytool -genkeypair -keystore my.jks -alias mykey -keyalg RSA -keysize 2048 -validity 10000
KEYSTORE=my.jks KS_PASS=... KEY_ALIAS=mykey scripts/build-apk.sh
# Gradle: ODIALER_KEYSTORE / ODIALER_KS_PASS / ODIALER_KEY_ALIAS / ODIALER_KEY_PASS
```

## Project layout

```
app/src/main/java/com/kushal/odialer/
  ui/       MainActivity (Phone + Contacts tabs), details, contact editor, settings, recordings, …
  call/     InCallService, in-call screen, call manager, notifications, recorder, call screening
  data/     Call log, contacts, recordings and blocked-number repositories
  util/     Preferences, formatting, T9 matching, permissions, SIM helpers, dialing
  widget/   Dialpad, alphabet index
scripts/build-apk.sh   SDK-free build
```

## Notice

O Dialer is an independent app written from scratch. It contains no code or assets from any other
dialer, and it is not affiliated with OPPO, OnePlus or Realme. "ODialer" is the name of OPPO's own
dialer, so pick a different public name before you list this app on Google Play.
