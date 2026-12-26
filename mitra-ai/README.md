# Mitra AI

A free AI chat app for Android 5.0 and newer. It answers questions, reads photos, takes voice typing and keeps your chats on the phone.

It uses Google Gemini. Each person adds their own free API key, so there is no server to pay for.

## Install

1. Copy the APK to your phone and open it.
2. If Android asks, allow installs from that source. Play Protect may warn you because the app is not from the Play Store.
3. Open Mitra AI, tap **Get a key**, create a key in Google AI Studio and paste it in.

## Good to know

- Google's free plan has limits that can change. When you reach one, the app tells you to wait.
- On the free plan, Google may use messages to improve its products. Don't send private information.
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
- `app/src/main/java/com/pratik/mitra/MainActivity.java`: networking, storage, photos and voice
