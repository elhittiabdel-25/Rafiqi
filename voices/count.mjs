// How many recitations are stored. The log is public: numbers and days only, never a name.
import { calls } from "./b2.js";

const { bucket, call } = await calls(process.env);
const files = [];
for (let next = {}; next; ) {
  const page = await call("b2_list_file_versions", { bucketId: bucket, maxFileCount: 1000, ...next });
  files.push(...page.files.filter((f) => f.action === "upload"));
  next = page.nextFileName && { startFileName: page.nextFileName, startFileId: page.nextFileId };
}
const sounds = files.filter((f) => f.fileName.endsWith(".wav"));
const days = [...new Set(sounds.map((f) => new Date(f.uploadTimestamp).toISOString().slice(0, 10)))].sort();
console.log(`COUNT recitations=${sounds.length} phones=${new Set(sounds.map((f) => f.fileName.split("/")[0])).size} notes=${files.length - sounds.length}`);
console.log(`COUNT minutes=${(sounds.reduce((t, f) => t + f.contentLength, 0) / 32000 / 60).toFixed(1)} per-day=${days.map((d) => `${d}:${sounds.filter((f) => new Date(f.uploadTimestamp).toISOString().startsWith(d)).length}`).join(",")}`);
