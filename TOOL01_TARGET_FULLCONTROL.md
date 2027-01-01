# Tool 1 Target full control (2027-01-02, held local)
Rules check: quality, design, no-break, testing

Owner: exact match nahi, reference layout/flow copy (own code/branding, no copied code/assets), full control user target. Screenshot bug: Target 20.6 MB, slider thumb far left Less Space, estimate 20.6 MB.

Root cause: slider was 3 balance stops (0/1/2) while MB pill showed preset estimate; two different values.

Fix (Tool 1 only):
- Slider = exact target bytes, log range 0.1 MB full control to original, max 1000.
- Thumb <-> MB exact inverses (Logic.a1TargetBytesForProgress / a1TargetProgressForBytes); 20.6MB on 21.7MB file sits near right (test >800/1000).
- Drag live: pill MB, estimate card value + % smaller, Less/Balanced/Higher zone by thumb thirds; release rerenders same value.
- Tap MB pill types exact MB/GB inline sheet; separate Custom chip removed.
- Presets/chips set slider from estimate/chip bytes; exact target plan aim = full target (never above).
- Cancel/ghost/custom exact kept. v1.14.77 layout proportions unchanged.

Backup: TOOL01TARGET-v1.14.83-2027-01-02-0217-PKT.tar.gz SHA-256 45aa3f59d2eaa350de2bd0b3148c1b2fa0a7a7932651a91fb465a062c9485ad1, 767 entries verified.
Tests: 159/159 classes pass, Tool01A1Test 300 checks.
Signed held APK v1.14.83/163 SHA-256 dbf1f1b17b5c67f02927dfcf8bdc8cf38d9a50d5f57bdc1ba095460a580e4c3c, 5,504,386 bytes.
Device NOT TESTED. No release/push/APK send; owner Release word pending.
