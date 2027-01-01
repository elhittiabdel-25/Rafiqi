import assert from "node:assert/strict";
import test from "node:test";
import worker from "./worker.js";

/** Cloudflare's storage, in memory, with pages of two so that going through several is tested. */
function storage(files = new Map()) {
  return {
    files,
    async put(key, body) { files.set(key, new Uint8Array(await new Response(body).arrayBuffer())); },
    async delete(keys) { for (const key of keys) files.delete(key); },
    async list({ prefix = "", cursor = 0 }) {
      const keys = [...files.keys()].filter((key) => key.startsWith(prefix));
      const objects = keys.slice(cursor, cursor + 2).map((key) => ({ key, size: files.get(key).length }));
      return { objects, truncated: cursor + 2 < keys.length, cursor: cursor + 2 };
    },
  };
}

const A = "a".repeat(32), B = "b".repeat(32);
const world = (open = true) => ({ VOICES: storage(), LIMITER: { limit: async () => ({ success: open }) } });
const ask = async (env, method, path, body, size = body?.length) =>
  (await worker.fetch(new Request(`https://voices.test${path}`, { method, body, headers: size ? { "content-length": `${size}` } : {} }), env)).status;

test("keeps a recitation, replaces it when sent again, and never shows it", async () => {
  const env = world();
  assert.equal(await ask(env, "PUT", `/${A}/1798761600000.wav`, "sound"), 201);
  assert.equal(await ask(env, "PUT", `/${A}/1798761600000.wav`, "better sound"), 201);
  assert.equal(env.VOICES.files.size, 1);
  assert.equal(new TextDecoder().decode([...env.VOICES.files.values()][0]), "better sound");
  assert.ok(![...env.VOICES.files.keys()][0].includes(A));
  assert.equal(await ask(env, "GET", `/${A}/1798761600000.wav`), 405);
  assert.equal(await ask(env, "GET", `/${A}`), 405);
});

test("deletes what one phone sent, and nothing else", async () => {
  const env = world();
  for (let i = 0; i < 5; i++) await ask(env, "PUT", `/${A}/179876160000${i}.txt`, "note");
  await ask(env, "PUT", `/${B}/1798761600000.txt`, "other");
  assert.equal(await ask(env, "DELETE", `/${A}`), 204);
  assert.equal(env.VOICES.files.size, 1);
  assert.equal(await ask(env, "DELETE", `/${A}/1798761600000.txt`), 405);
});

test("refuses other paths, too much at once, a full storage and too many requests", async () => {
  const env = world();
  for (const path of ["/", "/x", `/${A}/x.wav`, `/${A}/1798761600000.exe`, `/${A.toUpperCase()}`]) assert.equal(await ask(env, "PUT", path, "x"), 404, path);
  assert.equal(await ask(env, "PUT", `/${A}/1798761600000.wav`, "x", 97e6), 413);
  assert.equal(await ask(env, "PUT", `/${A}/1798761600000.txt`, "x", 2e6), 413);
  assert.equal(await ask(env, "PUT", `/${A}/1798761600000.wav`), 411);
  env.VOICES.list = async () => ({ objects: [{ key: "x", size: 9e9 }], truncated: false });
  assert.equal(await ask(env, "PUT", `/${A}/1798761600000.wav`, "x"), 507);
  assert.equal(await ask(world(false), "PUT", `/${A}/1798761600000.wav`, "x"), 429);
});
