# Dicio India

A free and open source **voice assistant for Android** that understands **13 Indian languages** and Indian English. It is a modified version of [Dicio](https://github.com/Stypox/dicio-android) by Stypox and contributors, and is not affiliated with them. Please report problems with this version here, not to the original project.

<img width="80" alt="Dicio logo" src="./app/src/main/res/mipmap-xxxhdpi/ic_launcher.png">

## Languages

| Language | Speech recognition by default |
|---|---|
| Hindi, Gujarati, Telugu, English (India) | Vosk, offline after downloading a model |
| Assamese, Bengali, Kannada, Malayalam, Marathi, Nepali, Odia, Punjabi, Tamil, Urdu | Speech recognition service of the phone (e.g. Google's), which may send audio to its servers and may not support every language |

The languages of the original Dicio are still available. Translations have not been reviewed by native speakers yet, so corrections are welcome. The names of skills and most settings are still in English. Bodo, Dogri, Kashmiri, Konkani, Maithili, Manipuri, Sanskrit, Santali and Sindhi are not supported.

## What it can do

New in this version:
- **alarms**: _Set an alarm for 7:30 am_ - _सुबह साढ़े छह बजे का अलार्म लगाओ_
- **reminders**: _Remind me to drink water in 10 minutes_
- **text messages**, always asking before sending: _सुरेश को मैसेज भेजो कि मैं दस मिनट में आ रहा हूँ_
- **music** search in the installed music app, **volume**, **battery**, **date**
- **Wi-Fi, mobile data and Bluetooth**: opens the right settings screen, since Android does not let apps change these
- **small talk**, **coin and dice**

From Dicio: calls, opening apps, weather, timers, calculator, web search, navigation, translation, media control, flashlight, notifications, time, jokes, lyrics, finding the phone.

Contacts and apps are matched by sound across scripts, so "रमेश को फोन लगाओ" finds a contact saved as "Ramesh".

## Wake Word

Dicio uses [OpenWakeWord](https://github.com/dscripka/openWakeWord) for wake word support, and by defaults it listens for the _Hey Dicio_ keyword. If you would like to use a different keyword, you can download other `.tflite` models from [Open Wake Word](https://github.com/dscripka/openWakeWord/releases/tag/v0.5.1) or from [this collection](https://github.com/fwartner/home-assistant-wakewords-collection). Then head to `Settings > Input and output methods > Import custom wake word` and select the `.tflite` model you downloaded. Alternatively, you can train a wake word model for a keyword of your choice by following this [Jupiter Notebook](https://github.com/dscripka/openWakeWord/blob/main/notebooks/automatic_model_training.ipynb) with this [configuration](meta/openwakeword_training_config.yml).

## Building

Install JDK 17 and the Android SDK, then run `./gradlew :app:assembleDebug` in this directory. The APK is saved in `app/build/outputs/apk/debug`. Run the tests with `./gradlew :app:testDebugUnitTest :skill:test`.

To correct the sentences, answers or number words of an Indian language, edit `meta/indic/<language>.txt` and run `python3 meta/indic/generate.py`. Do not edit the generated files, since they get overwritten.

## License and changes

Licensed under the [GNU GPL v3](LICENSE), like the original. Based on commit `6ac0d6cb179ccb2bcfe1c9c2159d0a070422fe29` of Dicio, modified in December 2026. Main changes:
- Indian languages: sentences, answers, numbers (lakh, crore, fractions like साढ़े), dates and durations
- the new skills listed above
- in-app use of the speech recognition service of the phone, and automatic choice of the input method
- fixed typed questions being answered twice when pressing enter on a physical keyboard, and inputs being evaluated at the same time
- fixed crash on slow phones when the wake word service started before the first screen was drawn
- contents of notifications are no longer written to the system log
