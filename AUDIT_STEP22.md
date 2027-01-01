# Step 22 Batch Audio — Audit

Date: 2027-01-01
Held local: v1.14.69 / versionCode 149
Published feed: v1.14.43 / versionCode 123, untouched
Release/push/APK/TXT to owner: none
Backup before step: `~/workspace/backups/zyro-compress/STEP21-v1.14.68-2027-01-01-1106-PKT/` (parent SHA-verified)
Device: NOT TESTED (Samsung S23 Plus / Android 17 / One UI 9.0 check pending)

## Team

- Product Manager: Step 22 only. Batch Audio gets its own screen and engine; no blind picker-to-job run, no second name, no release.
- UX Designer: screen-first on Home, Manager multi-select, Video Player menu, share, and Premium. Nothing starts until Extract is tapped. No-audio skips alone and never blocks the rest.
- UI Designer: Step 14 format cards and sticky bar, Step 05 summary/rows, one blue accent, deep blue `#1A63D9` behind small white text, dark and white surfaces, 48dp targets, wrapping labels.
- Brand Designer: header is exactly “Batch Audio”, no logo on the screen, developer credit remains Zayed Ali in changelog/app credit places.
- Developer: `BatchAudioEngine` implements `ToolEngine`; per-file jobs reuse Step 11 `AudioExtractEngine` through the shared queue.
- QA Tester: Step22Test plus full suite and signed build below; device behaviour remains NOT TESTED.
- Critic: reject-first review below; valid rejects fixed before completion.

## Critic reject-first findings and fixes

Initial state was rejected by both read-only helpers:

1. No Batch Audio screen or engine; picker immediately ran M4A-only conversion.
2. No persistent per-file state, resume, retry, pause gates, or done-never-redo.
3. No format choice despite Video Converter supporting M4A, MP3, WAV, and Opus.
4. No file list, thumbnail, duration, track choice, or explained no-audio row.
5. Failure reasons were discarded; duplicate names/selection and free space were not handled honestly.
6. Visible second name “Batch convert” existed in job/history/Premium paths.
7. MainActivity hard-coded `"Batch"` for scoped cancel, callback delivery, pause gates, and enqueue exemptions, so a naive Batch Audio queue integration would wedge or kill unrelated jobs.

Self-review after first implementation also rejected and fixed:

- Resume after adding files while paused now enqueues the newly added waiting files.
- Duplicate enqueue is prevented within the session; after restart, the duplicate-job guard chains the screen callback onto the restored durable job instead of failing the item.
- Queue callbacks capture the item object, not its list index, so removing a settled row cannot settle the wrong file.
- A free-space refusal no longer leaves the batch stuck in a started state.
- Restored bitrate is snapped to a real quality chip.
- Finished state has no duplicate sticky Extract button; finished actions live in one finished card.

## Engine

- `BatchAudioEngine` is pure Java and implements `ToolEngine<Item, Item>`, tool id `batchAudio`.
- States: WAITING, RUNNING, DONE, FAILED, CANCELLED, SKIPPED.
- Legal transitions only. DONE and SKIPPED are terminal; done files are never redone.
- DONE requires measured output bytes greater than zero. A restored DONE row without measured bytes is requeued rather than trusted.
- FAILED and CANCELLED can retry; SKIPPED no-audio rows never retry as audio jobs.
- Cancel-all settles only unsettled Batch Audio items; done files stay saved and counted.
- Resume after restart requeues RUNNING, preserves DONE/SKIPPED, and restores format, bitrate, copy mode, low-battery option, pause state, start time, track choice, output name, output URI/bytes, and error.
- Corrupt persisted rows are skipped; duplicate URIs are deduped on add and restore; cap is 100 files.
- Duplicate output names are made unique before starting, for example `clip.m4a`, `clip (2).m4a`, `clip (3).m4a`; done names are kept.
- Total progress is duration-weighted. ETA is labelled an estimate and is unknown until enough progress exists.
- Measured output and measured saved use DONE files only. Saved can be negative, for example WAV audio bigger than the source videos, and is never clamped.
- Estimate uses eligible waiting/running files only. If an eligible Fast-copy size is unknown, total estimate stays unknown instead of inventing a number.

