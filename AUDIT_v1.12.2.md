# Audit v1.12.2

Device screenshots (v1.12.1) self-audited: sliders icon instead of gear, duplicate Zyro Compress/Pro/bell header on Settings and Files, huge headings with coral caps and subtitles, huge search/version card/rows, floating black dock covering Premium/AUDIO/file buttons, oversized selected pill, logo tile crowding Home title, huge pink Pro pill/badges, abstract hero icon, uneven two-line tile labels, huge Files cards/buttons/chips, truncated names, large PASS pill.

Fixes: real 8-tooth gear; top bar Home/Compress only (18sp title, no logo tile, 36x22 Pro, bell, gear); Settings/Files/Activity duplicate header removed, editorial/compact heads now plain 20sp title everywhere; Settings search 44dp, version small footer, rows 56dp/36dp icon; flat full-width 64dp bottom bar in layout with hairline, active colour only, no pill/dot, content cannot hide under it; Home labels single-line autoshrink with shorter names, Pro badge 22x13, film-frame squeeze hero icon; Files chips 36dp, thumb 64x48, name 2 lines, meta one line, Share/Open/Delete 40dp text buttons, PASS badge smaller.

Evidence: ./run-tests.sh exit 0, 65 classes passed, failed none (Ui1122Test 11 checks). Signed APK built original key. Device visual NOT TESTED.
