# Pipeline speed — exact workflow changes (owner 2027-01-01)
Rules check: quality, design, no-break, testing

Owner: "jo time lene wali cheez hai usko kam kar do taake fixes
aur updates jaldi hoti rahein." Quality cut zero: har check
waisa hi chalega, sirf dobara ka kaam cache/parallel hoga.

## Measured now (parent reports)
- Verify ~12m41s (#346), signed release ~2m11-27s.
- Feed push (update.json only) phir poora verify chalata hai.
- LAME+NDK 4 dafa banta hai (verify 3 jobs + release).
- fetch_deps POM network har dafa; koi cache kahin nahi.
- Emulator sleep 12 x3; smoke jobs instrumented tests ke
  baad serial (unhein sirf APK chahiye).

## Already done in code (held local, no workflow edit)
- tools/fetch_deps.py: pinned deps.sha256 poora present +
  hash match ho to network skip (0.25s local measured).
  Missing/mismatch par full resolve, quality same.
- gradle.properties: org.gradle.caching + parallel true.
- App Tool1: picker load/Done probe scanExecutor par
  (thumbnail queue ke peeche nahi), pehli grid 45 cells.

## Parent browser: remote workflows par apply karein
Remote local se diverged hai — pehle remote YAML parh kar
yehi changes wahan ke structure mein lagayein. Connector
workflows edit nahi kar sakta (403).

### 1. Feed push par verify band (sab se bara win)
verify.yml trigger:
```yaml
on:
  push:
    branches: [main]
    paths-ignore:
      - 'update.json'
```
Sirf update.json. .md ignore NA karein (tests docs assert
karte hain). Release gate tag SHA ke push verify par hai,
feed commit uske baad alag hai, gate safe rehta hai.

### 2. LAME cache (4 jagah: verify java/android/manual + release)
Har LAME build step se pehle, aur build step par if:
```yaml
      - name: Cache LAME native libraries
        id: lame-cache
        uses: actions/cache@v4
        with:
          path: app/src/main/jniLibs
          key: lame-3.100-ndk28.2.13676358-arm-${{ hashFiles('tools/build_lame.sh', 'native/zyro_lame_jni.c') }}
      - name: Build LAME MP3 native libraries (both ABIs, 16 KB aligned)
        if: steps.lame-cache.outputs.cache-hit != 'true'
        run: |
          # existing block unchanged
```
Android debug job (x86_64 bhi) key suffix alag:
`lame-3.100-ndk28.2.13676358-arm-x86-${{ hashFiles(...) }}`
restore-keys NA dein (galat ABI hit ka risk).
Hit par NDK install + SourceForge curl + clang build skip.

### 3. deps cache (java + manual jobs)
```yaml
      - name: Cache fetched dependencies
        uses: actions/cache@v4
        with:
          path: deps
          key: deps-${{ hashFiles('deps.sha256', 'tools/fetch_deps.py') }}
```
Fetch step waisa hi rakhein: script cache hit par hash
verify karke 0.25s mein nikal jata hai.

### 4. Gradle daemon reuse (android debug job)
Dono gradle calls se `--no-daemon` hataein
(assembleDebug + connectedDebugAndroidTest), setup-gradle
cache default on hai. Release gradle call bhi same.

### 5. sleep 12 -> poll (3 emulator scripts)
```bash
for i in $(seq 1 30); do
  APP_PID="$(adb shell pidof com.zyro.compress | tr -d '\r' | xargs)"
  [ -n "$APP_PID" ] && break
  sleep 1
done
test -n "$APP_PID" || { adb logcat -d -t 5000 | tail -n 240; exit 1; }
```

### 6. Release concurrency (cancel kabhi nahi)
release.yml top level:
```yaml
concurrency:
  group: zyro-compress-release-${{ github.ref }}
  cancel-in-progress: false
```
Verify mein concurrency cancel-in-progress pehle se hai.

### 7. Dusra round (alag change, pehle 1-6 measure karein)
- android-debug-build ko build-only + api30 tests alag job,
  teeno emulator jobs parallel (critical path cut).
- AVD cache actions/cache ~/.android/avd key api-level,
  emulator-options mein -no-snapshot-save.
- ffmpeg fixture repo/artifact se, apt-install hataein.

## Na karein (quality cut hoga)
- Manual-build smoke ko schedule/paths par dhakelna.
- Instrumented/theme-QA/smoke checks hatana.
- Configuration-cache (unverified is project par).

## Expected (estimate, pehli cached run se confirm karein)
- Feed push: ~12m -> 0.
- Verify cached: LAME/NDK/deps/Gradle cache se kai minute
  kam; exact number pehli run ke step timings se.
- Signed release: LAME cache se ~2m se kam.