## Screen and entries

- Own `BatchAudioScreen`; header exactly “Batch Audio”.
- Home/Premium resumes an unfinished persisted batch; otherwise the typed video Manager picker feeds the screen. Picker cancellation stays put.
- Manager multi-select videos, share multi-videos, and Video Player menu open the screen already loaded; Add videos remains available.
- Rows show 72×44 thumbnail, two-line name, duration, source size, estimated output, selected track label, Fast copy where true, status in words, running progress, measured Done size/name, and failure/skip reason.
- Multi-track videos get a 48dp track-change control. Default is the first track and the selected track is named on the row.
- Done rows offer Play and Use in another tool. Failed/cancelled rows offer Retry this file.
- Empty state, partial-access banner, probing state, blocked reason in visible text, and all-no-audio blocked state are present.
- Back/return keeps retained list, settings, and scroll; persisted state survives process death.

## Formats and quality

- One setting for all: M4A, MP3, WAV, or Opus, the same formats as Video Converter.
- Format cards show extension, when-to-use, eligible-only batch estimate or unknown, Selected word, no tick mark, and unavailable reason where the encoder is absent.
- AAC Fast copy is offered only into M4A and only where the selected track can really copy; AAC is never named MP3.
- Quality chips reuse the Step 11 ladder, default 192k, snapped to encoder limits.
- WAV has no bitrate chips and carries the large-file warning.
- Settings lock while the batch is running; adding more videos joins the queue.

## Queue, gates, save, history

- Every eligible file is its own shared-queue job labelled “Batch Audio”, with notification and durable queue persistence.
- Extract dispatch reuses `AudioExtractEngine`, saves to Music/ZyroCompress, runs SaveVerify, records Output history, and completes only after the saved audio is measured.
- Originals are never overwritten.
- Free space is checked against the batch estimate before starting; per-item gates pause at item start for thermal, low storage, and optional low battery instead of failing the file.
- Pause label is “Pause after this video”; Resume also joins files added while paused.
- Cancel all is scoped to Batch Audio jobs only and never cancels unrelated queued jobs.
- Callback delivery for route “Batch Audio” is always allowed to settle the screen; other routes keep the existing navigation guard.
- Old “Batch convert” history still canonicalizes to “Batch Audio”; no visible second name remains.
- Legacy blind `runBatchConvert` flow and dead `NewTools.batchConvert` section were removed after rewiring all entries.

## Evidence

- Step22Test: PASS, 89 checks.
- Full suite: 152/152 classes passed, failed: none.
- Build: signed with original key by `build-apk.sh`.
- APK: `dist/Zyro-Compress-v1.14.69.apk`
- APK size: 5,460,902 bytes (information only; quality first).
- APK SHA-256: `a76cacaec61e078738bd10ea63b5871f5ad003d606ec23b16157910c1eaf749a`
- `update.json`: still v1.14.43 / versionCode 123.

## NOT TESTED / known limits

Device NOT TESTED. Owner-phone checks still needed:

- 20 videos with one no-audio file: 19 succeed, 1 explained.
- Duplicate selection, duplicate names, multi-track change, and each format M4A/MP3/WAV/Opus.
- Pause after this video, Resume, Cancel all partial result, Retry failed/cancelled.
- Back keeps selection/settings/scroll; background during job; kill/reopen resume with done never redone.
- Empty, all-no-audio, unreadable, partial access, low storage, and 101-file cap behaviour.
- White/dark, 360dp, large font, TalkBack, and measured saved including WAV bigger than videos.

Known limits:

- Unreadable files are counted and explained in the add message rather than kept as rows.
- Screen rebuilds on item settle with scroll retained; TalkBack focus behaviour is device-pending.
- Existing Music file-name collisions still rely on the shared MediaStore save path, as with the other audio tools.

## Next

Step 23 GIF, backup first, held local, release only when owner says “Release”.
