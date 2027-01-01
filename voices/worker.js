// Receives the recitations that users choose to send (Improve.kt) and passes them on to a private storage space at Backblaze B2.
// Nothing can be read through it. A phone is known only by a random code it made itself; the storage has the code's hash, so
// seeing the storage is not enough to delete someone's recordings.
//   PUT    /<code>/<time>.txt or .wav   keeps one recitation; sent again, it replaces the first
//   DELETE /<code>                      deletes what was sent with this code; 202 means that there is more: ask again
import { calls } from "./b2.js";

const LARGEST = { wav: 96e6, txt: 1e6 }; // bytes; Cloudflare's own limit is 100 MB
const AT_ONCE = 40; // the free plan allows 50 calls to other servers for each request

const answer = (status) => new Response(null, { status });

export default {
  async fetch(request, env) {
    const path = new URL(request.url).pathname.match(/^\/([0-9a-f]{32})(?:\/(\d{13}\.(wav|txt)))?$/);
    if (!path) return answer(404);
    const [, code, name, kind] = path;
    if (!(await env.LIMITER.limit({ key: request.headers.get("cf-connecting-ip") ?? "" })).success) return answer(429);
    const hash = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(code));
    const voice = Array.from(new Uint8Array(hash), (b) => b.toString(16).padStart(2, "0")).join("") + "/";

    if (request.method === "PUT" && name) {
      const size = Number(request.headers.get("content-length"));
      if (!(size > 0)) return answer(411);
      if (size > LARGEST[kind]) return answer(413);
      const { bucket, call } = await calls(env);
      const place = await call("b2_get_upload_url", { bucketId: bucket });
      const kept = await fetch(place.uploadUrl, {
        method: "POST",
        headers: { Authorization: place.authorizationToken, "X-Bz-File-Name": voice + name, "Content-Type": "application/octet-stream", "X-Bz-Content-Sha1": "do_not_verify" },
        body: request.body.pipeThrough(new FixedLengthStream(size)), // a recitation is larger than the memory it may use
      });
      await kept.body?.cancel();
      // 403: the 10 free GB are full. Without a payment card Backblaze then refuses, so it can't cost money.
      // shortcut: a busy storage (503) is for the user to try again, as the sound has gone by; retry here if that happens often
      return answer(kept.ok ? 201 : kept.status === 403 ? 507 : 503);
    }
    if (request.method === "DELETE" && !name) {
      const { bucket, call } = await calls(env);
      const { files } = await call("b2_list_file_versions", { bucketId: bucket, prefix: voice, maxFileCount: AT_ONCE + 1 }); // replaced ones too
      await Promise.all(files.slice(0, AT_ONCE).map(({ fileId, fileName }) => call("b2_delete_file_version", { fileId, fileName })));
      return answer(files.length > AT_ONCE ? 202 : 204);
    }
    return answer(405);
  },
};
