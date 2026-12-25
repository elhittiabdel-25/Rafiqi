# Rafiqi

Listens to you recite the Quran and marks the words to check again. This is a test version: one surah, Ad-Duha (93), Hafs. It can miss mistakes and raise false alarms, and it does not replace a teacher.

Everything runs on the phone. The app has no internet permission, so a recitation can't leave it.

## What it checks

- Words: left out, skipped passages, swapped, added (red).
- Sounds: vowels, shadda and close letters such as ق / ك (amber).

Not checked yet: madd, ghunna and the other tajweed rules.

## How well it hears

Measured on a computer on 25 December 2026, with the app's own settings: 60 takes of Ad-Duha by four well-known reciters, 56 of them with one mistake cut in, made to sound like a phone in a room.

| | Caught |
|---|---|
| Whole ayah skipped | 8 of 8 |
| Word left out | 22 of 24 |
| Word swapped for one from a neighbouring ayah | 13 of 16 |
| One vowel wrong (رَبِّكَ / رَبُّكَ) | 7 of 8 |
| False alarms, 2,400 words | 13 |

These are good reciters with mistakes added by a program. Expect less with everyday voices: on real learners' recordings the engine's authors report 42 of 70 mistakes caught. The previous engine (Tilawa 2.5.1) caught 39 of these 56, though its authors report 58 of 70 on the same learners' recordings.

Not measured yet: a real voice into a real phone, and whether the phone keeps up. The result screen shows the slowest reaction; the engine needs about a quarter of a second of processor time per second of recitation on a 2.1 GHz computer.

## How it is built

| File | What it does |
|---|---|
| `Surah.kt` | the text, word for word as the listening engine has it |
| `Reciter.kt` | loads the engine, opens the microphone, chooses what is checked (`POLICY`) |
| `Take.kt` | turns the engine's events into words heard and words to check |
| `MainActivity.kt` | the screen |

The listening engine is [Tilawa](https://github.com/yazinsai/tilawa) 3.0.0 (MIT). Its model is in `app/src/main/assets/engine`, so nothing is downloaded. To update it, change the version in `app/build.gradle.kts` and the three files and names in `Reciter.kt` together.

GitHub Actions runs the tests and puts an APK on the Releases page after every push, signed with the key in the secret `UPLOAD_KEY`. **Try the app on an emulator** plays recitations to it and puts screenshots on the `screens` branch.

Quran text: [Tanzil Project](https://tanzil.net). Font: Amiri Quran. All licences: `app/src/main/assets/licenses`.
