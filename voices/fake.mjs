// Backblaze B2 in memory or in a folder, for the tests and for local.mjs: as much of it as b2.js and worker.js use.
export function fake(files = new Map()) {
  const state = { files, full: false, busy: false, calls: 0 };
  let last = 0;
  const json = (body, status = 200) => new Response(JSON.stringify(body), { status });
  globalThis.FixedLengthStream ??= class extends TransformStream { constructor() { super(); } }; // Cloudflare's own
  globalThis.fetch = async (url, { body, headers } = {}) => {
    state.calls++;
    const name = new URL(url).pathname.split("/").pop();
    if (name === "b2_authorize_account") {
      if (headers.Authorization !== "Basic " + btoa("id:key")) return json({}, 401);
      return json({ accountId: "me", authorizationToken: "token", apiInfo: { storageApi: { apiUrl: "https://b2.test", s3ApiUrl: "https://s3.eu-central-003.b2.test", allowed: { buckets: [{ id: "one", name: "voices" }] } } } });
    }
    if (name === "upload") {
      if (headers.Authorization !== "up") return json({}, 401);
      const bytes = new Uint8Array(await new Response(body).arrayBuffer());
      if (state.full || state.busy) return json({}, state.full ? 403 : 503);
      files.set(`${++last}`, { fileName: headers["X-Bz-File-Name"], bytes });
      return json({});
    }
    if (headers.Authorization !== "token") return json({}, 401);
    const asked = JSON.parse(body);
    if (name === "b2_get_upload_url") return json({ uploadUrl: "https://b2.test/upload", authorizationToken: "up" });
    if (name === "b2_list_file_versions") return json({ files: [...files].filter(([, f]) => f.fileName.startsWith(asked.prefix)).slice(0, asked.maxFileCount).map(([fileId, f]) => ({ fileId, fileName: f.fileName })) });
    if (name === "b2_delete_file_version") return json({}, files.delete(asked.fileId) ? 200 : 400);
    return json({}, 404);
  };
  return state;
}
