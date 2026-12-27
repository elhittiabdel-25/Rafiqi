// node --test tools/check.test.mjs: Rafiqi's own check (the end of tilawa-embedded.js) on made-up recitations
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import test from "node:test";
import vm from "node:vm";

const asset = (name) => readFileSync(new URL(`../app/src/main/assets/${name}`, import.meta.url), "utf8");
vm.runInThisContext(asset("tilawa/tilawa-embedded.js"));
const { createCheck, wordsOf } = vm.runInThisContext("({ createCheck, wordsOf })");
const quran = JSON.parse(asset("engine/reference.json")).ayahs;
const SOUNDS = "|ءبتثجحخدذرزسشصضطظعغفقكلمنهويںaiuAIU~";

/** The words of a surah, and ways to say them. */
function surah(number) {
  const all = quran.filter((a) => a.s === number), text = wordsOf(all);
  const ayahs = (from, to) => all.slice(from - 1, to).map((a) => a.p.replaceAll("|", " ")).join(" ");
  const changed = (changes) => text.map((w) => changes[`${w.ayah}:${w.word}`] ?? w.forms[0]).filter(Boolean).join(" ");
  return { text, ayahs, changed, whole: ayahs(1, all.length) };
}

/** What the check names after these sounds, words apart. "…" is a pause; `early` is what the early layer hears when it differs; `place` is where Tilawa finds the reader after each word; `shown` gets how many words were judged by then; `third` is what the second model hears when it listens again. */
function recite(text, said, early = said, place = () => undefined, shown = [], third = null) {
  const check = createCheck(text, third !== null), again = [], words = said.split(" "), heard = early.split(" ");
  assert.equal(words.length, heard.length, "both layers hear the same words apart: write several in one with +");
  // Each sound is clear for one frame, then nothing for one frame. Word by word, as on the phone, so that the layers stay together.
  const layer = (sounds) => Array.from(sounds.replaceAll("+", "")).flatMap((p) => (p === "…" ? Array(25).fill(0) : [SOUNDS.indexOf(p) + 1, 0]));
  const log = (id) => Array.from({ length: 38 }, (_, i) => Math.log(i === id ? 0.95 : 0.0001));
  const verdicts = (...a) => {
    for (;;) {
      const found = check.verdicts(...a), asks = check.asks(); if (!asks.length) return found;
      for (const [from, to] of asks) check.hears(from, to, 2 * (Math.min(to, again.length) - from), (i, c) => (c === again[from + (i >> 1)] ? 0.95 : 0.0001));
    }
  };
  let frame = 0;
  words.forEach((word, i) => {
    const last = layer(word), first = layer(heard[i]), frames = Math.max(last.length, first.length), phonemes = [{ p: "|", start: frame, end: frame }]; let at = frame;
    for (const p of word) if (p === "…") at += 25; else if (p !== "+") { phonemes.push({ p, start: at, end: at }); at += 2; }
    if (third) { const ear = layer(third.split(" ")[i]); for (let k = 0; k < frames; k++) again.push(ear[k] ?? 0); }
    while (last.length < frames) last.push(0); while (first.length < frames) first.push(0); frame += frames;
    check.add({ phonemes, posteriors: { k: 2, nFrames: frames, ids: last.flatMap((id) => [id, id ? 0 : 1]), probs: last.flatMap(() => [0.95, 0.0001]) }, heads: { vocab: 38, nFrames: frames, inter1: first.flatMap(log) } });
    shown.push(verdicts(false, place(i)).length);
  });
  const all = verdicts(true);
  return { flags: all.filter((v) => v.kind).map((v) => `${text[v.w].ayah}:${text[v.w].word} ${v.kind} ${v.heard ?? ""}`.trim()), judged: all.length };
}

const duha = surah(93), check = (said, early) => recite(duha.text, said, early).flags, { ayahs, changed } = duha;

test("said as written: nothing to check, in short surahs, long ones and the one with a refrain", () => {
  for (const number of [1, 9, 36, 55, 93, 112]) { const s = surah(number); assert.deepEqual(recite(s.text, s.whole), { flags: [], judged: s.text.length }, `surah ${number}`); }
});

test("a different word, even by one letter", () => {
  for (const [at, said] of [["2:3", "يaغشA"], ["4:5", "لءAخiرaتi"], ["6:2", "يaعiدكa"], ["8:3", "فaءaغشA"], ["10:4", "تaقهaر"], ["11:4", "فaسaبiح"], ["1:1", "وaشaمسi"]]) {
    assert.deepEqual(check(changed({ [at]: said })), [`${at} word ${said}`]);
  }
});

test("a different word that the last layer put right by itself", () => {
  for (const [at, said] of [["6:4", "فaغaنA"], ["7:3", "فaءaعطA"], ["8:3", "فaوaقA"]]) assert.deepEqual(check(ayahs(1, 11), changed({ [at]: said })), [`${at} word ${said}`]);
});

test("a different vowel, also when it is the case ending", () => {
  for (const [at, said] of [["3:3", "رaبiكa"], ["9:2", "ليaتIمu"], ["5:3", "رaبaكa"], ["11:3", "رaبuكa"]]) {
    assert.deepEqual(check(changed({ [at]: said })), [`${at} vowel ${said}`]);
    assert.deepEqual(check(ayahs(1, 11), changed({ [at]: said })), [`${at} vowel ${said}`], "heard by the early layer alone");
  }
});

test("a word borrowed from another ayah is a wrong word, not a jump there and back", () => {
  assert.deepEqual(check(changed({ "3:2": "فaحaدiث" })), ["3:2 word فaحaدiث"]);
  assert.deepEqual(check(changed({ "9:3": "وaدaعaكa" })), ["9:3 word وaدaعaكa"]);
});

