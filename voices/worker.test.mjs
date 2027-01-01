import assert from "node:assert/strict";
import test from "node:test";
import { fake } from "./fake.mjs";
import worker from "./worker.js";

const A = "a".repeat(32), B = "b".repeat(32);
const env = (open = true) => ({ B2_KEY_ID: "id", B2_APPLICATION_KEY: "key", LIMITER: { limit: async () => ({ success: open }) } });
const ask = async (method, path, body, size = body?.length, world = env()) =>
  (await worker.fetch(new Request(`https://voices.test${path}`, { method, body, headers: size ? { "content-length": `${size}` } : {} }), world)).status;

test("keeps a recitation, takes it again, and never shows it", async () => {
  const b2 = fake();
  assert.equal(await ask("PUT", `/${A}/1798761600000.wav`, "sound"), 201);
  assert.equal(await ask("PUT", `/${A}/1798761600000.wav`, "better sound"), 201);
  const kept = [...b2.files.values()];
  assert.equal(new TextDecoder().decode(kept.at(-1).bytes), "better sound");
  assert.match(kept[0].fileName, /^[0-9a-f]{64}\/1798761600000\.wav$/);
  assert.ok(!kept[0].fileName.includes(A));
  assert.equal(kept[0].fileName, kept[1].fileName);
  assert.equal(await ask("GET", `/${A}/1798761600000.wav`), 405);
  assert.equal(await ask("GET", `/${A}`), 405);
});

test("deletes all that one phone sent, replaced ones too, and nothing else", async () => {
  const b2 = fake();
  for (let i = 0; i < 90; i++) await ask("PUT", `/${A}/17987616000${String(i >> 1).padStart(2, "0")}.txt`, "note");
  await ask("PUT", `/${B}/1798761600000.txt`, "other");
  const statuses = [];
  do { b2.calls = 0; statuses.push(await ask("DELETE", `/${A}`)); assert.ok(b2.calls <= 50); } while (statuses.at(-1) === 202);
  assert.deepEqual(statuses, [202, 202, 204]);
  assert.equal(b2.files.size, 1);
  assert.equal(await ask("DELETE", `/${A}`), 204);
  assert.equal(await ask("DELETE", `/${A}/1798761600000.txt`), 405);
});

test("refuses other paths, too much at once, a full or busy storage and too many requests", async () => {
  const b2 = fake();
  for (const path of ["/", "/x", `/${A}/x.wav`, `/${A}/1798761600000.exe`, `/${A.toUpperCase()}`]) assert.equal(await ask("PUT", path, "x"), 404, path);
  assert.equal(await ask("PUT", `/${A}/1798761600000.wav`, "x", 97e6), 413);
  assert.equal(await ask("PUT", `/${A}/1798761600000.txt`, "x", 2e6), 413);
  assert.equal(await ask("PUT", `/${A}/1798761600000.wav`), 411);
  assert.equal(await ask("PUT", `/${A}/1798761600000.wav`, "x", 1, env(false)), 429);
  b2.busy = true;
  assert.equal(await ask("PUT", `/${A}/1798761600000.wav`, "x"), 503);
  b2.full = true;
  assert.equal(await ask("PUT", `/${A}/1798761600000.wav`, "x"), 507);
  assert.equal(b2.files.size, 0);
  await assert.rejects(ask("PUT", `/${A}/1798761600000.wav`, "x", 1, { ...env(), B2_APPLICATION_KEY: "wrong" }), /refused the key/);
});
