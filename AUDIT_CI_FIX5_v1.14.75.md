# CI fix 5 v1.14.75 (2027-01-01)
Rules check: quality, design, no-break, testing
CI #321: java+manual PASS, Android instrumentation FAIL both decoder modes,
ERROR_CODE_ENCODING_FORMAT_UNSUPPORTED 320x240/30 avc.
Root cause (Media3 1.11.2 bytecode + official docs): DefaultEncoderFactory
hard-filters by requested bitrate mode before configure(); no selected
emulator AVC encoder declares BITRATE_MODE_CBR, list empties, format
unsupported. Size/bitrate/operating-rate/profile/CodecDbLite cannot cause it.
Fix: Engine.negotiatedBitrateMode mirrors Media3 selector (hardware-only
when present), keeps CBR where declared (Samsung unchanged), VBR same
bitrate only where CBR impossible; exact-size measured loop still guards.
Test logs encoder CBR/VBR declarations for diagnosis; real transcode +
output dims/duration assertions unchanged.
Backup CIFIX5 tar SHA-256 3309e17c...ddb3 verified before edits.
Tests 158/158. Signed APK SHA-256 9c3cf1b4...303, 5455143 bytes.
Device NOT TESTED, logo pending. Tag/release/feed after CI green.
