# Audit v1.12.6 — duplicate / hidden tools

Version 1.12.6, versionCode 66. APK 4481678 bytes, SHA-256 `ba69b5bfa1618875201c0dab98cd24e8f20ec16c2cad829c8e50baa3df9578c4`, original key.
Tests: `./run-tests.sh` exit 0, 69 classes passed, Ui1126Test 17 checks. Device NOT TESTED.

## Inventory checked
Home hero/side/VIDEO/AUDIO/MORE, Compress grid, Files Manager/Finished + empty actions,
Settings sections, header Pro/bell/gear, notifications, share chooser, result actions,
every Screens route/function for dead or hidden screens.

## Duplicate found / removed
| Duplicate | Action |
|---|---|
| Hero Video Converter + AUDIO To Audio (same Extract Audio) | To Audio tile removed, hero only |
| Compress VIDEO/AUDIO/MORE repeating Home | Removed; Compress = 7 compress shortcuts + SAVED |
| History tile + Files Finished (same screen) | History tile removed |
| Hidden Audio Tools hub from Files Audio empty | Hub removed; direct Compress Audio |
| Premium header screen + Settings Premium screen | One Pro screen both entries |
| Dead homeLegacy/Quick Actions/Social Platforms code | Removed, no route used it |

## Distinct, renamed clear
Video Codec (MP4 codec), To M4A (audio to M4A), Batch Audio (many videos to audio),
Compress Audio (same name Home and Compress shortcut).

## Hidden surfaced
Activity was only in Compress MORE; now Home MORE.

## Kept with reason
Compress shortcuts intentional; Presets in Settings is its config place;
share chooser and result Compare are contextual entries, not separate tools.

Final status: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE (device NOT TESTED).
