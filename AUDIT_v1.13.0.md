# Audit v1.13.0 (versionCode 70)

## Scope
1. Manager connected to every tool by type, no leaving app.
2. Device/system picker option at picker top folder icon.
3. Back step-by-step everywhere; only Home exits.

## Root causes CONFIRMED in code
- pickVideo/pickAudio/pickImage/pickVideos launched ACTION_OPEN_DOCUMENT directly, so most tools left Zyro manager. Only merger/fade/ringtone/cover-audio/batch-convert/hero used the manager. No image manager existed.
- showMain cleared navStack even when used as a Back rebuild, collapsing every deeper step to a main tab. Settings sub-pages, Presets, Privacy and Result bypassed the stack with custom return routes. Generic route names collapsed distinct screens. Manager folder/selection/search and Files Finished had no local Back step.

## Fixes IMPLEMENTED
- Typed manager KIND_VIDEO/KIND_AUDIO/KIND_IMAGE: query, tabs, folders, search, preview and permission per type. Files browse Recent/Videos/Audio/Images/Folders.
- All tool routes audited: video tools videos only, audio tools audio only, Image/Cover image images only, merge/batch multi correct type, Compare/setup change-file video manager.
- One system picker only, behind the top Device folder pill, MIME by type, cancel returns to manager.
- Local Back handler tied to screen root; manager search/selection/folder/tab, Files Finished, Settings search, Smart Scan selection. Unique stack routes for picker/setup/tool/audio tool/batch/compare/merge/settings/result. Dialogs cancelable. Back rebuild preserves stack.

## Evidence
- bash ./run-tests.sh: 73 classes PASS, failed none. Ui1130Test 30 checks.
- APK dist/Zyro-Compress-v1.13.0.apk, 4,498,062 bytes, SHA-256 f252494499a3343c27f28764231636ce753a19b5dd61b7705e6360f0d247fd74, package com.zyro.compress, versionCode 70, versionName 1.13.0, minSdk 24, targetSdk 36, zipalign OK, v2/v3 signing verified, original key.
- READ_MEDIA_IMAGES added for image manager.

## Status
- Requirements: IMPLEMENTED — VERIFICATION INCOMPLETE (device NOT TESTED).
- Final: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE.
- Not published by subagent; parent publishes Release Latest then update.json.
