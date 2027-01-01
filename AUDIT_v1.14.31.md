# AUDIT v1.14.31 / versionCode 111 — HELD local, not released

Owner sawal: Manager soft smooth pro hai ya issue reh gaya?
Audit mein asal issues mile; ye version unhi ko jad se theek
karta hai, baaki design waisa hi rakha hai.

## HIGH — kya mila, kya theek hua

1. Output list dedicated scroll tooti hui thi:
   `MainActivity.attachDockScroll` har ScrollView ka plain tag
   `"dock-scroll"` se overwrite kar deta tha, Output list ka
   `"outputListScroll"` tag bhi (Screens history list,
   MainActivity attach). Is liye Manager <-> Output switch par
   Output position capture nahi hoti thi. Ab dock marker alag
   `WeakHashMap` (`dockScrollViews`) mein hai; asal tag kabhi
   overwrite nahi hota. Manager ka `"managerListScroll"` tag
   bhi mehfooz hai.
2. Stale selection header/bar: Delete/Move/Copy/Rename ke
   baad sirf state clear hota tha, header/bar repaint load ke
   baad ke render par nirbhar tha. Ab ek
   `finishSelectionAction()` helper hai: clear +
   `selectMode=false` + rows/circles repaint +
   `paintSelectionBar()`, phir load. Delete, Move, Copy,
   Rename (file+folder), Favourites aur Compress (image +
   batch/audio/video) sab isi se guzarte hain;
   `clearSelection()` bhi action-complete par select mode
   band karta hai. Viewer delete bhi header/bar repaint karta
   hai.
3. Phantom drag-select: long-press ke baad bina MOVE finger
   uth jaye to `dragSelecting` armed reh jata tha aur agli
   scroll hijack hoti thi. Ab `DragScrollView.dispatchTouchEvent`
   UP/CANCEL har haal mein observe karke `endDragSelect()`
   karta hai, chahe gesture kisi child ne consume kiya ho.
4. Manager leak: `MANAGERS` WeakHashMap ki value (Manager)
   root ko strong hold karti thi, weak key kabhi clear nahi
   hoti thi. Ab root detach par registry entry remove,
   generation/loadGen/renderGen bump, pending search/chunk
   aur saare pending main callbacks cancel, drag disarm.
   Async main-posts (load, Move/Copy, Rename, Compress)
   detached/attached guard check karte hain. Re-attach par
   entry wapas register hoti hai.
5. Move/Copy race: worker live `selectedFolders`/`items`
   parhta tha aur bar tappable rehti thi, doosra Move/Delete
   race kar sakta tha. Ab start par immutable snapshot
   (items, folders, library, destination), ek waqt ek
   file-op (`fileOpRunning`, sheet bhi guard), selection bar
   lock (disabled + halki alpha), complete par unlock.
6. Viewer filmstrip poori library ke views banata tha aur
   har thumb load karta tha. Ab window current ±30 (zyada se
   zyada 61 cells), thumbs sirf ±10 near walon ke (qareeb
   aane par load), delete par sirf ek cell remove, window
   edge par pohonchne par window recentre. Cell tap position
   entry se resolve hoti hai, delete ke baad ghalat file
   nahi khulti.

## MEDIUM — kya mila, kya theek hua

7. Floating header par back circle aane se breadcrumb pill
   sikudta tha aur aakhri naam kata reh sakta tha; selection
   header floating mein 8dp zyada ooncha tha (list jump).
   Ab floating on/off dono par breadcrumb end re-scroll, aur
   selection header ke vertical margins dono state barabar
   (total height ek jaisi).
8. Select-All off poori selection wipe kar deta tha. Ab All
   off sirf visible entries untick karta hai; off-screen
   (doosre folder/list) selection bachti hai. Picker ka
   select-all bhi yehi rule.
9. Folder + andar ki file dono selected hon to count/total
   double hota tha. Folder select par andar ki selected
   files aur subfolders hat jate hain; ulta, ticked folder
   ke andar file explicitly select karne par folder entry
   hat jati hai. Saare select paths ek helper se guzarte
   hain.
10. Double bottom khaali jagah: Manager list 110dp + caller
    scroll padding 104dp. Ab ek hi clearance (caller 104dp
    dock clearance + list 18dp), home/folders/lists barabar.
11. GalleryViewer seek `pos * 1000` int overflow lambi video
    par; ab long math (audio preview mein bhi yehi class
    theek). Multiple Share ke ClipData mein ab saare URI
    hain, sirf pehla nahi, taaki read grant har file tak
    pohonche.
12. Pink Manager/Output accents Samsung blue
    (`SELECTION_BLUE` family): Images aur Favourites
    category, storage bar gradient (blue to light blue),
    recent/grid/list image placeholder, More menu
    Favourites, Output empty art folder tab, Output Share
    icon, dock selected tint + active icon/label/dot.
    Baaki category rang (Downloads teal, Audio purple,
    Videos coral, Folders yellow) waisay hi.
13. Output chips 40dp height mein drawn 32dp thay; ab asal
    48dp touch / 40dp drawn. Output menu Manager menu jaisa:
    navy sheet dark mein, white light mein, 52dp rows, blue
    selected tint, width screen cap ke andar
    (`min(screenW-24dp, 252dp)`), sort row bhi 52dp.
14. Dead code hata: Screens `chooseToolRow`/`outputToolIcon`
    (green tick wala purana row), non-embedded
    `historyFiltered` rasta aur `finishedFilter`, `isToday`,
    duplicate segment listener, duplicate menu/chip
    contentDescriptions, FileManager `breadcrumbLabel`,
    detached `countText`/`paintCountNow` invisible kaam,
    `paintRowHighlight` unused param, browse mein GONE
    picker selText/selTotal/clear/next updates.
15. Breadcrumb current segment tap no-op hai (button nahi,
    "current folder" description), pre-draw listener ek hi
    reuse hota hai, sort/filter contentDescription har paint
    par update hoti hai, Recent row ke aakhri cell (aur pad)
    ka right margin 0 hai.

## Crash repo

Is audit mein crash repo mein koi naya crash nahi mila.
#7/#8 purana fixed hai (v1.14.27 `hasSelection` recursion
fix, code comment mein maujood); is version mein usay dobara
nahi chheda gaya.

## Evidence

- `./run-tests.sh` exit 0: **114 classes passed, failed
  none** (naya Ui11431Test 69 checks; purane tests
  version/changelog-index shift, aur jo assertions audit fix
  se takrati theen wo nayi sachai par update: dock blue,
  storage blue, output chips 48, menu surface, dead code
  gone, detached count gone).
- Full-source compile PASS (run-tests.sh ke andar).
- Signed APK original key, apksigner verify + zipalign OK
  (build-apk.sh fail-closed): `Zyro-Compress-v1.14.31.apk`
  root mein copy, 4,588,174 bytes,
  SHA-256 `9b7d5074a5dfdff2aca63c859e0adf853606b592381c82c4c82c09421cc5d80c`,
  package `com.zyro.compress`, versionCode 111, minSdk 24,
  targetSdk 36.
- `update.json` untouched (released v1.14.29).
- Kuch publish/push nahi hua, APK/TXT owner ko nahi bheje.

## NOT TESTED

Device par nahi chala: Output scroll position switch par,
selection header/bar har action ke baad, long-press bina
move ke baad scroll, Move/Copy lock, filmstrip window bari
library mein, floating header breadcrumb, All off
off-screen selection, folder double-count, bottom gap, blue
accents, Output chips/menu — sab owner ke Samsung S23 Plus
check ke baad hi confirm hoga. Perfect claim nahi.
