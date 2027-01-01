// Backblaze B2's own interface. The key is limited to one bucket, which B2 names when it is asked who the key belongs to.
export async function calls(env) {
  const who = await fetch("https://api.backblazeb2.com/b2api/v4/b2_authorize_account", { headers: { Authorization: "Basic " + btoa(`${env.B2_KEY_ID}:${env.B2_APPLICATION_KEY}`) } });
  if (!who.ok) throw new Error(`Backblaze refused the key: ${who.status}`);
  const { accountId, authorizationToken, apiInfo: { storageApi } } = await who.json();
  const { buckets, capabilities } = storageApi.allowed; // no buckets: a key for all of them
  if (buckets?.length !== 1 && !env.CHECK) throw new Error("the key must be limited to one bucket");
  const call = async (name, body) => {
    const response = await fetch(`${storageApi.apiUrl}/b2api/v4/${name}`, { method: "POST", headers: { Authorization: authorizationToken }, body: JSON.stringify(body) });
    if (!response.ok) throw new Error(`${name}: ${response.status}`);
    return response.json();
  };
  return { account: accountId, bucket: buckets?.length === 1 ? buckets[0].id : undefined, capabilities, region: storageApi.s3ApiUrl, call };
}
