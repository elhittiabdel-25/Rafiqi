// Receives the recitations that users choose to send (Improve.kt) and keeps them in a private storage space. Nothing can be
// read through it. A phone is known only by a random code it made itself; the storage has the code's hash, so seeing the storage
// is not enough to delete someone's recordings.
//   PUT    /<code>/<time>.txt or .wav   keeps one recitation; sent again, it replaces the first
//   DELETE /<code>                      deletes everything that was sent with this code
const LARGEST = { wav: 96e6, txt: 1e6 }; // bytes; Cloudflare's own limit is 100 MB
const FULL = 9e9; // the first 10 GB are free: it refuses more rather than cost money

const answer = (status) => new Response(null, { status });

async function all(bucket, prefix) {
  const found = [];
  let page;
  do {
    page = await bucket.list({ prefix, cursor: page?.cursor });
    found.push(...page.objects);
  } while (page.truncated);
  return found;
}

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
      // shortcut: it adds up the whole storage each time, which the free plan allows up to some 50,000 files; past that it refuses
      const used = (await all(env.VOICES)).reduce((sum, file) => sum + file.size, 0);
      if (used + size > FULL) return answer(507);
      await env.VOICES.put(voice + name, request.body);
      return answer(201);
    }
    if (request.method === "DELETE" && !name) {
      const keys = (await all(env.VOICES, voice)).map((file) => file.key);
      while (keys.length) await env.VOICES.delete(keys.splice(0, 1000));
      return answer(204);
    }
    return answer(405);
  },
};
