# Zyro Compress v1.4.0 top-level audit

User direction: every option and feature checked one by one against
online top best code, settings and premium lists; mismatch fixed to
top level. Research: Android Developers, Material 3, Media3 and top
video compressor patterns. Design locked Logo A Liquid Glass, no
green, English only, ghost rules, same-size buttons, toggle states,
back one level. Nothing already top was changed for its own sake.

| Feature | Top standard | Verdict |
|---|---|---|
| Home | Real stats, one featured action, no duplicate entry | Match, kept |
| Platform Pass | Aim under limit, measured PASS/FAIL on real output | Match, kept |
| Quick Compress | One tap smart default, live estimate | Match, kept |
| Custom Size | Exact MB, estimate, guard warnings | Match, kept |
| Smart Scan | Largest videos first, permission explained | Match, kept |
| Batch | Queue, summary, per-item state, cancel | Fixed: remove item before start |
| Trim | Film strip, handles, live clip length | Match, kept |
| Resize | Exact dimensions, never upscale silently | Match, kept |
| Convert | Honest formats only, H.264/H.265 | Match, kept |
| Extract Audio | AAC M4A, estimate, honest label | Match, kept |
| To GIF | Real encoder, duration/fps/width guard | Match, kept |
| Speed | Live duration, audio pitch handled | Match, kept |
| Compare | Synced players, swap, blend slider | Match, kept |
| Files/History | Filters, summary, search, empty state action | Fixed: search added, 48dp chips |
| Activity | Live progress in place, cancel | Match, kept |
| Settings General | Every setting has real effect, filename builder | Match, kept |
| Presets | Editable quality and target presets, reset | Match, kept |
| Video/Audio settings | Codec, resolution, fps, bitrate, mute, volume | Match, kept |
| Appearance | Auto/Light/Dark, preview, reduce motion | Match, kept |
| Updates | Banner, Later remembered, resume, verify, both feed sources | Match, kept |
| Premium | Honest coming soon, no fake buy or ads claim | Match, kept |
| About/Privacy | Developer credit once, full policy, data stays on phone | Match, kept |
| Player | Icons, seek, skip, fullscreen, poster, no black box | Match, kept |
| Sheets/dialogs | Opaque, dimmed, equal-size action pair | Match, kept |
| Toggles | Material switch, on/off by colour and position | Fixed: switch semantics, whole row tappable |
| Buttons/chips | 48dp touch target, selected not colour alone | Fixed: 48dp targets, chip checkmark |
| Back | Predictive back, one level, only Home exits | Fixed: predictive back callback |
| Animation | One screen alive, no alpha ghost, reduce motion | Match, kept |
| Haptics | Light, meaningful, once per action | Match, kept |
| Estimate | Live, percent smaller, quality guard | Match, kept |
| Encoder fallback | Change decoder/codec/size/audio to safest | Match, kept |
| Notifications | Progress and result outside app, permission in context | Fixed: compression notification |
| Share into app | Gallery share opens setup or batch | Fixed: SEND and SEND_MULTIPLE video |
| Accessibility | 48dp targets, sp text, labels, selected states | Fixed: targets, switch role, row tap |
| Privacy/permissions | Minimum permissions, offline tools, no upload | Match, kept |

## Audit result

- PASS: unit tests 450/450, APK package/version, same signing
  certificate as v1.3.6, zipalign, permissions unchanged, no
  em/en dash in changed files, no green/teal control, premium
  honesty, English only.
- NOT TESTED on device: predictive back gesture feel, compression
  notification on the user phone, share-from-gallery flow, Files
  search keyboard behaviour, batch remove, toggle row tap, both
  themes at 200 percent font, core compress on the user exact
  1080x2340 video end to end, update banner from v1.3.6.
- Nothing is called perfect. The device verdict is the user.
