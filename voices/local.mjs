// The receiving program on this computer, for the emulator trial (tools/try_app.py): node local.mjs <folder>
import { createServer } from "node:http";
import { mkdirSync, readdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { fake } from "./fake.mjs";
import worker from "./worker.js";

const folder = process.argv[2];
mkdirSync(folder, { recursive: true });
const path = (fileName) => `${folder}/${fileName.replace("/", "_")}`;
/** What is kept is also written to the folder, where the trial looks; like B2, a name shows its latest version. */
class Files extends Map {
  set(id, file) { writeFileSync(path(file.fileName), file.bytes); return super.set(id, file); }
  delete(id) { rmSync(path(this.get(id).fileName), { force: true }); return super.delete(id); }
}
const files = new Files();
readdirSync(folder).forEach((name, i) => files.set(`before ${i}`, { fileName: name.replace("_", "/"), bytes: readFileSync(`${folder}/${name}`) }));
fake(files);
createServer(async (request, response) => {
  const parts = [];
  for await (const part of request) parts.push(part);
  const body = request.method === "PUT" ? Buffer.concat(parts) : undefined;
  const world = { B2_KEY_ID: "id", B2_APPLICATION_KEY: "key", LIMITER: { limit: async () => ({ success: true }) } };
  const { status } = await worker.fetch(new Request(`http://local${request.url}`, { method: request.method, headers: request.headers, body }), world);
  response.writeHead(status).end();
}).listen(8080);
