# Rafiqi

Listens to you recite the Quran and marks the words to check again. All 114 surahs, Hafs. This is a test version: it can miss mistakes and raise false alarms, and it does not replace a teacher.

Everything runs on the phone. The app has no internet permission, so a recitation leaves the phone only when you share it.

## What it does

- It follows you through the surah you chose. Words you recited turn green, and the ones to check turn red.
- **Hide words** leaves the page blank. Each word shows about a second after you say it: green if it was right, red if it was wrong or left out. The whole text comes back when you stop.
- It checks for words left out, skipped ayahs, and words said differently, even by one letter or one short vowel.
- A mistake you go back and put right disappears.

Not checked yet: doubled letters (shadda), long vowels cut short, ghunna and the other tajweed rules.

## How well it hears

Measured on a computer on 26 December 2026, with the app's own script and model.

The main test is 8.8 hours of recitation from 42 surahs by seven well-known reciters, made to sound like a phone in a room. 2,515 words were replaced by other words in the same reciter's voice.

| What was said instead | Caught | Version 1.1 |
|---|---|---|
| Another word | 98% | 86% |
| A word that differs in several letters | 94% | 72% |
| A word that differs in one letter | 75% | 43% |
| A word that differs in one short vowel | 91% | 61% |
| The word with another case ending | 75% | 48% |
| All together | 85% | 60% |
| Right words marked by mistake | 7 in 1,000 | 13 in 1,000 |

The rule behind this has five weights, fitted on these same recitations. Fitted on six of the reciters and tried on the seventh, it catches as many (85%) and marks 8 right words in 1,000. False alarms depend on the voice: 2 in 1,000 for some reciters, 20 for one of them.

Other tests:

- One reader on his own phone, Ad-Duha: 15 of the 17 words that sounded different from the text, and no other word marked.
- Ad-Duha by four reciters with one mistake cut into each take: 48 of 48 words left out, 16 of 16 skipped ayahs, 32 of 32 words from a neighbouring ayah, 12 of 16 vowels. 15 of 4,700 right words were marked, all with one reciter.
- Yusuf and Ya-Sin, read from beginning to end: 4 of 2,502 words marked.
- The text of all 114 surahs, given to the check as sounds: no word marked, whether the reader stops at each ayah or reads on.

Known limits: one letter or case ending in four is missed. A stumble can be marked as a mistake. A wrong word can be blamed on the one beside it. Not measured yet: mistakes in many real voices, noisy rooms, and children.

The screen follows about half a second behind the voice; the model needs to hear that much. Whether a word was right shows 0.8 s after it for half of the words, and within 1.4 s for nine in ten, because the check waits for the next few sounds. The result screen shows the slowest reaction on your phone.

## How it is built

| File | What it does |
|---|---|
| `Quran.kt`, `assets/surahs.tsv` | the text, word for word as the listening engine has it, and the list of surahs |
| `Reciter.kt` | loads the engine, records the microphone, hands the sound over |
| `Take.kt` | turns the engine's events into words heard and words to check |
| `MainActivity.kt` | the screen |
| `assets/tilawa/tilawa-embedded.js` | the listening engine's script; Rafiqi's own check for mistakes is at the end |

The listening engine is [Tilawa](https://github.com/yazinsai/tilawa) 2.5.1 (MIT) with its larger model. Tilawa turns the voice into sounds and follows the reader. The model has learned the whole Quran, so its last layer often hears the right word when another one was said, and Tilawa's own checks let it pass. Rafiqi also listens to an early layer of the same model, which is rougher and has no such habit, and compares both with the text. Tilawa 3.0.0 is newer but understood the reader above less well, and its authors no longer develop 2.x.

The model and the reference text are in `assets/engine`, so nothing is downloaded. To change the engine's version, change these together: the library in `app/build.gradle.kts`, the script, the two files in `assets/engine`, and their names in `Reciter.kt`.

GitHub Actions runs the tests and puts an APK and a bundle for Google Play on the Releases page after every push, signed with the key in the secret `UPLOAD_KEY`. Run by hand with **play** ticked, it also sends the bundle to the closed test (secret `PLAY_SERVICE_ACCOUNT_JSON`). `store/` holds the texts and pictures of the store page. **Try the app on an emulator** plays recitations to it and puts screenshots on the `screens` branch.

Quran text: [Tanzil Project](https://tanzil.net). Font: Amiri Quran. All licences: `app/src/main/assets/licenses`.
