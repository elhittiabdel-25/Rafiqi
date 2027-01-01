// Checks that the storage is what the privacy policy says (.github/workflows/voices.yml): node check.mjs
import { calls } from "./b2.js";

const { account, bucket, region, call } = await calls(process.env);
const { buckets: [it] } = await call("b2_list_buckets", { accountId: account, bucketId: bucket });
const wrong = [
  [/\.eu-/.test(region), "the account is not in the EU Central region"],
  [it.bucketType === "allPrivate", "the bucket is not private"],
  [it.lifecycleRules.some((r) => r.fileNamePrefix === "" && r.daysFromUploadingToHiding > 0 && r.daysFromHidingToDeleting > 0 && r.daysFromUploadingToHiding + r.daysFromHidingToDeleting <= 731), "the bucket doesn't delete files after two years (Lifecycle Settings: hide after 730 days, delete 1 day later)"],
].filter(([ok]) => !ok).map(([, what]) => what);
console.log(wrong.length ? "WRONG: " + wrong.join("; ") : "private, in the European Union, emptied after two years");
process.exit(wrong.length ? 1 : 0);
