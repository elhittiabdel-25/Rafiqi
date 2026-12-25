# Rafiqi

Listens to you recite the Quran and marks the words to check again. This is a test version: one surah, Ad-Duha (93), Hafs. It can miss mistakes and raise false alarms, and it does not replace a teacher.

Everything runs on the phone. The app has no internet permission, so a recitation leaves the phone only when you share it.

## What it checks

- Words left out, skipped ayahs, and words said differently, even by one letter (red).
- Short vowels (amber).

A mistake you go back and put right disappears from the list. Not checked yet: doubled letters (shadda), long vowels cut short, ghunna and the other tajweed rules.

## How well it hears

Measured on a computer on 25 December 2026, with the app's own script and model.

| | Caught |
|---|---|
| One reader on his own phone, six words said wrong on purpose | 6 of 6 |
| Whole ayah skipped | 8 of 8 |
| Word left out | 23 of 24 |
| Word swapped for one from a neighbouring ayah | 15 of 16 |
| One vowel wrong (رَبِّكَ / رَبُّكَ) | 8 of 8 |

The last four rows are 56 takes of Ad-Duha by four well-known reciters, with one mistake cut into each and made to sound like a phone in a room.

False alarms:

- none on the other 34 words of the reader above, and 2 on the 2,800 words of the takes above;
- 25 on 3,508 words in 64 recordings of other short surahs by seven reciters. These recordings played no part in setting the limits. All 25 were on the first or last word of an ayah, most of them where a reciter joins two ayahs in one breath and the ending changes, which does not happen in Ad-Duha.

The limits were set with the first table in view, so expect a little less from other voices. Not measured yet: vowels said wrong by a real voice, noisy rooms, and children.

The screen follows about half a second behind the voice; the model needs to hear that much. On a 2.1 GHz computer, running the app's code with the interpreter the phone uses, the slowest reaction was 0.6 s. The result screen shows the slowest one on your phone.

## How it is built

| File | What it does |
|---|---|
| `Surah.kt` | the text, word for word as the listening engine has it |
| `Reciter.kt` | loads the engine, records the microphone, hands the sound over |
| `Take.kt` | turns the engine's events into words heard and words to check |
| `MainActivity.kt` | the screen |
| `assets/tilawa/tilawa-embedded.js` | the listening engine's script; Rafiqi's own check for mistakes is at the end |

The listening engine is [Tilawa](https://github.com/yazinsai/tilawa) 2.5.1 (MIT) with its larger model. Tilawa turns the voice into sounds and follows the reader. Its own checks let most of the wrong words above pass, so Rafiqi compares the sounds with the text itself. Tilawa 3.0.0 is newer but understood the reader above less well, and its authors no longer develop 2.x.

The model and the reference text are in `assets/engine`, so nothing is downloaded. To change the engine's version, change these together: the library in `app/build.gradle.kts`, the script, the two files in `assets/engine`, and their names in `Reciter.kt`.

GitHub Actions runs the tests and puts an APK on the Releases page after every push, signed with the key in the secret `UPLOAD_KEY`. **Try the app on an emulator** plays recitations to it and puts screenshots on the `screens` branch.

Quran text: [Tanzil Project](https://tanzil.net). Font: Amiri Quran. All licences: `app/src/main/assets/licenses`.
