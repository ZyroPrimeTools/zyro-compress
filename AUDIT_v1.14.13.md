# Zyro Compress v1.14.13 / versionCode 93 — HELD audit

Status: local HELD only. Nothing released, published or pushed.
`update.json` untouched (still v1.14.11). APK/TXT not sent to owner.
Includes held v1.14.12 palette revert.

## Owner direction
Duplicate title fix, preview approved. Pasand na aaya to wapas
hoga, is liye sirf yehi change. Har tool screen par naam sirf
ek dafa header mein, neeche bara dohra title hatao. Compress
tab par upar Compress, neeche COMPRESS label hatao, tools
seedha. Poori app audit jahan naam do dafa. SAVED jaisay alag
section labels rehne do. Colours pehle walay (v1.14.12).

## Audit (header + body same name)
Found and removed:
- Video tools (`renderTool`): backHeader(toolName) +
  editorialHead "VIDEO TOOL" / toolName — duplicate removed,
  player starts straight under header.
- Audio tools (`renderAudioTool`, incl. Extract Audio):
  backHeader(toolName) + editorialHead "AUDIO TOOL" /
  toolName — duplicate removed.
- Compress tab (`compressHub`): header "Compress" +
  sectionTitle "COMPRESS" — label and its spacer removed,
  tools start straight; SAVED section kept.
- Working screen (`runToolJob`): backHeader(title) +
  20sp title text — duplicate removed, note stays.
- Fade: backHeader "Fade in/out" + "Fade in and out" 20sp —
  duplicate removed, guidance text stays.
- Ringtone: backHeader "Ringtone" + "Set ringtone" 20sp —
  duplicate removed, guidance text stays.

Checked, no duplicate name, left alone:
- Home (Zyro Compress header, VIDEO/AUDIO/MORE sections),
  Files/Output Folder, Activity, Smart Scan, Compare,
  Merge list, Setup (Platform/Quick/Custom small label only),
  Notifications, Pro, Settings + sub-pages (Save location,
  Presets, Video & Audio, Theme, Updates, Privacy),
  Batch (header "Batch · N videos", body headline is a
  different line, not the name repeated).
- Spacing: removed titles took their spacers with them;
  no empty gap left. Layout/functionality/colours unchanged.

## Files
- `Screens.java` (only duplicate titles removed),
  `Logic.java` changelog, gradle+manifest 93/1.14.13.
- New `tests/Ui11413Test.java` (21 checks), run-tests.sh;
  older tests version/changelog shifted, three Compress-hub
  assertions updated to the one-name rule.
- `ZYRO_COMPRESS_COMPLETE_LIST.txt` updated.

## Evidence
- `./run-tests.sh` exit 0, **96 classes passed**, failed:
  none. Ui11413Test 21 checks.
- Full-source compile PASS via build-apk.sh (aapt2, javac,
  d8, zipalign OK, apksigner v2+v3 verify, original key,
  fail-closed).
- APK: `Zyro-Compress-v1.14.13.apk`, 4,539,022 bytes,
  SHA-256
  `5926fe048e60dbc55fc3f99a6fe2db9891ca5a2502132ee0a98a9f757561367f`,
  package `com.zyro.compress`, versionCode 93,
  versionName 1.14.13, minSdk 24, targetSdk 36.

## NOT TESTED
Device NOT TESTED — one-name screens on owner's Samsung
S23 Plus pending. Not claimed perfect.
