// node --test tools/check.test.mjs: Rafiqi's own check (the end of tilawa-embedded.js) on made-up recitations of Ad-Duha
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import test from "node:test";
import vm from "node:vm";

const asset = (name) => readFileSync(new URL(`../app/src/main/assets/${name}`, import.meta.url), "utf8");
vm.runInThisContext(asset("tilawa/tilawa-embedded.js"));
const { createCheck, wordsOf } = vm.runInThisContext("({ createCheck, wordsOf })");
const duha = JSON.parse(asset("engine/reference.json")).ayahs.filter((a) => a.s === 93);
const text = wordsOf(duha);
const ayahs = (from, to) => duha.slice(from - 1, to).map((a) => a.p.replaceAll("|", " ")).join(" ");
const changed = (at, said) => text.map((w) => (`${w.ayah}:${w.word}` === at ? said : w.forms[0])).filter(Boolean).join(" ");

/** What the check names after these sounds, words apart. "…" is a pause; `early` is what the early layer hears when it differs. */
function recite(said, early = said) {
  const SOUNDS = "|ءبتثجحخدذرزسشصضطظعغفقكلمنهويںaiuAIU~", check = createCheck(text), last = [], first = [], phonemes = [];
  // each sound is clear for one frame, then nothing for one frame
  const layer = (sounds, rows) => { for (const p of sounds) { rows.push(p === " " || p === "…" ? 0 : SOUNDS.indexOf(p) + 1); rows.push(...(p === "…" ? Array(25).fill(0) : [0])); } };
  layer(said, last); layer(early, first);
  let frame = 0;
  for (const p of ` ${said}`) { if (p === " ") phonemes.push({ p: "|", start: frame, end: frame }); else if (p !== "…") phonemes.push({ p, start: frame, end: frame }); if (phonemes.length > 1) frame += p === "…" ? 26 : 2; }
  const log = (id) => Array.from({ length: 38 }, (_, i) => Math.log(i === id ? 0.95 : 0.001));
  check.add({ phonemes, posteriors: { k: 2, nFrames: last.length, ids: last.flatMap((id) => [id, id ? 0 : 1]), probs: last.flatMap(() => [0.95, 0.001]) }, heads: { vocab: 38, nFrames: first.length, inter1: first.flatMap(log) } });
  return check.verdicts(true).filter((v) => v.kind).map((v) => `${text[v.w].ayah}:${text[v.w].word} ${v.kind} ${v.heard}`.trim());
}

test("said as written: nothing to check", () => assert.deepEqual(recite(ayahs(1, 11)), []));

test("a different word, even by one letter", () => {
  for (const [at, said] of [["2:3", "يaغشA"], ["4:5", "لءAخiرaتi"], ["6:2", "يaزiدكa"], ["8:3", "فaءaغشA"], ["10:4", "تaقهaر"], ["11:4", "فaسaبiح"]]) {
    assert.deepEqual(recite(changed(at, said)), [`${at} word ${said}`]);
  }
});

test("a word left out, and a whole ayah", () => {
  assert.deepEqual(recite(changed("9:3", "")), ["9:3 left_out"]);
  assert.deepEqual(recite(`${ayahs(1, 6)} ${ayahs(8, 11)}`), ["7:1 left_out", "7:2 left_out", "7:3 left_out"]);
});

test("a wrong vowel only the early layer heard", () => {
  assert.deepEqual(recite(ayahs(1, 11), changed("5:3", "رaبiكa")), ["5:3 vowel رaبiكa"]);
});

test("one layer alone hearing another word is not enough", () => {
  assert.deepEqual(recite(changed("6:2", "يaزiدكa"), ayahs(1, 11)), []);
  assert.deepEqual(recite(ayahs(1, 11), changed("6:2", "يaزiدكa")), []);
});

test("a mistake put right is forgotten", () => {
  assert.deepEqual(recite(`${ayahs(1, 5)} ءaلaم يaزiدكa… ءaلaم يaجiدكa يaتIمaں فaءAوA ${ayahs(7, 11)}`), []);
  assert.deepEqual(recite(`${ayahs(1, 6)} ${ayahs(8, 8)}… ${ayahs(7, 11)}`), []);
});

test("stopping inside an ayah and going on or back a little is fine", () => {
  assert.deepEqual(recite(`${ayahs(1, 2)} مA وaدaعaك… رaبuك… مA وaدaعaكa رaبuكa وaمA قaلA ${ayahs(4, 11)}`), []);
  assert.deepEqual(recite(changed("6:3", "يaتIمA…")), []);
});

test("the basmala first, starting at ayah 4, stopping early, reading on into the next surah", () => {
  assert.deepEqual(recite(`بiسمi لAهi رaحمAنi رaحIم… ${ayahs(1, 11)}`), []);
  assert.deepEqual(recite(ayahs(4, 9)), []);
  assert.deepEqual(recite(`${ayahs(1, 11)}… ءaلaم نaشرaح لaكa صaدرaك وaوaضaعنA عaںكa وiزرaك`), []);
});
