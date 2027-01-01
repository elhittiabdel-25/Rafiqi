"""Recites to the app on a running emulator, checks what it shows and takes screenshots (.github/workflows/try.yml)."""
import glob, html, json, os, re, subprocess, sys, time, urllib.request, zipfile

APP = "com.ael.rafiqi"
# Maher Al-Muaiqly's recitation, one file per ayah, from EveryAyah's mirror. Used here only, never shipped.
AUDIO = "https://github.com/nihomaho9-ui/quran-medine-audio/releases/download/maher-128kbps-v1/{}.zip"
os.makedirs("screens", exist_ok=True)
failed = []


def adb(*args, **kw):
    return subprocess.run(["adb", *args], capture_output=True, **kw).stdout


def shot(name):
    open(f"screens/{name}.png", "wb").write(adb("exec-out", "screencap", "-p"))


def screen():
    adb("shell", "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml")  # leaves no file while the screen keeps changing
    return html.unescape(adb("shell", "cat", "/sdcard/ui.xml").decode("utf8", "ignore"))


def wait_for(pattern, seconds):
    end = time.time() + seconds
    while time.time() < end:
        found = re.search(pattern, screen())
        if found: return found
        time.sleep(1)
    print(f"never saw: {pattern}")


def tap(text):
    m = wait_for(rf'text="{text}"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', 60)
    if m: adb("shell", "input", "tap", str((int(m[1]) + int(m[3])) // 2), str((int(m[2]) + int(m[4])) // 2))


def calm():
    """A new emulator is busy with itself for minutes, which would count as slowness of the app."""
    for _ in range(40):
        idle, whole = (re.search(rf"(\d+)%{w}", adb("shell", "top", "-b", "-n", "1").decode()) for w in ("idle", "cpu"))
        if idle and whole and int(idle[1]) > .8 * int(whole[1]): return
        time.sleep(10)
    print("the emulator never calmed down")


def check(what, ok):
    print("ok  " if ok else "FAIL", what)
    if not ok: failed.append(what)


def join(parts, out, filters=""):
    inputs = [x for p in parts for x in ("-i", p)]
    subprocess.run(["ffmpeg", "-v", "error", "-y", *inputs, "-filter_complex", filters or f"concat=n={len(parts)}:v=0:a=1", "-ac", "1", "-ar", "16000",
                    "-fflags", "+bitexact", "-flags:a", "+bitexact", "-c:a", "pcm_s16le", out], check=True)


def recite(name, ayahs, look=lambda: None):
    """Plays one take to the app and returns everything on its result screen. `look` may read the screen in between."""
    join(ayahs, f"{name}.wav")
    adb("push", f"{name}.wav", "/data/local/tmp/")
    adb("shell", f"cat /data/local/tmp/{name}.wav | run-as {APP} sh -c 'mkdir -p files; cat > files/{name}.wav'")
    adb("shell", "am", "force-stop", APP); calm()
    adb("shell", "am", "start", "-n", f"{APP}/.MainActivity", "--es", "clip", f"{name}.wav")
    time.sleep(3); shot(f"{name}_0_loading")
    # no reading of the screen while it listens: that takes the processor the engine needs, and the reaction time with it
    time.sleep(25); shot(f"{name}_1_reciting"); look(); time.sleep(6); shot(f"{name}_1_reciting_later"); time.sleep(24)
    wait_for("words heard", 90); time.sleep(1); shot(f"{name}_2_result")
    text = screen()
    print(name, re.findall(r'text="([^"]*(?:heard|check|reaction|\?|like)[^"]*)"', text))
    return text


adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")
for surah in ("092", "093"):
    urllib.request.urlretrieve(AUDIO.format(surah), "ayahs.zip"); zipfile.ZipFile("ayahs.zip").extractall("ayahs")
print(adb("install", "-g", "-r", "app/build/outputs/apk/trial/app-trial.apk").decode())
adb("logcat", "-c")


def home():
    """Starts the app as a user does: on the page of today."""
    adb("shell", "am", "force-stop", APP); adb("shell", "am", "start", "-n", f"{APP}/.MainActivity")


def speak(language):
    adb("shell", "am", "force-stop", APP); adb("shell", "run-as", APP, "sed", "-i", "'s/\\(language.>\\)[a-z]*/\\1" + language + "/'", "shared_prefs/settings.xml")


# the guide of a new user, then the first page
home(); check("a new user is welcomed in Arabic, on a phone in English", bool(wait_for("أهلًا بك في رفيقي", 90))); shot("welcome_ar")
tap("English"); check("another language is one tap away", bool(wait_for("Welcome to Rafiqi", 20)))
for i in range(6): time.sleep(1); shot(f"guide_{i}"); tap("Begin" if i == 5 else "Next")
check("the guide leads to today's page", bool(wait_for("Choose a surah to learn", 90))); shot("today_new")
home(); check("the guide is shown once", bool(wait_for("Choose a surah to learn", 90)))

AYAH_1 = next(a["w"][0] for a in json.load(open("app/src/main/assets/engine/reference.json", encoding="utf8"))["ayahs"] if a["s"] == 93)
AYAHS = [f"ayahs/093{a:03}.mp3" for a in range(1, 12)]
text = recite("clean", AYAHS)
check("a good recitation: every word heard", "40 of 40 words heard" in text)
check("a good recitation: nothing to check", "Nothing to check." in text)
slowest = re.search(r"on this phone: ([\d.]+) s", text)
check("it keeps up with the reciter", bool(slowest) and float(slowest[1]) < 3)

# ayah 9 with the last word of ayah 10: tanhar for taqhar
join([AYAHS[8], AYAHS[9]], "wrong.wav", "[0]atrim=0:2.235[a];[1]atrim=3.984[b];[a][b]concat=v=0:a=1")
text = recite("wrong_word", AYAHS[:8] + ["wrong.wav"] + AYAHS[9:])
check("a wrong word in ayah 9: it says so, and nothing else", text.count('?"') == 1 and "Different word?" in text and "Ayah 9" in text)
tap("Share this recitation"); time.sleep(4); shot("share")
check("the recording can be shared", b"ChooserActivity" in adb("shell", "dumpsys", "activity", "activities"))
adb("shell", "input", "keyevent", "BACK")
time.sleep(2); tap("I said it right"); check("an alert can be taken back", bool(wait_for("Nothing to check", 10)))

# the recitation is sent to voices/worker.js, run on this computer, after the user has agreed
server = subprocess.Popen(["node", "voices/local.mjs", "received"])
tap("Help improve Rafiqi"); time.sleep(2); shot("improve"); tap("Agree and send"); time.sleep(3); check("nothing is sent before the box is ticked", not glob.glob("received/*"))
tap("I am 18 or older, and this is my own voice."); time.sleep(1); tap("Agree and send"); check("a recitation is sent", bool(wait_for("Sent. Thank you!", 40))); shot("improve_sent")
sound, note = ([open(f, "rb").read() for f in glob.glob(f"received/*.{kind}")] for kind in ("wav", "txt"))
kept = adb("exec-out", "run-as", APP, "sh", "-c", "cat cache/shared/*.wav")  # exec-out quotes by itself
print("sizes", len(kept), [len(x) for x in sound]); check("what arrives is the recording", len(sound) == 1 and len(sound[0]) > 500_000 and sound[0] == kept)
print(note and note[0].decode()); check("the correction goes with it", len(note) == 1 and re.search(r"but said right:\n93:9:\d", note[0].decode()))
first = next(a["w"][0] for a in json.load(open("app/src/main/assets/engine/reference.json", encoding="utf8"))["ayahs"] if a["s"] == 93)
text = re.search(rf'text="{first}[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', screen())
if text: adb("shell", "input", "tap", str((int(text[1]) + int(text[3])) // 2 + 20), str(int(text[2]) + 90))  # a word in the middle of the first line
else: print("no text to tap:", re.findall(r'text="([^"]+)"', screen()))
time.sleep(2); shot("tapped")
check("a word in the text can be tapped", bool(wait_for("I made a mistake here", 10))); shot("correct"); tap("I made a mistake here")
check("a missed mistake can be marked", bool(wait_for("Marked by you", 10))); shot("corrected")
server.kill(); server.wait(); tap("Help improve Rafiqi"); check("without the server it says that it failed", bool(wait_for("It didn't work", 40))); shot("improve_failed")
server = subprocess.Popen(["node", "voices/local.mjs", "received"]); time.sleep(2); tap("Help improve Rafiqi"); check("another correction can be sent", bool(wait_for("Sent. Thank you!", 40)))
check("it replaces the first one", len(glob.glob("received/*")) == 2 and "missed:\n93:" in open(glob.glob("received/*.txt")[0], encoding="utf8").read())

# at night, and on a screen too small for the whole surah: the line being read has to stay in view (see the screenshots)
adb("shell", "cmd", "uimode", "night", "yes"); adb("shell", "wm", "density", "560")
text = recite("skipped", AYAHS[:6] + AYAHS[7:])
check("ayah 7 skipped: 37 words heard", "37 of 40 words heard" in text)
check("ayah 7 skipped: it says so", "Skipped?" in text and "Ayah 7" in text)
adb("shell", "cmd", "uimode", "night", "no"); adb("shell", "wm", "density", "reset")

# correcting while reciting: ayah 3 is left out, and a word of it, on the second line, is tapped while it is red; then a right word is tapped
def live(name, ayahs, place):
    join(ayahs, f"{name}.wav"); adb("push", f"{name}.wav", "/data/local/tmp/"); adb("shell", f"cat /data/local/tmp/{name}.wav | run-as {APP} sh -c 'cat > files/{name}.wav'")
    adb("shell", "am", "force-stop", APP); calm(); adb("shell", "am", "start", "-n", f"{APP}/.MainActivity", "--es", "clip", f"{name}.wav"); time.sleep(22)
    first = next(a["w"][0] for a in json.load(open("app/src/main/assets/engine/reference.json", encoding="utf8"))["ayahs"] if a["s"] == 93)
    text = re.search(rf'text="{first}[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', screen())
    shot(f"{name}_before")
    if text: adb("shell", "input", "tap", *place(*map(int, text.groups())))
    else: print("no text to tap")
    time.sleep(1.5); shot(f"{name}_tapped"); now = screen(); wait_for("words heard", 120); time.sleep(1); shot(f"{name}_result"); return now, screen()
now, text = live("live_right", AYAHS[:2] + AYAHS[3:9], lambda left, top, right, bottom: (str(right - 100), str(top + 90 + 168)))
check("while reciting, a red word is taken as right", "right, noted" in now); check("and it is still so at the end", "Nothing to check" in text)
now, text = live("live_mistake", AYAHS[:8], lambda left, top, right, bottom: (str((left + right) // 2 + 20), str(top + 90)))
check("while reciting, a missed mistake is marked", "a mistake, noted" in now); check("and it is in the result", text.count("Marked by you") == 1)

# another surah, its words hidden: Al-Layl, with "idha yaghsha" of ayah 1 said again in ayah 2 instead of "idha tajalla", and a long pause after ayah 5
LAYL = [f"ayahs/092{a:03}.mp3" for a in range(1, 22)]
WORDS = [a["w"] for a in json.load(open("app/src/main/assets/engine/reference.json", encoding="utf8"))["ayahs"] if a["s"] == 92]
join([LAYL[1], LAYL[0]], "wrong.wav", "[0]atrim=0:1.62[a];[1]atrim=1.185[b];[a][b]concat=v=0:a=1")
subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "lavfi", "-i", "anullsrc=r=16000:cl=mono", "-t", "15", "pause.wav"], check=True)
home(); tap("Recite"); wait_for("Tap the button", 60)
tap("93. Ad-Duha"); check("the list of surahs opens", bool(wait_for("Al-Layl", 20))); shot("surahs"); tap("Al-Layl")
check("another surah opens", bool(wait_for(re.escape(WORDS[0][0]), 20))); shot("layl")
tap("Hide words"); check("its words can be hidden", bool(wait_for("by heart", 20)) and WORDS[0][0] not in screen()); shot("hidden")


def look():
    recited = wait_for(re.escape(WORDS[4][-1]), 60); now = screen(); shot("by_heart_1_pause")
    check("hidden words: what was recited shows, right or wrong", bool(recited) and WORDS[0][0] in now and WORDS[1][2] in now)
    check("hidden words: what comes next does not", WORDS[5][0] not in now)


text = recite("by_heart", [LAYL[0], "wrong.wav"] + LAYL[2:5] + ["pause.wav"] + LAYL[5:], look)
check("another surah by heart: every word heard", "71 of 71 words heard" in text)
check("another surah by heart: the wrong word, and nothing else", text.count('?"') == 1 and "Different word?" in text and "Ayah 2" in text)
tap("Different word\\?"); time.sleep(2); shot("by_heart_3_shown"); check("a tap on it shows it in the text", WORDS[1][2] in screen())

# stopping early: the result comes up at once and speaks of what was recited, not of the whole surah
text = recite("early", LAYL[:4])
said = sum(len(w) for w in WORDS[:4])
check("stopped after ayah 4: the result is on the screen, about these ayahs", f"{said} of {said} words heard" in text and "Ayahs 1 to 4 of 21" in text)
for _ in range(3): adb("shell", "input", "swipe", "500", "1500", "500", "500", "200")
time.sleep(1); shot("early_text"); check("the rest of the surah is not in the way", WORDS[20][0] not in screen())

# some ayahs only: 6 to 8 of Ad-Duha, typed in; the recording begins there
home(); tap("Recite"); wait_for("Tap the button", 60)
tap("My Quran"); check("My Quran counts the ayahs recited by heart: all 21, ayah 2 at the second try", bool(wait_for("Ayahs by heart: 21", 20))); shot("my_quran")
tap("History"); check("the history has the recitations", bool(wait_for("92. Al-Layl · Ayahs 1 to 4", 10)) and "93. Ad-Duha" in screen()); shot("history"); adb("shell", "input", "keyevent", "BACK"); time.sleep(1); tap("Recite"); time.sleep(1)
tap("92. Al-Layl"); wait_for("Ad-Duha", 20); tap("Ad-Duha"); wait_for("Start", 20)
tap("Ayahs 1 to 11"); wait_for("Which ayahs", 10)
for field, value in (("1", "6"), ("11", "8")):
    m = re.search(rf'text="{field}"[^>]*?class="android.widget.EditText"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', screen())
    if m: adb("shell", "input", "tap", str(int(m[3]) - 20), str((int(m[2]) + int(m[4])) // 2)); time.sleep(1); adb("shell", "input", "keyevent", "KEYCODE_MOVE_END"); adb("shell", "input", "keyevent", "DEL", "DEL"); adb("shell", "input", "text", value); time.sleep(1)
shot("range"); tap("OK"); check("some ayahs can be chosen", bool(wait_for("Ayahs 6 to 8", 10))); shot("range_open")
text = recite("part", AYAHS[5:8]); said = sum(len(a["w"]) for a in json.load(open("app/src/main/assets/engine/reference.json", encoding="utf8"))["ayahs"] if a["s"] == 93 and 6 <= a["a"] <= 8)
check("ayahs 6 to 8: every word heard, nothing to check", f"{said} of {said} words heard" in text and "Ayahs 6 to 8 of 11" in text and "Nothing to check" in text)

# hearing an ayah: the user is told about the internet first
first = next(a["w"][0] for a in json.load(open("app/src/main/assets/engine/reference.json", encoding="utf8"))["ayahs"] if a["s"] == 93 and a["a"] == 6)
text = re.search(rf'text="{first}[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', screen())
if text: adb("shell", "input", "tap", str((int(text[1]) + int(text[3])) // 2 + 20), str(int(text[2]) + 90))
hear = wait_for(r'text="(Hear ayah \d+ .internet.)"', 10)
if hear: tap(re.escape(hear[1]))
check("it says that this uses the internet", bool(wait_for("This uses the internet", 10))); shot("internet"); tap("Play")
check("the ayah plays", bool(wait_for(r"Stop ayah \d", 20)) or b"state:started" in adb("shell", "dumpsys", "audio")); shot("hear")
check("the button is ready again when the ayah ends", bool(wait_for(r'text="Hear ayah \d+"', 40)))
tap("Close")

# a whole surah kept on the phone, then heard with the network off
tap("Audio"); check("it says how big the surah is", bool(wait_for(r"Download \(\d+ MB\)", 10))); shot("audio"); tap(r"Download \(\d+ MB\)"); time.sleep(1); shot("audio_running")
check("the surah is downloaded", bool(wait_for("This surah is on your phone", 120))); shot("audio_done"); tap("Close")
adb("shell", "svc", "wifi", "disable"); adb("shell", "svc", "data", "disable"); adb("shell", "run-as", APP, "rm", "-rf", "cache/ayahs"); time.sleep(3)
text = re.search(rf'text="{first}[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', screen())
if text: adb("shell", "input", "tap", str((int(text[1]) + int(text[3])) // 2 + 20), str(int(text[2]) + 90))
ready = wait_for(r'text="Hear ayah \d+"', 10); tap(r"Hear ayah \d+")
check("an ayah of it plays without internet", bool(ready and wait_for(r"Stop ayah \d", 10))); shot("offline"); tap("Close")
adb("shell", "svc", "wifi", "enable"); adb("shell", "svc", "data", "enable")

# a whole surah by heart: the card to share
tap("Ayahs 6 to 8"); tap("Whole surah"); time.sleep(3)
text = recite("whole", AYAHS); check("a surah by heart without a mistake", "40 of 40 words heard" in text and "Nothing to check" in text)
tap("Share a card"); time.sleep(5); shot("card_shared"); adb("shell", "input", "keyevent", "BACK")
card = adb("exec-out", "run-as", APP, "cat", "cache/shared/Rafiqi 93.png"); open("screens/card.png", "wb").write(card); check("there is a card", len(card) > 20000)

# a lesson: ayahs 1 to 3 of Ad-Duha, which are very short
home(); tap("Recite"); wait_for("Tap the button", 60); tap("Learn"); check("a lesson begins by listening", bool(wait_for("Listen to Al-Husary", 20)) and "Ayahs 1 to 3" in screen() and "Step 1 of 4" in screen()); shot("lesson_1")
tap("Next"); check("then reading", bool(wait_for("recite with the text", 20))); shot("lesson_2")
join(AYAHS[:3], "lesson.wav", "concat=n=3:v=0:a=1,apad=pad_dur=20"); adb("push", "lesson.wav", "/data/local/tmp/"); adb("shell", f"cat /data/local/tmp/lesson.wav | run-as {APP} sh -c 'cat > files/lesson.wav'")
def lesson():
    adb("shell", "am", "force-stop", APP); calm(); adb("shell", "am", "start", "-n", f"{APP}/.MainActivity", "--es", "clip", "lesson.wav", "--ez", "lesson", "true")
    before = time.time(); return wait_for("Well recited!", 90) and time.time() - before
took = lesson(); shot("lesson_2_done"); print("lesson took", took); check("the lesson hears it, and stops by itself", bool(took))
tap("Next"); check("then half of the words are hidden", bool(wait_for("Every other word is hidden", 20))); shot("lesson_3")
check("half of the words by heart", bool(lesson())); tap("Next"); check("then all of them", bool(wait_for("Now by heart", 20))); shot("lesson_4")
check("all of the words by heart", bool(lesson())); tap("Next"); check("then the next ayah", bool(wait_for("Step 1 of 5", 20)) and "Ayah 4" in screen()); shot("lesson_5")
home(); check("the lesson waits on today's page", bool(wait_for("Go on: Ayah 4", 60))); shot("today")

# goal and reminder
tap("Goal and reminder"); wait_for("How many ayahs a day", 10); tap("10"); tap("Daily reminder"); time.sleep(2)
hour, minute = map(int, adb("shell", "date", "+%H:%M").decode().split(":")); at = hour * 60 + minute + 3
def fill(label, value):
    m = re.search(rf'text="{label}"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', screen())
    if m: adb("shell", "input", "tap", str(int(m[3]) + 60), str(int(m[4]) + 60)); time.sleep(1); adb("shell", "input", "keyevent", "KEYCODE_MOVE_END"); adb("shell", "input", "keyevent", "DEL", "DEL"); adb("shell", "input", "text", value); time.sleep(1)
    else: print("no field", label)
fill("Hour .0–23.", str(at // 60 % 24)); fill("Minutes", f"{at % 60:02}"); shot("goal"); adb("shell", "input", "keyevent", "BACK"); time.sleep(1); tap("OK"); time.sleep(1)
check("the goal is 10", b'name="goal" value="10"' in adb("exec-out", "run-as", APP, "cat", "shared_prefs/settings.xml")); adb("shell", "input", "keyevent", "HOME")
def notified(): return f"pkg={APP}".encode() in adb("shell", "dumpsys", "notification", "--noredact")
end = time.time() + 900
while time.time() < end and not notified(): time.sleep(10)
check("the reminder comes", notified()); print("minutes after its time:", round((time.time() - end + 900) / 60 - 3, 1))
adb("shell", "cmd", "statusbar", "expand-notifications"); time.sleep(2); shot("reminder"); adb("shell", "cmd", "statusbar", "collapse")

# two days later
adb("root"); time.sleep(5); adb("wait-for-device"); adb("shell", "settings", "put", "global", "auto_time", "0"); later = time.strftime("%m%d%H%M%Y", time.gmtime(time.time() + 2 * 86400)); print(adb("shell", "date", "-u", later).decode())
home(); check("what was recited by heart is due", bool(wait_for("These ayahs are due today", 60)) and "92. Al-Layl" in screen() and "93. Ad-Duha" in screen()); shot("today_later")
tap("My Quran"); wait_for("Ayahs by heart", 10); shot("my_quran_later"); tap("Today"); tap("93. Ad-Duha"); check("a tap opens it, with its words hidden", bool(wait_for("by heart. Each word", 20)) and AYAH_1 not in screen()); shot("review")
adb("shell", "date", "-u", time.strftime("%m%d%H%M%Y", time.gmtime()))

# an update shows what is new
adb("install", "-g", "-r", "app/build/outputs/apk/trial/app-trial.apk"); adb("shell", "run-as", APP, "sed", "-i", "/guide/d", "shared_prefs/settings.xml")
home(); check("after an update, the guide shows what is new", bool(wait_for("New in Rafiqi", 60))); shot("whats_new"); tap("Skip"); wait_for("Choose a surah to learn", 90)

# the other languages, with ayah 7 skipped again each time, so that it is a passage to practise by then
speak("en"); home(); tap("Recite"); wait_for("Tap the button", 60)
for language, word in (("fr", "Cacher les mots"), ("ar", "إخفاء الكلمات")):
    speak(language)
    adb("shell", "am", "force-stop", APP); adb("shell", "am", "start", "-n", f"{APP}/.MainActivity", "--es", "clip", "skipped.wav")
    check(f"the app speaks {language}", bool(wait_for(word, 60))); wait_for({"fr": "37 mots entendus sur 40", "ar": "37 من 40"}[language], 120); time.sleep(1); shot(f"{language}_result")
    now = screen(); check(f"only 0-9 in {language}", not re.search("[٠-٩۰-۹]", " ".join(re.findall(r'text="([^"]*)"', now))))
    adb("shell", "am", "force-stop", APP); adb("shell", "am", "start", "-n", f"{APP}/.MainActivity"); time.sleep(12)
    shot(f"{language}_today"); tap({"fr": "Mon Coran", "ar": "حفظي"}[language]); time.sleep(3); shot(f"{language}_my_quran"); tap({"fr": "Historique", "ar": "السجل"}[language]); time.sleep(3); language == "ar" and check("ayah 7, skipped twice by now, is to be practised", bool(wait_for("كلمات تحتاج إلى مراجعة", 10))); shot(f"{language}_history")
tap("اليوم"); time.sleep(2)
for _ in range(3): adb("shell", "input", "swipe", "500", "1500", "500", "600", "200")
time.sleep(1); tap("اللغة · Language"); time.sleep(2); shot("ar_languages"); tap("English"); check("the language can be changed on today's page", bool(wait_for('text="My Quran"', 20)))
speak("en")
home(); tap("Recite"); wait_for("Tap the button", 60)

# the microphone itself: an emulator only hears silence, so this checks that it opens and, above all, closes
def recording():
    return b"running" in adb("shell", "cmd", "appops", "get", APP, "RECORD_AUDIO")


home(); tap("Recite")
wait_for("Tap the button", 60); tap("Start"); check("the microphone opens", bool(wait_for("Listening", 20)) and recording()); shot("microphone")
tap("Stop"); check("silence: no words heard", bool(wait_for("No words heard", 30))); shot("silence")
check("Stop closes the microphone", not recording())
tap("Recite again"); adb("shell", "input", "keyevent", "HOME"); time.sleep(8)
check("leaving the app closes the microphone", not recording())

home(); time.sleep(3)
for _ in range(3): adb("shell", "input", "swipe", "500", "1500", "500", "600", "200")
tap("Recitations I sent"); time.sleep(2); shot("sent"); tap("Delete all"); check("everything sent can be deleted", bool(wait_for("Everything you sent was deleted", 20)) and not glob.glob("received/*")); shot("sent_deleted")
server.kill()

log = adb("logcat", "-d").decode("utf8", "ignore")
open("screens/log.txt", "w").write("\n".join(l for l in log.splitlines() if APP in l or "AndroidRuntime" in l))
crash = re.findall(rf"Process: {APP}.*(?:\n.*AndroidRuntime.*){{0,15}}", log)
check("no crash", not crash); print("\n".join(crash[:1]))
sys.exit(bool(failed))
