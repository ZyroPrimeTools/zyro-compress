// Zyro Compress crash relay (Cloudflare Worker).
//
// The app POSTs one scrubbed crash report here. This relay is the
// ONLY place the GitHub token exists (Worker secret GITHUB_TOKEN);
// the app never carries it. Each distinct crash (by hash) becomes
// one issue in the PRIVATE repo GITHUB_REPO ("owner/repo"); repeats
// add a count comment instead of a new issue, so old and new
// crashes collect in one place and fixing stays easy.
//
// Deploy (when ready, not before):
//   1. Create a private repo, e.g. ZyroPrimeTools/zyro-compress-crashes
//   2. Fine-grained token: that repo only, Issues read/write
//   3. wrangler secret put GITHUB_TOKEN
//   4. Set GITHUB_REPO in wrangler.toml, wrangler deploy
//   5. Put the worker URL in CrashReporter.RELAY_ENDPOINT

const MAX_BODY = 32 * 1024; // reports are small; refuse bigger
const RATE_WINDOW_MS = 60 * 1000;
const RATE_MAX = 20; // per IP per minute
const rate = new Map();

function json(status, obj) {
  return new Response(JSON.stringify(obj), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function clean(value, max) {
  return String(value ?? "").slice(0, max);
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method !== "POST" || url.pathname !== "/report") {
      return json(404, { error: "not found" });
    }
    const ip = request.headers.get("cf-connecting-ip") || "unknown";
    const now = Date.now();
    const hits = (rate.get(ip) || []).filter(
      (t) => now - t < RATE_WINDOW_MS);
    if (hits.length >= RATE_MAX) {
      return json(429, { error: "rate limited" });
    }
    hits.push(now);
    rate.set(ip, hits);

    const text = await request.text();
    if (text.length > MAX_BODY) {
      return json(413, { error: "too large" });
    }
    let r;
    try {
      r = JSON.parse(text);
    } catch {
      return json(400, { error: "bad json" });
    }
    const hash = clean(r.hash, 32);
    if (!/^[a-f0-9]{8,32}$/.test(hash)) {
      return json(400, { error: "bad hash" });
    }
    const kind = r.kind === "tool_error" ? "tool_error" : "crash";
    const tool = clean(r.tool, 80) || "unknown tool";
    const errorType = clean(r.errorType, 200) || "Unknown";
    const title = `[${kind}] ${tool}: ${errorType} (${hash})`;

    const gh = (path, init = {}) =>
      fetch(`https://api.github.com${path}`, {
        ...init,
        headers: {
          authorization: `Bearer ${env.GITHUB_TOKEN}`,
          accept: "application/vnd.github+json",
          "user-agent": "zyro-crash-relay",
          ...(init.headers || {}),
        },
      });

    // Dedupe: same hash already tracked? List (not search) so a
    // crash repeated seconds later still finds its issue; search
    // indexing lags and would create duplicates.
    const search = await gh(
      `/repos/${env.GITHUB_REPO}/issues?state=open&per_page=100`);
    if (!search.ok) return json(502, { error: "github search" });
    let found = (await search.json()).find(
      (i) => !i.pull_request && i.title.includes(`(${hash})`));
    if (!found) {
      // GitHub's issue list can lag a second behind a just-created
      // issue; one short recheck stops same-second duplicates.
      await new Promise((res) => setTimeout(res, 2000));
      const again = await gh(
        `/repos/${env.GITHUB_REPO}/issues?state=open&per_page=100`);
      if (again.ok) {
        found = (await again.json()).find(
          (i) => !i.pull_request && i.title.includes(`(${hash})`));
      }
    }

    const detail = [
      `**Kind:** ${kind}`,
      `**Tool:** ${tool}`,
      `**Screen:** ${clean(r.screen, 120)}`,
      `**Error:** ${errorType}`,
      `**Message:** ${clean(r.message, 500)}`,
      `**App:** ${clean(r.appVersion, 40)}`,
      `**Device:** ${clean(r.device, 120)}`,
      `**Android:** ${clean(r.android, 60)}`,
      `**Time:** ${clean(r.time, 60)}`,
      `**Last actions:** ${(Array.isArray(r.breadcrumbs)
        ? r.breadcrumbs.slice(0, 20).map((b) => clean(b, 120))
        : []).join(" > ")}`,
      "",
      "```",
      clean(r.stackTrace, 12000),
      "```",
    ].join("\n");

    if (found) {
      const res = await gh(
        `/repos/${env.GITHUB_REPO}/issues/${found.number}/comments`,
        { method: "POST",
          body: JSON.stringify({ body: `Seen again.\n\n${detail}` }) });
      if (!res.ok) return json(502, { error: "github comment" });
      return json(200, { ok: true, issue: found.number,
        deduped: true });
    }
    const res = await gh(`/repos/${env.GITHUB_REPO}/issues`, {
      method: "POST",
      body: JSON.stringify({
        title,
        body: detail,
        labels: ["crash", kind],
      }),
    });
    if (!res.ok) return json(502, { error: "github create" });
    const issue = await res.json();
    return json(201, { ok: true, issue: issue.number });
  },
};
