# Audit v1.12.4

- Compress hub: no 180dp hero; COMPRESS grid first (7 tools), remaining VIDEO/AUDIO/MORE below, SAVED stats last.
- Home unchanged hero + full inventory.
- Dock: 72dp floating rounded pill in transparent reserved row (16dp side, 6dp top, 12dp bottom), selected pill/dot, dark #12141F / light white, no strip, content cannot hide under it.
- Tests: ./run-tests.sh exit 0, 67 classes passed, Ui1124Test 21 checks, full-source compile PASS.
- APK: 4485774 bytes, SHA-256 73ed8bf6ec9301af5a855ccc2d3bd6cf43e60ef6f66be3012ad2c3984646f78e, original key, zipalign OK, vc64/1.12.4, minSdk 24 targetSdk 36.
- Device visual: NOT TESTED.
- Final: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE
