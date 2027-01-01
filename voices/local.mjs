// The receiving program on this computer, for the emulator trial (tools/try_app.py): node local.mjs <folder>
import { createServer } from "node:http";
import { mkdirSync, readdirSync, rmSync, statSync, writeFileSync } from "node:fs";
import worker from "./worker.js";

const folder = process.argv[2], file = (key) => `${folder}/${key.replace("/", "_")}`;
mkdirSync(folder, { recursive: true });
const VOICES = {
  put: async (key, body) => writeFileSync(file(key), new Uint8Array(await new Response(body).arrayBuffer())),
  delete: async (keys) => keys.forEach((key) => rmSync(file(key))),
  list: async ({ prefix = "" }) => ({ objects: readdirSync(folder).map((name) => ({ key: name.replace("_", "/"), size: statSync(`${folder}/${name}`).size })).filter((o) => o.key.startsWith(prefix)), truncated: false }),
};
createServer(async (request, response) => {
  const parts = [];
  for await (const part of request) parts.push(part);
  const body = request.method === "PUT" ? Buffer.concat(parts) : undefined;
  const { status } = await worker.fetch(new Request(`http://local${request.url}`, { method: request.method, headers: request.headers, body }), { VOICES, LIMITER: { limit: async () => ({ success: true }) } });
  response.writeHead(status).end();
}).listen(8080);
