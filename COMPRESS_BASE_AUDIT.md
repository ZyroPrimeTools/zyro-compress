# Compress base ZIP audit (owner file, 2027-01-01)
Rules check: quality, design, no-break, testing

Method: sandboxed parsers only, code NOT run, no proprietary
code/assets/branding copied into Zyro. Learnings only, original
implementation.
File: Compress-base_43_1h27.zip, 17 MB,
SHA-256 77750d114e07af7077f3d063a6a3b019f03e59daf49f852e8945a26108c0703f

## What it is
- NOT source code. It is the extracted base split APK contents:
  AndroidManifest.xml (binary), classes.dex + classes2 + classes3,
  res/, resources.arsc, META-INF version files. 208 entries,
  56.8 MB uncompressed.
- Package: compress.joshattic.us, versionName 1.7.0 (manifest
  strings), single MainActivity, SEND/VIEW video/* intents
  (share/open-with entry), FileProvider.
- AGP 9.5.2 app metadata, baseline profile present
  (assets/dexopt/baseline.prof) = startup smoothness investment.

## Stack (from aboutlibraries.json, 88 libraries)
- Kotlin 2.4.21, coroutines 1.9.0, serialization-json 1.11.0.
- Jetpack Compose BOM 2026.09.00: ui/foundation/animation
  1.12.1, Material3 1.4.0, material-icons extended 1.7.8.
- Media3 1.11.0: transformer, exoplayer, effect, muxer,
  extractor, container, decoder, datasource, common, database.
- Lifecycle ViewModel 2.10.0, activity-compose, window 1.5.0,
  aboutlibraries 15.3.0 (licenses screen), emoji2, profileinstaller.
- NO FFmpeg, NO native .so in base split. Engine is
  Media3 Transformer + device MediaCodec hardware encoders,
  same family as Zyro. Custom pieces visible by class names:
  MediaExtractorAssetLoader (own AssetLoader), VolumeAudioProcessor
  (own audio processor for volume), DeviceWorkarounds,
  HardwareUtils/HardwareInfo (encoder capability probing),
  buildCompressionPlan + CompressionPlan + TrackProbe +
  probeTracksCached (plan-then-encode architecture).

## Structure (class-name evidence)
- model: CompressorUiState, QualityPreset/QualityPresetConfig,
  TargetSizePreset, DefaultVideoConfig/DefaultAudioConfig,
  FilenameSegment (custom output filename tokens),
  VideoPickerMode, SearchableSetting.
- viewmodel: CompressorViewModel single state holder,
  startCompression, saveToGallery/saveToUri/saveToCustomTree,
  deleteOriginalVideo, clearCache, preset CRUD
  (add/update/delete/reset/load TargetSizePreset, sorted).
- ui/screens: EmptyScreen, ConfigScreen, CompressingScreen,
  ResultScreen, CompressionFailedScreen (dedicated failure UI).
- ui/tabs: PresetsTab, VideoOptionsTab, AudioOptionsTab.
- ui/components: InfoCard (OriginalInfo/EstimatedInfo/CompactInfo),
  SelectionChip, CheckboxRow, InfoDialog, TargetSizeWarning
  (+ SuggestionRow), WhatsNewDialog.
- settings: Settings/Display/Video/Audio/Presets/About/Licenses
  screens, searchable settings, editable quality + target presets.
- utils: MotionUtils (scaleOnPress, expressiveScale),
  FileUtils, DeleteMediaResult (Success/Failed/RequiresUserConsent).

## Flow
Empty (+ circle, saved-storage footer) -> picker sheet
(Videos/Collections, VideoPickerMode) -> Config (InfoCard
Original vs Estimated, Presets/Video/Audio segmented tabs,
sticky Start) -> Compressing (thumbnail, live MB, thin bar,
Cancel) -> Result (check, sizes, Share/Saved/Delete original/
Compress another) or CompressionFailed screen. Settings gear
with defaults for video/audio/presets/display, filename tokens,
custom save folder tree, cache clear, What's New, licenses.

## Estimate / target logic (inferred, labelled LIKELY)
- CompressionPlan built before encode from TrackProbe data;
  estimate = planned video bitrate + audio bitrate over duration
  (+ container overhead), shown live in InfoCard with % saved.
- Target presets editable/persisted; TargetSizeWarning with
  SuggestionRow when target impossible, suggesting nearest
  sensible size instead of silent quality destruction.
- Quality presets are configs (resolution/fps/bitrate policy),
  editable in settings, defaults separate for video/audio.
- HardwareInfo/DeviceWorkarounds: encoder capability + per-device
  quirks checked before planning (bitrate mode support etc.).

## Smoothness approach
- Compose declarative UI: single UiState + StateFlow, recomposition
  only where state changed = no manual repaint ghost by design.
- MotionUtils scaleOnPress/expressiveScale: press feedback scale.
- Material3 ModalBottomSheet (drag handle native), SegmentedButton,
  SelectionChip, animateBorderStrokeAsState, Crossfade/Animated
  content from compose-animation, spring/tween defaults.
- Baseline profile + profileinstaller for cold-start smoothness.
- Google Sans Flex variable font bundled (4.15 MB) for typography.

## Permissions
READ_MEDIA_VIDEO, READ_MEDIA_VISUAL_USER_SELECTED (Android 14
partial access), WAKE_LOCK (long encode), DUMP (profileinstaller
only). No internet permission visible in manifest strings,
no ads/tracking libraries in the 88. Privacy-clean like Zyro.

## Why 17 MB (Zyro ~4.75 MB)
- 3 dex files 52 MB uncompressed: Compose + Material3 +
  material-icons-extended (thousands of icons) + Media3 full set
  + Kotlin/coroutines/serialization. Icons-extended alone is
  several MB of dex.
- Bundled variable font 4.15 MB.
- No native code, so size is framework, not engine. Their single
  tool carries a whole UI framework; Zyro 27 tools share Java +
  platform Views + Media3 only. Size != engine quality, confirmed.

## Zyro Tool 1 gaps vs this (honest)
1. State architecture: theirs single UiState/ViewModel; Zyro
   Tool1 view-code state scattered = ghost/repaint bug class.
   Learning: one immutable state object per tool, render from it.
2. Plan object: CompressionPlan + probe cache before encode;
   Zyro estimate/encode paths can diverge. Learning: single
   plan drives estimate, warning, encode, result.
3. Target warning with suggestions, not just warning pill.
4. Editable presets + defaults in settings, filename tokens,
   custom save folder, cache clear, What's New, licenses screen.
5. Dedicated failure screen with recovery, not toast.
6. Press-scale feedback + border-stroke animation + native
   sheet/segmented components = smoothness feel.
7. Baseline profile for startup; hardware/device workaround
   table before planning.
8. Share/open-with SEND/VIEW entry straight into tool.
9. Partial media access permission handling.
10. Delete-original consent result modelled (Success/Failed/
    RequiresUserConsent) instead of ad-hoc.

## Implement originally in Zyro (priority)
- P1: Tool1 single state + single CompressionPlan object.
- P1: target warning suggestions (nearest sensible MB tap).
- P1: failure screen with retry/change-settings recovery.
- P2: press-scale feedback shared component, border animation.
- P2: editable target/quality presets in Tool1 settings area,
  filename pattern, save-folder choice.
- P2: encoder capability probe cache + device workaround notes.
- P3: baseline profile generation in CI, partial-access polish,
  What's New dialog, licenses screen (already partly present).
No code/assets/branding copied; all above are generic patterns
implemented in Zyro's own Java/Views/Media3 stack.
