# Mitra AI

A free AI assistant for Android 5.0 and newer. It answers questions, reads photos, holds spoken conversations and does simple tasks on the phone. Chats stay on the phone.

It uses Google Gemini. Each person adds their own free API key, so there is no server to pay for.

## Install

1. Copy the APK to your phone and open it.
2. If Android asks, allow installs from that source. Play Protect may warn you because the app is not from the Play Store.
3. Open Mitra AI, tap **Get a key**, create a key in Google AI Studio and paste it in.

## What it can do on the phone

Alarms, timers, reminders, calendar events, WhatsApp and SMS messages, calls, opening apps, searches, directions, music, torch, volume, battery, settings pages and notification summaries.

- It asks before acting, except for the torch, volume, battery level and listing reminders.
- Messages and calls are only prepared. You press Send or Call.
- Android asks for contacts, microphone and notification permission the first time a feature needs it.
- To open it over other apps, use **Settings > Set as default assistant**.
- Without internet, only a few English commands work: alarm, timer, torch and "open" an app.

## Good to know

- Google's free plan has limits that can change. When you reach one, the app tells you to wait.
- On the free plan, Google may use messages to improve its products. Don't send private information.
- Notification summaries send your notifications to Google, only after you say yes. Numbers that look like login codes are hidden first, but this can't catch everything.
- The key is stored in the app's private storage and sent only to Google.
- If you turn on billing for your key, Google can charge you.

## Build

Needs JDK 17 or newer, Gradle 8.14 and the Android SDK (platform 36).

```
gradle assembleRelease
```

To sign the APK, create `keystore.properties` in this folder with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. It is ignored by git. Keep the signing file safe: updates must be signed with the same one.

## Test

`node test/ui.test.js` runs the chat screen in Chromium (needs Playwright) with a pretend phone and a pretend Gemini.

## Where things are

- `app/src/main/assets/`: the chat screen
- `app/src/main/java/com/pratik/mitra/`
  - `MainActivity.java`: networking, storage, photos and backup
  - `AssistActivity.java`: the pop-up
  - `PhoneActions.java`: tasks on the phone
  - `Voice.java`: listening and talking
  - `Reminders.java`, `ReminderReceiver.java`: reminders
  - `NotificationReader.java`: notification summaries
