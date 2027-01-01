// Sends noise through the real program, looks for it in the real storage and deletes it again: node live.mjs <address>
import { createHash, randomBytes } from "node:crypto";
import { setTimeout as wait } from "node:timers/promises";
import { calls } from "./b2.js";

const code = randomBytes(16).toString("hex"), name = `${Date.now()}`, url = `${process.argv[2]}/${code}`;
const must = (ok, what) => { console.log(ok ? "ok   " : "WRONG", what); if (!ok) process.exitCode = 1; };
const ask = async (method, path, body) => (await fetch(url + path, { method, body })).status;
const { bucket, call } = await calls(process.env);
const kept = async () => (await call("b2_list_file_versions", { bucketId: bucket, prefix: createHash("sha256").update(code).digest("hex") + "/", maxFileCount: 100 })).files;

for (let i = 0; i < 12 && (await ask("GET", "")) !== 405; i++) await wait(5000); // a new address takes a moment
const sound = randomBytes(60e6), sha1 = createHash("sha1").update(sound).digest("hex");
const sent = [await ask("PUT", `/${name}.txt`, "a note"), await ask("PUT", `/${name}.wav`, sound)];
must(sent.every((s) => s === 201), `a recitation of half an hour is taken (${sent})`);
const files = await kept();
must(files.length === 2 && files.some((f) => f.contentLength === 60e6 && (f.contentSha1 ?? "").endsWith(sha1)), `it is in the storage, unchanged (${files.map((f) => [f.contentLength, String(f.contentSha1).endsWith(sha1)])})`);
const read = await ask("GET", `/${name}.wav`);
must(read === 405, `it can't be read from outside (${read})`);
const gone = await ask("DELETE", "");
must(gone === 204 && (await kept()).length === 0, `it is deleted, with nothing left (${gone})`);
