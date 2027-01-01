#!/usr/bin/env python3
"""Resolve and download Media3 dependency closure (AAR/JAR) via curl-friendly urllib.
Google Maven + Maven Central. Prints the resolved list."""
import hashlib, os, re, sys, time, urllib.error, urllib.request, xml.etree.ElementTree as ET

ROOT = os.path.join(os.path.dirname(__file__), "..", "deps")
GOOGLE = "https://dl.google.com/dl/android/maven2"
CENTRAL = "https://repo1.maven.org/maven2"
NS = {"m": "http://maven.apache.org/POM/4.0.0"}

SEEDS = [
    ("androidx.media3", "media3-transformer", "1.11.2"),
    ("androidx.media3", "media3-exoplayer", "1.11.2"),
    ("androidx.media3", "media3-effect", "1.11.2"),
    ("androidx.media3", "media3-common", "1.11.2"),
    ("androidx.annotation", "annotation", "1.9.1"),
    ("androidx.exifinterface", "exifinterface", "1.3.6"),
    ("androidx.heifwriter", "heifwriter", "1.1.0"),
]

# Compile-only annotation jars not needed at runtime / dex time.
SKIP = {
    ("org.checkerframework", "checker-qual"),
    ("com.google.errorprone", "error_prone_annotations"),
    ("com.google.j2objc", "j2objc-annotations"),
    ("org.jetbrains", "annotations"),
    ("androidx.annotation", "annotation-experimental"),
    # Guava 33.3.1-android already contains ListenableFuture.class.
    # The legacy standalone listenablefuture:1.0 jar duplicates it and
    # causes D8 duplicate-class failures in the manual build path.
    ("com.google.guava", "listenablefuture"),
}

def fetch(url):
    """Fetch with retries: CI runners intermittently get connection
    resets / 5xx from Maven hosts (verify #343: kotlin-stdlib POM
    failed on both hosts in one pass). A 404 is final for that host;
    transient errors retry with backoff before giving up."""
    last = None
    for attempt in range(4):
        req = urllib.request.Request(url, headers={"User-Agent": "zyro-deps"})
        try:
            with urllib.request.urlopen(req, timeout=60) as r:
                return r.read()
        except urllib.error.HTTPError as e:
            last = e
            if e.code == 404:
                raise
        except Exception as e:
            last = e
        if attempt < 3:
            time.sleep(2 * (attempt + 1))
    raise last

def repo_order(g):
    # AndroidX / Google artifacts live on Google Maven; everything
    # else (kotlin-stdlib, coroutines, guava...) is Maven Central
    # first so a Google 404 never masks a Central transient error.
    if g.startswith(("androidx.", "com.google.android", "com.android")):
        return [GOOGLE, CENTRAL]
    return [CENTRAL, GOOGLE]

def pom_url(g, a, v):
    path = g.replace(".", "/") + f"/{a}/{v}/{a}-{v}.pom"
    return [f"{repo}/{path}" for repo in repo_order(g)]

def artifact_urls(g, a, v, packaging):
    ext = "aar" if packaging == "aar" else "jar"
    path = g.replace(".", "/") + f"/{a}/{v}/{a}-{v}.{ext}"
    return ext, [f"{repo}/{path}" for repo in repo_order(g)]

def version_key(v):
    """Comparable key for Maven-ish versions, e.g. 1.9.1 > 1.6.0,
    33.3.1-android > 33.3.0, 1.0 > 1.0-rc1. Numeric segments
    compare numerically; a release outranks a qualifier."""
    parts = re.split(r"[.\-]", v)
    key = []
    for part in parts:
        if part.isdigit():
            key.append((1, int(part), ""))
        else:
            key.append((0, 0, part))
    # Pad so 1.9 and 1.9.0 compare equal, release > qualifier.
    while len(key) < 4:
        key.append((1, 0, ""))
    return key

# Speed (owner 2027-01-01: fixes/updates jaldi hon): when the
# pinned deps.sha256 manifest is already fully present in deps/
# with matching hashes (CI actions/cache restore, or a repeat
# local run), skip every POM network fetch. The manifest is the
# pinned truth; any missing/mismatched file falls through to
# the full resolve below, so quality never drops.
_manifest = os.path.join(os.path.dirname(__file__), "..",
                         "deps.sha256")
if os.path.exists(_manifest):
    _expected = {}
    for _line in open(_manifest):
        _parts = _line.split()
        if len(_parts) == 2:
            _expected[_parts[1]] = _parts[0]
    if _expected and all(
            os.path.exists(os.path.join(ROOT, _name))
            and hashlib.sha256(open(os.path.join(ROOT, _name),
                                    "rb").read()).hexdigest()
                == _sha
            for _name, _sha in _expected.items()):
        print(f"deps cache hit: {len(_expected)} pinned "
              f"artifacts verified, network skipped")
        sys.exit(0)

resolved = {}
queue = list(SEEDS)
while queue:
    g, a, v = queue.pop(0)
    if (g, a) in SKIP:
        continue
    if (g, a) in resolved:
        current = resolved[(g, a)][0]
        if current == v:
            continue
        # Version conflict: keep the highest version, the
        # same rule Gradle applies. A lower transitive
        # version never downgrades a seed (e.g. annotation
        # seed 1.9.1 vs transitive 1.6.0 keeps 1.9.1); a
        # higher one wins and is re-resolved below so its
        # own dependencies are followed.
        if version_key(v) <= version_key(current):
            print(f"keep {g}:{a}:{current} over {v}")
            continue
        print(f"upgrade {g}:{a}:{current} -> {v}")
    pom = None
    errors = []
    for url in pom_url(g, a, v):
        try:
            pom = fetch(url); break
        except Exception as e:
            errors.append(f"{url} -> {e}")
    if pom is None:
        print(f"FAIL no POM for {g}:{a}:{v}: " + "; ".join(errors),
              file=sys.stderr)
        sys.exit(1)
    root = ET.fromstring(pom)
    packaging = root.findtext("m:packaging", "jar", NS)
    resolved[(g, a)] = (v, packaging)
    for dep in root.findall("m:dependencies/m:dependency", NS):
        dg = dep.findtext("m:groupId", "", NS)
        da = dep.findtext("m:artifactId", "", NS)
        dv = dep.findtext("m:version", "", NS)
        scope = dep.findtext("m:scope", "compile", NS)
        optional = dep.findtext("m:optional", "false", NS)
        if scope in ("test", "provided") or optional == "true":
            continue
        if not dv or dv.startswith("[") or dv.startswith("$"):
            continue
        queue.append((dg, da, dv))

os.makedirs(ROOT, exist_ok=True)
for (g, a), (v, packaging) in sorted(resolved.items()):
    ext, urls = artifact_urls(g, a, v, packaging)
    dest = os.path.join(ROOT, f"{a}-{v}.{ext}")
    if not os.path.exists(dest):
        data = None
        for url in urls:
            try:
                data = fetch(url); break
            except Exception as e:
                last = e
        if data is None:
            print(f"FAIL {g}:{a}:{v} {last}", file=sys.stderr); sys.exit(1)
        with open(dest, "wb") as f:
            f.write(data)
    # SHA-256 manifest verification (D-28).
    manifest = os.path.join(os.path.dirname(__file__), "..",
                            "deps.sha256")
    expected = {}
    if os.path.exists(manifest):
        for line in open(manifest):
            parts = line.split()
            if len(parts) == 2:
                expected[parts[1]] = parts[0]
    name = os.path.basename(dest)
    if name in expected:
        actual = hashlib.sha256(open(dest, "rb").read()).hexdigest()
        if actual != expected[name]:
            print(f"FAIL checksum {name}", file=sys.stderr)
            sys.exit(1)
    print(f"{g}:{a}:{v}:{packaging} -> {name}")
print(f"TOTAL {len(resolved)} artifacts in {ROOT}")
