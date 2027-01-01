# Audit v1.12.7 — premium white-mode overhaul

Version 1.12.7, versionCode 67. APK 4485774 bytes,
SHA-256 `4948bb94d4aa650dc69027a3d0fc0b51c29da7cfb6f491d34db16174ab3a0e3e`, original key.
Tests: `./run-tests.sh` exit 0, 70 classes passed, Ui1127Test 21 checks.
Full-source compile PASS. Device NOT TESTED.

## Self-found from user v1.12.5 white-mode screenshots, fixed same class
1. Grey strip behind floating dock: plain elevation shadow painted a
   rectangle behind the pill. Shadow now follows the pill outline
   (Ui.softShadow), both themes, clearance kept in layout.
2. Washed beige/cream light cards, white tiles invisible: light page
   #F6F7FB, cards pure white, slate borders, beige removed from
   glass/sheet/rows/dock; tool and side tiles soft-tinted per icon
   colour with tinted border.
3. Hero icon messy, gear like a sun, thin icons: clean film frame +
   filled music note, filled 8-tooth gear with hub hole, stroke 2.3.
4. Compress Video label clipped: label gets full cell width so
   autoshrink fits the whole name.
5. Video Converter picker listed MP3: new video-only picker
   (Recent/Videos/Folders, no audio query, no audio permission ask,
   video/* system fallback). Audio tools get Recent/Audio/Folders.
   Batch Audio and Video Merger also video-only.
6. Huge chips/rows: chip visual 36dp (touch stays 48dp), compact
   file rows (72x54 thumb), floating premium selection pill.
7. Settings huge beige card: compact white rows, toggle accent
   violet-blue (never red), filename chips compact via chip size.
8. Notifications bare green tick, date wrapping into name: icon in
   tinted circle, date on its own line under the name.
9. Smooth feedback: ripple + press scale on tiles/buttons/dock,
   180ms screen transition, 10dp travel, alpha always 1,
   refresh/reduced-motion instant.
Dark stays deep navy premium, matching surfaces.

Final status: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE (device NOT TESTED).
