# Zyro Compress crash relay

LIVE: https://zyro-crash-relay.zyroprimetools.workers.dev/report The app queues scrubbed crash
reports on the phone and uploads them here when the endpoint is
live; until then nothing leaves the phone and no report is lost.

## How it works

App crash / tool failure -> saved in app storage -> next app open
or internet return -> POST JSON to this Worker -> one issue per
distinct crash (hash) in a **private** GitHub repo, repeats add a
"Seen again" comment with device/version/time. The GitHub token
lives only as a Worker secret, never in the app.

## Deploy steps (owner approval first)

1. Create private repo `ZyroPrimeTools/zyro-compress-crashes`.
2. Create a fine-grained GitHub token: that repo only,
   Issues read/write, nothing else.
3. `wrangler secret put GITHUB_TOKEN` (paste token there, never
   in chat or in this repo).
4. `wrangler deploy` from this folder.
5. Put the deployed `https://...workers.dev/report` URL into
   `CrashReporter.RELAY_ENDPOINT` (one constant) and release.

## Safety

- 32 KB body limit, per-IP rate limit, hash validation.
- Reports contain no file names, paths, media or identifiers;
  the app scrubs before saving and the relay truncates fields.
- Users can turn reporting off in Settings > Privacy Policy.
