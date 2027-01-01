// Checks the keys, and that the storage is what the privacy policy says (.github/workflows/voices.yml): node check.mjs
// It says all that is wrong at once. The log is public: it shows no name, address or key.
import { calls } from "./b2.js";

const { CLOUDFLARE_ACCOUNT_ID: cloudflare, CLOUDFLARE_API_TOKEN: token } = process.env;
const wrong = [];
const must = (ok, what) => { console.log(ok ? "ok   " : "WRONG", what); if (!ok) wrong.push(what); };

const workers = await fetch(`https://api.cloudflare.com/client/v4/accounts/${cloudflare}/workers/subdomain`, { headers: { Authorization: `Bearer ${token}` } });
const answer = await workers.json().catch(() => ({}));
must(workers.ok, `Cloudflare accepts the token for this account (${workers.status} ${(answer.errors ?? []).map((e) => e.code)})`);
if (workers.ok) must(Boolean(answer.result?.subdomain), "the Cloudflare account has its workers.dev address");

const { account, bucket, region, capabilities, call } = await calls({ ...process.env, CHECK: true });
must(Boolean(bucket), "the Backblaze key is limited to one bucket");
for (const need of ["listFiles", "writeFiles", "deleteFiles"]) must(capabilities.includes(need), `the Backblaze key may ${need}`);
must(/\.eu-/.test(region), "the Backblaze account is in the EU Central region");
const { buckets } = await call("b2_list_buckets", { accountId: account, bucketId: bucket });
must(buckets.length === 1, `there is one bucket to check (${buckets.length})`);
for (const it of buckets) {
  must(it.bucketType === "allPrivate", "the bucket is private");
  must(it.lifecycleRules.some((r) => r.fileNamePrefix === "" && r.daysFromUploadingToHiding > 0 && r.daysFromHidingToDeleting > 0 && r.daysFromUploadingToHiding + r.daysFromHidingToDeleting <= 731),
    `the bucket deletes files after two years: hide after 730 days, delete 1 day later (now ${JSON.stringify(it.lifecycleRules.map((r) => [r.fileNamePrefix, r.daysFromUploadingToHiding, r.daysFromHidingToDeleting]))})`);
}
process.exit(wrong.length ? 1 : 0);
