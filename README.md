# Rafiqi

Listens to you recite the Quran and marks the words to check again. All 114 surahs, Hafs. This is a test version: it can miss mistakes and raise false alarms, and it does not replace a teacher.

Listening runs on the phone, without internet, and a recitation leaves the phone only when you share it. The internet is used for two things, and the app says so before the first time: to play a reciter's ayah when you ask to hear one, and to send a recitation that helps improve Rafiqi, when you choose to.

## What it does

- It follows you through the surah you chose. Words you recited turn green, and the ones to check turn red.
- **Hide words** leaves the page blank. Each word shows about a second after you say it: green if it was right, red if it was wrong or left out. The whole text comes back when you stop.
- You can recite a whole surah or some ayahs of it, such as 142 to 150 of Al-Baqarah.
- **Today** is the first page: the ayahs due for review by heart, about 5 minutes of them, the lesson you are in, the words to practise, and a small goal. An ayah recited well with its words hidden comes back after 1, 3, 7, then 30 days; after a mistake, the next day.
- **My Quran** shows the 114 surahs, each filled as far as you know it by heart, and paler when its review is late.
- **Learn** takes new ayahs one at a time: hear it, read it, with every other word hidden, by heart, then together with those before it.
- An optional reminder a day, made by the phone. One day of rest a week does not break the days in a row.
- A surah recited by heart without a mistake can be shared as a picture, and the words to practise as a text for a teacher.
- **History** lists your recitations, and the words that were marked in at least 2 of the last 5 times you recited them.
- **Hear ayah** plays it as Mahmoud Khalil Al-Husary reads it, from the [Islamic Network](https://alquran.cloud) (free for personal and educational use; the recitations belong to their reciters).
- **Audio** keeps his recitation of a surah on the phone, to hear it without internet. The size is shown first.
- The app is in Arabic. English and French can be chosen in the guide and at the bottom of the first page.
- It checks for words left out, skipped ayahs, and words said differently, even by one letter or one short vowel.
- A mistake you go back and put right disappears.
- After a recitation the result comes first, then the ayahs you recited. You can say that a red word was right, or tap a word that should have been red. While you recite, one tap on a word does it at once, and another tap undoes it. Corrections go into a note beside the recording when you share it. They do not change how the app hears.

Not checked yet: doubled letters (shadda), long vowels cut short, ghunna and the other tajweed rules.

## How well it hears

Measured on a computer on 27 December 2026, with the app's own script and model.

The main test is 8.8 hours of recitation from 42 surahs by seven well-known reciters, made to sound like a phone in a room. 2,515 words were replaced by other words in the same reciter's voice.

| What was said instead | Caught | Version 1.2.6 |
|---|---|---|
| Another word | 96% | 98% |
| A word that differs in several letters | 92% | 94% |
| A word that differs in one letter | 68% | 75% |
| A word that differs in one short vowel | 84% | 91% |
| The word with another case ending | 71% | 75% |
| All together | 80% | 85% |
| Right words marked by mistake | 3 in 1,000 | 7 in 1,000 |

The second test is 808 short recordings by ordinary readers from many countries, each one marked right or wrong by listeners ([RetaSy](https://huggingface.co/datasets/RetaSy/quranic_audio_dataset)). A word counts where the listeners and a much larger model agree about it: 1,292 right words and 300 wrong ones.

| Ordinary readers | Now | Version 1.2.6 |
|---|---|---|
| Right words marked by mistake | 11 in 1,000 | 20 in 1,000 |
| Wrong words caught | 38% | 43% |

So this version marks about half as many right words, and misses a few more wrong ones. The rule behind it has seven weights and a limit, fitted on these recordings; on readers left out of the fitting it does about the same (80% and 3 in 1,000; 38% and 12 in 1,000).

Other tests:

- One reader on his own phone, Ad-Duha three times with 11 mistakes made on purpose: all 11 caught, and 2 other words marked.
- With version 1.2.6, not measured again: Ad-Duha by four reciters with one mistake cut into each take: 48 of 48 words left out, 16 of 16 skipped ayahs, 32 of 32 words from a neighbouring ayah, 12 of 16 vowels. 15 of 4,700 right words were marked, all with one reciter.
- With version 1.2.6, not measured again: Yusuf and Ya-Sin, read from beginning to end: 4 of 2,502 words marked.
- The text of all 114 surahs, given to the check as sounds: no word marked, whether the reader stops at each ayah or reads on.

Known limits: about three in ten changed letters and case endings are missed, more with ordinary readers, mostly one letter said for one like it (ض and د, ص and س). ج said like the French j is accepted, so ز said for ج is too. A stumble can be marked as a mistake. A wrong word can be blamed on the one beside it. Not measured yet: mistakes in many real voices, noisy rooms, and children.

The screen follows about half a second behind the voice; the model needs to hear that much. Whether a word was right shows 0.8 s after it for half of the words, and within 1.4 s for nine in ten, because the check waits for the next few sounds. The result screen shows the slowest reaction on your phone.

## How it is built

| File | What it does |
|---|---|
| `Quran.kt`, `assets/surahs.tsv` | the text, word for word as the listening engine has it, and the list of surahs |
| `Reciter.kt` | loads the engine, records the microphone, hands the sound over |
| `Take.kt` | turns the engine's events into words heard and words to check |
| `History.kt`, `HistoryPage.kt` | past recitations and the words to practise |
| `Plan.kt` | what to review today, days in a row, the steps of a lesson; worked out from the history alone |
| `TodayPage.kt`, `QuranPage.kt`, `Guide.kt` | the first page, the map of the surahs, the guide for new users and after a big update |
| `Reminder.kt`, `Card.kt` | the daily notification, the picture to share |
| `Listen.kt` | fetches and plays a reciter's ayah |
| `Improve.kt` | sends a recitation to train and test the listening, when the user agrees and taps the button |
| `voices/` | the program at Cloudflare that receives them and keeps them at Backblaze B2. Before each training, copy the storage again and delete older copies, so that what users deleted is gone; keep some voices for tests only |
| `MainActivity.kt` | the screen; its texts are in `res/values`, `values-fr` and `values-ar` |
| `assets/tilawa/tilawa-embedded.js` | the listening engine's script; Rafiqi's own check for mistakes is at the end |

The listening engine is [Tilawa](https://github.com/yazinsai/tilawa) 2.5.1 (MIT) with its larger model. Tilawa turns the voice into sounds and follows the reader. The model has learned the whole Quran, so its last layer often hears the right word when another one was said, and Tilawa's own checks let it pass. Rafiqi also listens to an early layer of the same model, which is rougher and has no such habit, and compares both with the text. Before a word is judged, a second and smaller model of Rafiqi's own (`ear.onnx`, 20 million weights) listens to it again. It writes down the sounds it hears and was trained on ordinary readers, reciters whose words were cut up and mixed, and plain Arabic speech, so that it does not put mistakes right by itself. Tilawa 3.0.0 is newer but understood the reader above less well, and its authors no longer develop 2.x.

The model and the reference text are in `assets/engine`, so nothing is downloaded. To change the engine's version, change these together: the library in `app/build.gradle.kts`, the script, `model.onnx` and `reference.json` in `assets/engine`, and their names in `Reciter.kt`.

GitHub Actions runs the tests and puts an APK and a bundle for Google Play on the Releases page after every push, signed with the key in the secret `UPLOAD_KEY`. Run by hand with **play** ticked, it also sends the bundle to the closed test (secret `PLAY_SERVICE_ACCOUNT_JSON`). `store/` holds the texts and pictures of the store page. **Try the app on an emulator** plays recitations to it and puts screenshots on the `screens` branch.

Quran text: [Tanzil Project](https://tanzil.net). Font: Amiri Quran. All licences: `app/src/main/assets/licenses`.
