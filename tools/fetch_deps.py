#!/usr/bin/env python3
"""Resolve and download Media3 dependency closure (AAR/JAR) via curl-friendly urllib.
Google Maven + Maven Central. Prints the resolved list."""
import hashlib, os, re, sys, urllib.request, xml.etree.ElementTree as ET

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
    req = urllib.request.Request(url, headers={"User-Agent": "zyro-deps"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return r.read()

def pom_url(g, a, v):
    path = g.replace(".", "/") + f"/{a}/{v}/{a}-{v}.pom"
    return [f"{GOOGLE}/{path}", f"{CENTRAL}/{path}"]

def artifact_urls(g, a, v, packaging):
    ext = "aar" if packaging == "aar" else "jar"
    path = g.replace(".", "/") + f"/{a}/{v}/{a}-{v}.{ext}"
    return ext, [f"{GOOGLE}/{path}", f"{CENTRAL}/{path}"]

resolved = {}
queue = list(SEEDS)
while queue:
    g, a, v = queue.pop(0)
    if (g, a) in SKIP:
        continue
    if (g, a) in resolved:
        if resolved[(g, a)][0] != v:
            print(f"FAIL version conflict {g}:{a} "
                  f"{resolved[(g, a)][0]} vs {v}", file=sys.stderr)
            sys.exit(1)
        continue
    pom = None
    for url in pom_url(g, a, v):
        try:
            pom = fetch(url); break
        except Exception:
            continue
    if pom is None:
        print(f"FAIL no POM for {g}:{a}:{v}", file=sys.stderr)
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
        if (dg, da) not in resolved:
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