test("a word borrowed from another ayah, close to the beginning and at the end", () => {
  for (const [at, said] of [["1:1", "فaحaدiث"], ["2:1", "رaبuكa"], ["11:4", "فaءaغنA"], ["11:4", "مiنa"]]) assert.deepEqual(check(changed({ [at]: said })), [`${at} word ${said}`]);
});

test("what is extra beside a wrong word is not held against its neighbour", () => {
  for (const [at, said] of [["4:4", "وaضuحA"], ["3:4", "فaءaغنA"], ["6:1", "سAءiلa"]]) assert.deepEqual(check(changed({ [at]: said })).map((f) => f.split(" ")[0]), [at]);
});

test("a word left out, and a whole ayah", () => {
  assert.deepEqual(check(changed({ "9:3": "" })), ["9:3 left_out"]);
  assert.deepEqual(check(`${ayahs(1, 6)} ${ayahs(8, 11)}`), ["7:1 left_out", "7:2 left_out", "7:3 left_out"]);
});

test("a mistake put right is forgotten", () => {
  assert.deepEqual(check(`${ayahs(1, 5)} ءaلaم يaزiدكa… ءaلaم يaجiدكa يaتIمaں فaءAوA ${ayahs(7, 11)}`), []);
  assert.deepEqual(check(`${ayahs(1, 6)} ${ayahs(8, 8)}… ${ayahs(7, 11)}`), []);
});

test("stopping inside an ayah and going on or back a little is fine", () => {
  assert.deepEqual(check(`${ayahs(1, 2)} مA وaدaعaك… رaبuك… مA وaدaعaكa رaبuكa وaمA قaلA ${ayahs(4, 11)}`), []);
  assert.deepEqual(check(changed({ "6:3": "يaتIمA…" })), []);
  // the last layer often passes over a stumble
  assert.deepEqual(check(ayahs(1, 11), changed({ "4:4": "مiنa+لءU+خaيرu+لaكa+مiنa" })), []);
});

test("in a pause the last word is judged too, and stays so when the reader goes on", () => {
  const shown = [];
  recite(duha.text, changed({ "2:3": "سaجA…" }), undefined, undefined, shown);
  assert.equal(shown[3], 4);
  assert.deepEqual(shown, shown.toSorted((a, b) => a - b));
  const cow = surah(2), long = [];
  recite(cow.text, `${cow.ayahs(1, 20)}… مaعaكuم… ${cow.ayahs(21, 22)}`, undefined, undefined, long);
  assert.deepEqual(long, long.toSorted((a, b) => a - b), "a stray word in the pause, one from 100 words before");
});

test("the basmala first, starting at ayah 4, stopping early, reading on into the next surah", () => {
  assert.deepEqual(check(`بiسمi لAهi رaحمAنi رaحIم… ${ayahs(1, 11)}`), []);
  assert.deepEqual(check(ayahs(4, 9)), []);
  assert.deepEqual(check(`${ayahs(1, 11)}… ءaلaم نaشرaح لaكa صaدرaك وaوaضaعنA عaںكa وiزرaك`), []);
});

test("ayahs read on in one breath, their endings said", () => {
  const { text, whole } = surah(112), last = quran.filter((a) => a.s === 112).map((a) => a.we), ends = text.map((w, i) => text[i + 1]?.ayah !== w.ayah);
  assert.deepEqual(recite(text, whole.split(" ").map((w, i) => (ends[i] && i < text.length - 1 ? last[text[i].ayah - 1] : w)).join(" ")).flags, []);
});

test("a long surah: mistakes far apart, going back a page, and starting again somewhere else", () => {
  const { text, ayahs, changed } = surah(2), words = changed({ "2:4": "رaحمa", "20:4": "سaمعaهuم", "60:3": "عIسA" }).split(" "), upTo = (ayah) => text.findIndex((w) => w.ayah === ayah);
  const whole = recite(text, words.slice(0, upTo(62)).join(" "));
  assert.deepEqual(whole, { flags: ["2:4 word رaحمa", "20:4 word سaمعaهuم", "60:3 word عIسA"], judged: upTo(62) });
  assert.deepEqual(recite(text, `${ayahs(1, 30)} ${ayahs(12, 40)}`), { flags: [], judged: upTo(41) });
  const jump = recite(text, `${ayahs(1, 5)}… ${ayahs(255, 257)}`, undefined, (i) => (i < upTo(6) + 9 ? Math.min(i, upTo(6) - 1) : upTo(255) + i - upTo(6))); // Tilawa needs a few words to find the reader again
  assert.deepEqual(jump.flags, []);
  assert.ok(jump.judged >= upTo(6) + upTo(258) - upTo(255) - 3, "all but the last few words before the jump are judged");
});

test("ج said like the French j, which the model hears as ز, is right", () => {
  assert.deepEqual(check(changed({ "6:2": "يaزiدكa" })), []);
});

test("the second model listens again: it settles what the early layer alone objects to", () => {
  const right = ayahs(1, 11), said = changed({ "3:3": "رaبiكa" }), flags = (third) => recite(duha.text, right, said, undefined, [], third).flags;
  assert.deepEqual(recite(duha.text, right, right, undefined, [], right).flags, []);
  assert.deepEqual(flags(said), ["3:3 vowel رaبiكa"]);
  const wrong = changed({ "8:3": "فaوaقA" }); assert.deepEqual(recite(duha.text, right, wrong, undefined, [], wrong).flags, ["8:3 word فaوaقA"]);
});
