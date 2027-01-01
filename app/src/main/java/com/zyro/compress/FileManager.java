package com.zyro.compress;

import android.app.Dialog;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.StatFs;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Size;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Premium media manager (v1.13.0): picker is clean Select Files
 * (All | Folder premium segment, Sort by, 3-column grid with the
 * filename under each thumbnail, folder cover rows, Next pill
 * only when something is selected); browse is the v1.14.18
 * Files home (categories, storage, recent) opening clean
 * lists with breadcrumb, All filter, search and sort, date sections
 * (Today / Yesterday / date) over an edge-to-edge 4-column
 * thumbnail grid like Samsung Gallery, duration badge with play
 * mark, audio tiles with name, stable in-place selection (only
 * the cell and selection bar repaint, never a blink), tap to
 * preview in browse / select in a picker, long-press for
 * multi-select (browse) or preview (picker), Next returns the
 * picked URIs in selection order.
 *
 * Integration:
 *   a.enterSubScreen("FileManager", rebuild);
 *   a.setScreen(FileManager.create(a, "Select video", false, true,
 *       uris -> { ... }));
 * The header back button calls MainActivity.goBack(), matching the
 * one-level nav stack. Use the onBack overload when the caller owns
 * a different return route. Show it as a sub-screen, not inside the
 * tab shell, so the selection bar is never under the floating dock.
 *
 * audioOnly=true restricts picking to audio (the Videos tab then
 * explains itself instead of offering unusable files).
 * audioOnly=false allows BOTH video and audio, because the Audio
 * tab exists in that mode; a caller that must accept video only
 * should filter the callback result or ask for a videoOnly variant.
 *
 * Permissions: API 33+ READ_MEDIA_VIDEO / READ_MEDIA_AUDIO /
 * READ_MEDIA_IMAGES (plus READ_MEDIA_VISUAL_USER_SELECTED
 * limited access on API 34+, honest banner + Allow all /
 * select-more), pre-33 READ_EXTERNAL_STORAGE. The request
 * reuses MainActivity's REQ_SCAN_PERMISSION routing.
 *
 * Step 31: data comes from MediaRepository, the own engine
 * (paged MediaStore, no per-type cap, live ContentObserver
 * refresh, memory+disk thumbnail cache, Android 11+ delete/
 * write consent flow). This class is UI + selection only.
 *
 * Denied fallback: "Use system picker" launches ACTION_OPEN_DOCUMENT
 * through MainActivity's existing REQ_PICK_ONE / REQ_PICK_MANY
 * onActivityResult routing (persistable grant included). The
 * both-types and multi-audio cases set pickCallback /
 * pickManyCallback directly because pickVideos() is video/* only
 * and there is no multi-audio picker method; single audio reuses
 * pickAudio() as-is.
 */
public final class FileManager {
    private FileManager() {}

    public interface Callback {
        void onPicked(List<Uri> uris);
    }
    public static final int KIND_ALL = 0;
    public static final int KIND_VIDEO = 1;
    public static final int KIND_AUDIO = 2;
    public static final int KIND_IMAGE = 3;
    private static final java.util.WeakHashMap<View, Manager>
        MANAGERS = new java.util.WeakHashMap<>();
    /** Internal back step for a manager view, or null. */
    /** Reload an attached manager after a Settings grant. */
    public static void refreshAttached() {
        for (java.util.Map.Entry<View, Manager> e
                : new ArrayList<>(MANAGERS.entrySet())) {
            if (e.getKey() != null
                    && e.getKey().isAttachedToWindow()
                    && e.getValue() != null) {
                e.getValue().refreshIfPermissionChanged();
            }
        }
    }
    public static java.util.function.BooleanSupplier backHandlerFor(
            View view) {
        Manager m = view == null ? null : MANAGERS.get(view);
        return m == null ? null : m::handleBack;
    }
    /** Typed picker: a tool only ever sees its own file type,
     *  and lands on its own location (v1.14.6 tool path
     *  audit): the tool folders come first in the Folder tab. */
    public static View createTyped(MainActivity a, String title,
            int kind, boolean multi, Callback cb) {
        return createTyped(a, title, kind, multi, cb,
            Logic.preferredFolders(kind), false);
    }

    /** Typed picker with an explicit preferred-folder path.
     *  startInFolders opens on the Folder tab (Ringtone);
     *  All stays one tap away with the whole type library. */
    public static View createTyped(MainActivity a, String title,
            int kind, boolean multi, Callback cb,
            String[] preferredFolders, boolean startInFolders) {
        Manager m = new Manager(a,
            title == null || title.trim().isEmpty()
                ? "Select Files" : title,
            kind == KIND_AUDIO, multi,
            cb == null ? uris -> {} : cb, a::goBack);
        m.kind = kind;
        m.videoOnly = kind == KIND_VIDEO;
        m.imageOnly = kind == KIND_IMAGE;
        m.preferredFolders = preferredFolders == null
            ? new String[0] : preferredFolders;
        m.startInFolders = startInFolders;
        if (startInFolders) m.tab = TAB_FOLDERS;
        return m.build();
    }

    public static View create(MainActivity a, String title,
                              boolean audioOnly, boolean multi,
                              Callback cb) {
        return create(a, title, audioOnly, multi, cb,
            a == null ? null : a::goBack);
    }

    public static View create(MainActivity a, String title,
                              boolean audioOnly, boolean multi,
                              Callback cb, Runnable onBack) {
        Manager m = new Manager(a,
            title == null || title.trim().isEmpty()
                ? "Select media" : title,
            audioOnly, multi,
            cb == null ? uris -> {} : cb,
            onBack == null ? a::goBack : onBack);
        m.kind = audioOnly ? KIND_AUDIO : KIND_VIDEO;
        m.videoOnly = !audioOnly;
        return m.build();
    }

    /** Files tab mode: Zyro Compress own Files manager.
     *  No back header, no Next; selection bar offers
     *  Share / Open / Delete. Name stays exactly "Files"
     *  in the tab bar and screen title (added by caller). */
    /** Video-only picker: All | Folder, videos only.
     *  Video Converter must never list MP3 files (user screenshot). */
    public static View createVideoOnly(MainActivity a, String title,
                              boolean multi, Callback cb) {
        Manager m = new Manager(a,
            title == null || title.trim().isEmpty()
                ? "Select video" : title,
            false, multi,
            cb == null ? uris -> {} : cb, a::goBack);
        m.videoOnly = true;
        m.kind = KIND_VIDEO;
        return m.build();
    }

    // Dedicated scroll (owner): the Manager list keeps its
    // OWN up-down position, remembered across Manager <->
    // Output Folder switches and leaving Files. Output Folder
    // keeps its separate positions in Screens; neither side
    // ever moves or resets the other. Place/sort/folder ride
    // along so the remembered list position lands on the same
    // list it was left on. (v1.14.19: the old Manager chip
    // row is gone; categories on the Files home open lists.)
    static int browseListScrollY = 0;
    private static int browseTab = 0; // TAB_RECENT
    private static int browseSort = 0;
    private static String browseBucket = null;
    private static String browseBucketLabel = null;
    // v1.14.18 Files home: home/list place, Downloads and
    // Favourites filters, All type filter and sort direction
    // ride with the dedicated scroll slots, so switching to
    // Output Folder and back lands on the same Manager place.
    private static boolean browseHome = true;
    private static boolean browseDownloads = false;
    private static boolean browseFavourites = false;
    private static int browseTypeFilter = 0;
    private static boolean browseSortReverse = false;
    // v1.14.21: nested folder place, Essentials scope and
    // grid/list choice ride with the dedicated slots too.
    private static String browseFolderPath = "";
    private static boolean browseEssentials = false;
    private static int browseViewChoice = 0; // 0 auto 1 grid 2 list 3 detailed
    // Step 31: selection rides with the dedicated slots too,
    // so leaving Files and returning keeps the picks.
    private static final java.util.LinkedHashSet<String>
        browseSelectedKeys = new java.util.LinkedHashSet<>();
    private static final java.util.LinkedHashSet<String>
        browseSelectedFolderKeys = new java.util.LinkedHashSet<>();

    /** Capture the outgoing Manager positions before its view
     *  is removed (segment switch or leaving Files). */
    public static void captureBrowseScroll(View root) {
        Manager m = root == null ? null : MANAGERS.get(root);
        if (m == null || !m.browse) return;
        if (m.scrollView != null) {
            browseListScrollY = m.scrollView.getScrollY();
        }
        browseTab = m.tab;
        browseSort = m.sort;
        browseBucket = m.bucketFilter;
        browseBucketLabel = m.bucketFilterLabel;
        browseHome = m.homeMode;
        browseDownloads = m.downloadsOnly;
        browseFavourites = m.favouritesOnly;
        browseTypeFilter = m.typeFilter;
        browseSortReverse = m.sortReverse;
        browseFolderPath = m.folderPath;
        browseEssentials = m.essentialsOnly;
        browseViewChoice = m.viewChoice;
        browseSelectedKeys.clear();
        browseSelectedKeys.addAll(m.selected.keySet());
        browseSelectedFolderKeys.clear();
        browseSelectedFolderKeys.addAll(
            m.selectedFolders.keySet());
    }

    public static View createBrowse(MainActivity a) {
        return createBrowse(a, null);
    }

    /** Browse with a scroll feed for the collapsing Files
     *  title in Screens (soft shrink, never a jump). */
    public static View createBrowse(MainActivity a,
            java.util.function.IntConsumer onScrollY) {
        return createBrowse(a, onScrollY, null);
    }

    public static View createBrowse(MainActivity a,
            java.util.function.IntConsumer onScrollY,
            java.util.function.Consumer<Boolean> onSelecting) {
        Manager m = new Manager(a, "Files", false, true,
            uris -> {}, a::goBack);
        m.scrollConsumer = onScrollY;
        m.selectionConsumer = onSelecting;
        m.browse = true;
        m.tab = browseTab;
        m.sort = browseSort;
        m.bucketFilter = browseBucket;
        m.bucketFilterLabel = browseBucketLabel;
        m.homeMode = browseHome;
        m.downloadsOnly = browseDownloads;
        m.favouritesOnly = browseFavourites;
        m.typeFilter = browseTypeFilter;
        m.sortReverse = browseSortReverse;
        m.folderPath = browseFolderPath;
        m.essentialsOnly = browseEssentials;
        m.viewChoice = browseViewChoice;
        m.pendingRestoreY = browseListScrollY;
        return m.build();
    }

    private static final String[] TABS =
        {"Recent", "Videos", "Audio", "Images", "Folders"};
    private static final String[] SORTS =
        {"Newest", "Biggest", "Longest", "Name"};
    private static final int TAB_RECENT = 0;
    private static final int TAB_VIDEOS = 1;
    private static final int TAB_AUDIO = 2;
    private static final int TAB_IMAGES = 3;
    private static final int TAB_FOLDERS = 4;
    private static final int PAGE = 120;

    /** Own thumbnail cache, bounded by bytes (24 MB), so browsing
     *  here never evicts the setup screen's poster thumbnails from
     *  MainActivity.thumbCache and never grows without limit. */
    private static final android.util.LruCache<String, Bitmap>
        THUMB_CACHE = new android.util.LruCache<String, Bitmap>(
            24 * 1024) {
            @Override protected int sizeOf(String key, Bitmap bmp) {
                return Math.max(1, bmp.getByteCount() / 1024);
            }
        };

    private static final class Item {
        Uri uri;
        long id;
        String name;
        long sizeBytes;
        long durationMs;
        long dateMs;
        int width;
        int height;
        String bucket;
        String relPath;
        boolean audio;
        boolean image;
        private String lowerName;
        String lowerName() {
            if (lowerName == null) {
                lowerName = name == null ? ""
                    : name.toLowerCase(Locale.US);
            }
            return lowerName;
        }
        String key() { return uri.toString(); }
        /** Real folder identity: same-name folders on
         *  different paths never mix (v1.14.6). */
        String folderKey() {
            return relPath != null && !relPath.trim().isEmpty()
                ? relPath.trim().toLowerCase(Locale.US)
                : bucket == null ? "" : bucket.toLowerCase(Locale.US);
        }
    }

    private static final class Folder {
        String name;
        String key;
        String path;
        int videos;
        int audios;
        int images;
        long totalBytes;
        long totalDurationMs;
        long latestMs;
        Item cover;
        int count() { return videos + audios + images; }
    }

    private static final class RowHolder {
        Item item;
        View row;
        TextView badge;
        ImageView thumb;
        View selOverlay;
        Ui.CheckCircleView check;
    }

    /** Scroll view that hands the finger to drag-select
     *  once a long-press has armed it (Samsung style):
     *  hold, then drag across rows/cells to select many. */
    private static final class DragScrollView extends ScrollView {
        Manager manager;
        DragScrollView(MainActivity a) { super(a); }
        @Override public boolean dispatchTouchEvent(
                MotionEvent ev) {
            // v1.14.31 audit: a long-press with no MOVE never
            // reached onTouchEvent, so dragSelecting stayed
            // armed and the NEXT scroll was hijacked as a
            // drag-select. UP/CANCEL are observed here, at
            // dispatch, whatever child consumed the gesture,
            // and always disarm.
            int act = ev.getActionMasked();
            if (manager != null && manager.dragSelecting
                    && (act == MotionEvent.ACTION_UP
                        || act == MotionEvent.ACTION_CANCEL)) {
                manager.endDragSelect();
            }
            return super.dispatchTouchEvent(ev);
        }
        @Override public boolean onInterceptTouchEvent(
                MotionEvent ev) {
            if (manager != null && manager.dragSelecting
                    && ev.getActionMasked() == MotionEvent.ACTION_MOVE) {
                return true;
            }
            return super.onInterceptTouchEvent(ev);
        }
        @Override public boolean onTouchEvent(MotionEvent ev) {
            if (manager != null && manager.dragSelecting) {
                manager.onDragTouch(ev);
                return true;
            }
            return super.onTouchEvent(ev);
        }
    }

    private static final class Manager {
        private final MainActivity a;
        private final Ui.Palette p;
        private final String title;
        private final boolean audioOnly;
        private final boolean multi;
        private final Callback cb;
        private final Runnable onBack;
        private final Handler main = new Handler(Looper.getMainLooper());

        private int tab = TAB_RECENT;
        private int sort = 0;
        private String query = "";
        private String bucketFilter = null;
        private String bucketFilterLabel = null;
        private String[] preferredFolders = new String[0];
        private boolean startInFolders = false;
        private final List<Item> items = new ArrayList<>();
        private final LinkedHashMap<String, Item> selected =
            new LinkedHashMap<>();
        // v1.14.25: a ticked folder is ONE selected entry.
        // Its media expands only when an action runs, never
        // in the count (owner: 4 folders showed 300 selected).
        private final LinkedHashMap<String, Folder> selectedFolders =
            new LinkedHashMap<>();
        private final Map<String, View> folderRows = new HashMap<>();
        private List<Item> directVisible = new ArrayList<>();
        private int lastCountShown = -1;
        private boolean dragSelecting = false;
        private boolean dragSelectValue = true;
        private String dragAnchorKey = null;
        private final List<View> dragTargets = new ArrayList<>();
        private final Map<View, Object[]> dragMap = new HashMap<>();
        private final Map<String, RowHolder> holders = new HashMap<>();
        private List<Item> visible = new ArrayList<>();
        private List<Item> renderItems = new ArrayList<>();
        private int rendered = 0;
        private int loadGen = 0;
        private boolean loading = false;
        private boolean loadedOnce = false;
        private boolean askedPermission = false;
        private boolean browse = false;
        // v1.14.18 Files redesign state (browse only; the
        // picker never reads these).
        private boolean homeMode = false;
        private boolean downloadsOnly = false;
        private boolean favouritesOnly = false;
        private int typeFilter = 0; // 0 All 1 Video 2 Audio 3 Image
        private boolean sortReverse = false;
        private boolean searchOpen = false;
        // v1.14.21 nested folders: real MediaStore path the
        // folder list is inside ("" = Internal storage root),
        // Essentials scope, grid/list choice, select mode
        // entered from the menu before any pick.
        private String folderPath = "";
        private boolean essentialsOnly = false;
        private int viewChoice = 0; // 0 auto 1 grid 2 list 3 detailed
        private boolean selectMode = false;
        private java.util.function.IntConsumer scrollConsumer;
        // v1.14.28: Screens hides the Files title/PRO/segment
        // while selecting (Samsung header takes their place).
        private java.util.function.Consumer<Boolean> selectionConsumer;
        private boolean selectionShown;
        private View topBtn;
        private String breadcrumbSignature = null;
        private View breadcrumbRow;
        private LinearLayout breadcrumbInner;
        private HorizontalScrollView breadcrumbScroll;
        private TextView filterLabel;
        private TextView sortDirLabel;
        private final Map<String, Ui.CheckCircleView> folderCircles =
            new HashMap<>();
        private List<Folder> currentFolders = new ArrayList<>();
        private boolean videoOnly = false;
        private boolean imageOnly = false;
        private int kind = KIND_ALL;

        private FrameLayout root;
        private LinearLayout page;
        private String lastPermSignature = "";
        private LinearLayout listCol;
        private ScrollView scrollView;
        private LinearLayout limitedRow;
        private TextView selText;
        private TextView selTotal;
        private TextView clearBtn;
        private TextView nextBtn;
        private EditText searchInput;
        private TextView clearSearchBtn;
        private Runnable pendingSearch;
        private LinearLayout selBar;
        private LinearLayout selHeader;
        private TextView selHeaderText;
        private TextView selHeaderSize;
        private View crumbBackBtn;
        private LinearLayout crumbActions;
        private boolean floatingChrome = false;
        // v1.14.31 audit: detach lifecycle. MANAGERS is a
        // WeakHashMap but the Manager value held the root
        // strongly, so the weak key could never clear and
        // every Manager leaked. Detach removes the entry,
        // bumps generation and cancels pending callbacks;
        // async main-posts check detached/attached.
        private boolean detached = false;
        private int generation = 0;
        private boolean fileOpRunning = false;
        // Step 31 live refresh + fast scroller.
        private android.database.ContentObserver mediaObserver;
        private Runnable pendingLiveRefresh;
        private View fastThumb;
        private boolean fastDragging = false;
        private int restoreRendered = 0;
        private boolean loadRunning = false;
        private boolean loadQueued = false;
        private float fastGrabOffset = 0f;
        private View filterTapView;
        private View sortTapView;
        private final android.view.ViewTreeObserver
                .OnPreDrawListener breadcrumbEndListener =
            new android.view.ViewTreeObserver
                    .OnPreDrawListener() {
                @Override public boolean onPreDraw() {
                    if (breadcrumbScroll != null) {
                        breadcrumbScroll.getViewTreeObserver()
                            .removeOnPreDrawListener(this);
                        breadcrumbScroll.fullScroll(
                            View.FOCUS_RIGHT);
                    }
                    return true;
                }
            };
        private Ui.CheckCircleView allCircle;
        private int pendingRestoreY = 0;
        private View browseSortRowView;
        private final java.util.Map<Long, Ui.CheckCircleView> sectionCircles =
            new HashMap<>();
        private LinearLayout searchWrap;
        private TextView[] pickerTabs = new TextView[0];
        private int pickerSegPainted = -1;
        private FrameLayout pickerSegTrack;
        private View pickerSegPill;
        private boolean pickerSegAnimating = false;
        private TextView sortLabel;
        private int listDirection = 0;
        // Chunked list build (v1.14.6 lag fix): first screenful
        // synchronously, rest in small posted chunks so a tab
        // switch never builds 120 heavy cells in one frame.
        private int renderGen = 0;
        private int chunkTarget = 0;
        private Runnable pendingChunk;
        private View previewSheet;
        private LinearLayout gridRow;
        private int gridCount = 0;
        private long lastDayKey = Long.MIN_VALUE;

        Manager(MainActivity a, String title, boolean audioOnly,
                boolean multi, Callback cb, Runnable onBack) {
            this.a = a;
            this.p = a.palette != null ? a.palette : Ui.LIGHT;
            this.title = title;
            this.audioOnly = audioOnly;
            this.multi = multi;
            this.cb = cb;
            this.onBack = onBack;
            this.askedPermission = a.prefs != null
                && a.prefs.mediaAsked();
        }


        // -------------------------------------- selection model
        // v1.14.25 Samsung selection: files and folders are
        // entries; a folder entry expands to its media only
        // inside an action. Count is entries, always.
        private boolean hasSelection() {
            // v1.14.27 crash fix (private crash repo #7/#8,
            // StackOverflowError on Files, v1.14.25): this used
            // to call itself, so every Files render recursed
            // until the stack blew. Count entries directly.
            return !selected.isEmpty()
                || !selectedFolders.isEmpty();
        }
        private int selectionCount() {
            return Logic.selectionEntryCount(selected.size(),
                selectedFolders.size());
        }
        private void clearSelectionState() {
            selected.clear();
            selectedFolders.clear();
        }
        private List<Item> expandedSelectedItems() {
            LinkedHashMap<String, Item> out = new LinkedHashMap<>();
            for (Item it : selected.values()) out.put(it.key(), it);
            for (Folder f : selectedFolders.values()) {
                for (Item it : folderItems(f)) out.put(it.key(), it);
            }
            return new ArrayList<>(out.values());
        }
        private boolean inFolderView() {
            return browse && tab == TAB_FOLDERS && !homeMode;
        }
        private int visibleEntryCount() {
            return inFolderView()
                ? currentFolders.size() + directVisible.size()
                : visible.size();
        }
        private boolean allVisibleSelected() {
            if (visibleEntryCount() == 0) return false;
            if (inFolderView()) {
                for (Folder f : currentFolders) {
                    if (!selectedFolders.containsKey(f.key)) return false;
                }
                for (Item it : directVisible) {
                    if (!selected.containsKey(it.key())) return false;
                }
                return true;
            }
            for (Item it : visible) {
                if (!selected.containsKey(it.key())) return false;
            }
            return true;
        }
        private void toggleSelectAllVisible() {
            if (allVisibleSelected()) {
                // v1.14.31 audit: All off removes only the
                // visible entries. Selection made in another
                // folder/list (off-screen) survives, Samsung
                // way; the old clear wiped everything.
                if (inFolderView()) {
                    for (Folder f : currentFolders) {
                        selectedFolders.remove(f.key);
                    }
                    for (Item it : directVisible) {
                        selected.remove(it.key());
                    }
                } else {
                    for (Item it : visible) {
                        selected.remove(it.key());
                    }
                }
            } else if (inFolderView()) {
                for (Folder f : currentFolders) {
                    setFolderSelected(f, true);
                }
                for (Item it : directVisible) {
                    setItemSelected(it, true);
                }
            } else {
                for (Item it : visible) setItemSelected(it, true);
            }
            repaintAllRows();
            paintFolderCircles();
            paintSelectionBar();
        }
        private void setItemSelected(Item item, boolean value) {
            if (!value) {
                selected.remove(item.key());
                return;
            }
            selected.put(item.key(), item);
            // Reverse of the folder purge: explicitly picking
            // a file inside a ticked folder replaces the
            // folder entry, so count/total never double.
            String rel = Logic.normalizeFolderPath(item.relPath)
                .toLowerCase(java.util.Locale.US);
            java.util.Iterator<String> it =
                selectedFolders.keySet().iterator();
            while (it.hasNext()) {
                String key = it.next();
                if (rel.equals(key)
                        || rel.startsWith(key + "/")) {
                    it.remove();
                }
            }
        }
        private void setFolderSelected(Folder f, boolean value) {
            if (!value) {
                selectedFolders.remove(f.key);
                return;
            }
            selectedFolders.put(f.key, f);
            // v1.14.31 audit: a ticked folder already covers
            // everything inside it. Selected files/subfolders
            // inside are dropped so count and total never
            // double-count folder + its own contents.
            for (Item it : folderItems(f)) {
                selected.remove(it.key());
            }
            java.util.Iterator<String> it =
                selectedFolders.keySet().iterator();
            while (it.hasNext()) {
                String key = it.next();
                if (!key.equals(f.key)
                        && key.startsWith(f.key + "/")) {
                    it.remove();
                }
            }
        }
        /** v1.14.28 Samsung pro selection: the row itself
         *  stays clean, no pink fill behind it. Only the
         *  tick circle carries the blue. Grid folder cells
         *  keep their own card surface either way. */
        private void paintRowHighlight(View row) {
            if (row == null) return;
            if ("folderRow".equals(row.getTag())
                    || "fileRow".equals(row.getTag())) {
                row.setBackground(null);
            } else if ("folderCell".equals(row.getTag())) {
                row.setBackground(Ui.cardSurface(a, p, 18));
            }
        }

        private void registerDragTarget(View view, String key,
                Item item, Folder folder) {
            if (!browse || view == null) return;
            dragTargets.add(view);
            dragMap.put(view, new Object[]{key, item, folder});
        }
        private void beginDragSelect(String key, boolean value) {
            if (!browse) return;
            dragSelecting = true;
            dragSelectValue = value;
            dragAnchorKey = key;
            if (scrollView != null) {
                scrollView.requestDisallowInterceptTouchEvent(true);
            }
        }
        private void endDragSelect() {
            dragSelecting = false;
            dragAnchorKey = null;
            if (scrollView != null) {
                scrollView.requestDisallowInterceptTouchEvent(
                    false);
            }
        }
        private void onDragTouch(MotionEvent ev) {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_UP
                    || action == MotionEvent.ACTION_CANCEL) {
                endDragSelect();
                return;
            }
            if (action != MotionEvent.ACTION_MOVE) return;
            float rawX = ev.getRawX(), rawY = ev.getRawY();
            int anchor = -1, current = -1;
            int[] loc = new int[2];
            for (int i = 0; i < dragTargets.size(); i++) {
                View v = dragTargets.get(i);
                Object[] data = dragMap.get(v);
                if (data == null) continue;
                if (dragAnchorKey != null
                        && dragAnchorKey.equals(data[0])) anchor = i;
                if (!v.isAttachedToWindow()
                        || v.getVisibility() != View.VISIBLE) continue;
                v.getLocationOnScreen(loc);
                if (rawX >= loc[0] && rawX <= loc[0] + v.getWidth()
                        && rawY >= loc[1]
                        && rawY <= loc[1] + v.getHeight()) {
                    current = i;
                }
            }
            if (anchor < 0 || current < 0) return;
            int from = Math.min(anchor, current);
            int to = Math.max(anchor, current);
            boolean changed = false;
            for (int i = from; i <= to; i++) {
                Object[] data = dragMap.get(dragTargets.get(i));
                if (data == null) continue;
                if (data[2] != null) {
                    Folder f = (Folder) data[2];
                    if (selectedFolders.containsKey(f.key)
                            != dragSelectValue) {
                        setFolderSelected(f, dragSelectValue);
                        changed = true;
                    }
                } else if (data[1] != null) {
                    Item it = (Item) data[1];
                    if (selected.containsKey(it.key())
                            != dragSelectValue) {
                        setItemSelected(it, dragSelectValue);
                        changed = true;
                    }
                }
            }
            if (changed) {
                a.hapticTick(scrollView);
                repaintAllRows();
                paintFolderCircles();
                paintSelectionBar();
            }
            // Gentle auto-scroll at the edges while dragging.
            if (scrollView != null) {
                int[] sloc = new int[2];
                scrollView.getLocationOnScreen(sloc);
                int edge = Ui.dp(a, 64);
                if (rawY < sloc[1] + edge) {
                    scrollView.scrollBy(0, -Ui.dp(a, 10));
                } else if (rawY > sloc[1]
                        + scrollView.getHeight() - edge) {
                    scrollView.scrollBy(0, Ui.dp(a, 10));
                }
            }
        }

        // ------------------------------------------------------ build

        View build() {
            // Frame root: selection bar floats over the grid like
            // the main taskbar instead of reserving a bottom row.
            root = new FrameLayout(a);
            page = Ui.column(a);
            page.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            root.addView(page);
            MANAGERS.put(root, this);
            root.addOnAttachStateChangeListener(
                new View.OnAttachStateChangeListener() {
                    @Override public void onViewAttachedToWindow(
                            View v) {
                        detached = false;
                        MANAGERS.put(root, Manager.this);
                        // Step 31 live refresh: media added,
                        // moved or deleted outside the app
                        // reloads the list in place, scroll
                        // and selection kept.
                        if (mediaObserver == null) {
                            mediaObserver = MediaRepository
                                .observe(a, () -> {
                                    if (detached || !loadedOnce
                                            || fileOpRunning) {
                                        return;
                                    }
                                    if (pendingLiveRefresh
                                            != null) {
                                        main.removeCallbacks(
                                            pendingLiveRefresh);
                                    }
                                    pendingLiveRefresh = () -> {
                                        if (detached
                                                || root == null
                                                || !root
                                                    .isAttachedToWindow()) {
                                            return;
                                        }
                                        if (scrollView != null) {
                                            pendingRestoreY =
                                                scrollView
                                                    .getScrollY();
                                        }
                                        restoreRendered =
                                            rendered;
                                        loadData();
                                    };
                                    main.postDelayed(
                                        pendingLiveRefresh, 600);
                                });
                        }
                    }
                    @Override public void onViewDetachedFromWindow(
                            View v) {
                        // v1.14.31 leak fix (see field note):
                        // drop the registry entry, invalidate
                        // every generation and cancel pending
                        // main callbacks so nothing posts into
                        // a dead Manager or keeps it alive.
                        detached = true;
                        generation++;
                        loadGen++;
                        renderGen++;
                        endDragSelect();
                        if (pendingSearch != null) {
                            main.removeCallbacks(pendingSearch);
                            pendingSearch = null;
                        }
                        if (pendingChunk != null) {
                            main.removeCallbacks(pendingChunk);
                            pendingChunk = null;
                        }
                        main.removeCallbacksAndMessages(null);
                        if (mediaObserver != null) {
                            MediaRepository.unobserve(a,
                                mediaObserver);
                            mediaObserver = null;
                        }
                        MANAGERS.remove(root);
                    }
                });
            a.setLocalBackHandler(root, this::handleBack);
            root.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            if (!browse) page.addView(pickerHeader());

            if (browse) page.addView(selectionHeader());
            if (browse) page.addView(breadcrumbRowView());
            // Search: picker reveals it from the header search
            // icon; browse lists reveal it from the breadcrumb
            // search icon (preview), home stays clean.
            searchWrap = Ui.row(a);
            searchWrap.setBackground(Ui.slimSurface(a,
                Ui.glass(a, p, 16), Logic.TONAL_VISUAL_INSET_DP));
            searchWrap.setPadding(Ui.dp(a, 14), 0, Ui.dp(a, 6), 0);
            LinearLayout.LayoutParams searchLp = Ui.matchWrap();
            // v1.14.2: browse (Files Manager) search runs full
            // width edge-to-edge, same as the Manager | Output
            // Folder segment above it (owner marked the side
            // gaps). Picker search keeps its 8dp sides. Height
            // unchanged, so the header cannot jump.
            int searchSide = browse ? 0 : Ui.dp(a, 8);
            searchLp.setMargins(searchSide, Ui.dp(a, 2),
                searchSide, 0);
            searchWrap.setLayoutParams(searchLp);
            searchWrap.addView(Ui.icon(a, "search", 19, p.muted));
            searchInput = new EditText(a);
            searchInput.setHint(audioOnly ? "Search audio"
                : videoOnly ? "Search videos"
                : imageOnly ? "Search images"
                : "Search media");
            searchInput.setTextColor(p.text);
            searchInput.setHintTextColor(p.muted);
            searchInput.setTextSize(14.5f);
            searchInput.setSingleLine(true);
            searchInput.setBackground(null);
            searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
            searchInput.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(a, 44), 1f));
            searchInput.setPadding(Ui.dp(a, 10), 0, Ui.dp(a, 4), 0);
            searchWrap.addView(searchInput);
            // Clear slot is always reserved so the field never
            // shifts width while typing.
            clearSearchBtn = Ui.text(a, "\u00D7", 20, p.muted, true);
            clearSearchBtn.setGravity(Gravity.CENTER);
            clearSearchBtn.setLayoutParams(
                Ui.lp(Ui.dp(a, Ui.TOUCH_MIN), Ui.dp(a, Ui.TOUCH_MIN)));
            clearSearchBtn.setContentDescription("Clear search");
            clearSearchBtn.setVisibility(View.INVISIBLE);
            clearSearchBtn.setClickable(true);
            Ui.ripple(clearSearchBtn, p, 999);
            clearSearchBtn.setOnClickListener(v -> {
                a.hapticTick(v);
                searchInput.setText("");
            });
            searchWrap.addView(clearSearchBtn);
            if (!browse || homeMode || !searchOpen) {
                searchWrap.setVisibility(View.GONE);
            }
            page.addView(searchWrap);
            searchInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(
                    CharSequence s, int st, int c, int af) {}
                @Override public void onTextChanged(
                    CharSequence s, int st, int b, int c) {}
                @Override public void afterTextChanged(Editable s) {
                    query = s == null ? "" : s.toString().trim();
                    Ui.fadeVisibility(clearSearchBtn,
                        !query.isEmpty(), a.motionEnabled());
                    // Debounced: one list repaint per pause in
                    // typing, never one per keystroke.
                    if (pendingSearch != null) {
                        main.removeCallbacks(pendingSearch);
                    }
                    pendingSearch = () -> renderList(true);
                    main.postDelayed(pendingSearch, 180);
                }
            });

            // v1.14.19 owner: the old Recent | Videos | Audio |
            // Images | Folders chip patti is removed. Browse
            // lists open from the Files home categories,
            // Folders/Favourites and Recent row only, with the
            // breadcrumb, All filter and Sort row as the one
            // clean system. The tool picker keeps its own
            // All | Folder segment and sort row.
            if (browse) {
                browseSortRowView = browseSortRow();
                page.addView(browseSortRowView);
            } else {
                page.addView(pickerTabsRow());
                page.addView(sortRow());
            }

            // v1.14.7 owner: no folder-filter chip row under
            // Sort. The tool is already connected to its path;
            // folder choice lives in the Folder tab and Back
            // clears the filter back to the folder list.
            // Android 14 limited access banner, in-place show/hide.
            limitedRow = Ui.row(a);
            limitedRow.setPadding(Ui.dp(a, 8), 0, Ui.dp(a, 8),
                Ui.dp(a, 8));
            TextView limitedText = Ui.text(a,
                "Limited access: only selected photos and videos are shown.",
                12.5f, p.muted, false);
            limitedText.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            limitedRow.addView(limitedText);
            TextView allowAll = Ui.tonalButton(a, p, "Allow all",
                v -> requestPermissions(true));
            limitedRow.addView(allowAll);
            limitedRow.setVisibility(View.GONE);
            page.addView(limitedRow);

            listCol = Ui.column(a);
            // Gallery grid is edge-to-edge; folder/state views
            // re-pad themselves when they render.
            // v1.14.33: ONE bottom clearance, inside the
            // content column (122dp = dock 104 + 18 breathing
            // room). v1.14.31 moved it to ScrollView padding
            // and short lists lost their scroll range on the
            // owner phone; content padding always counts.
            listCol.setPadding(0, 0, 0, Ui.dp(a, 122));
            DragScrollView dragScroll = new DragScrollView(a);
            dragScroll.manager = this;
            dragScroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            dragScroll.setFillViewport(false);
            dragScroll.setClipToPadding(false);
            dragScroll.setClipChildren(true);
            dragScroll.setVerticalScrollBarEnabled(false);
            dragScroll.setScrollbarFadingEnabled(false);
            dragScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
            dragScroll.setSmoothScrollingEnabled(true);
            dragScroll.setNestedScrollingEnabled(false);
            dragScroll.setFadingEdgeLength(0);
            listCol.setClipChildren(true);
            listCol.setClipToPadding(true);
            listCol.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
            dragScroll.addView(listCol);
            scrollView = dragScroll;
            if (browse) scrollView.setTag("managerListScroll");
            page.addView(scrollView);
            if (browse) {
                // v1.14.33 owner video: Manager home and the
                // folder list would not move up/down at all
                // (content shorter than the viewport = zero
                // scroll range, dock covering the last row).
                // Samsung My Files always scrolls and collapses
                // its title. Guarantee a real range: the list
                // column is at least one viewport + 120dp tall,
                // so short lists scroll, the title collapses
                // and the dock hides/shows like long lists.
                // The extra is the dock clearance zone below
                // the last row, never a blank screen.
                dragScroll.addOnLayoutChangeListener(
                    (v, l, t, r, b, ol, ot, orr, ob) -> {
                        int h = b - t;
                        if (h > 0) {
                            int want = h + Ui.dp(a, 120);
                            if (listCol.getMinimumHeight()
                                    != want) {
                                listCol.setMinimumHeight(want);
                            }
                        }
                    });
            }

            if (browse) {
                // Small round back-to-top, deep lists only.
                FrameLayout top = new FrameLayout(a);
                topBtn = top;
                top.setBackground(Ui.solid(a,
                    p.dark ? 0xFF2A3050 : 0xFFFFFFFF, 999));
                Ui.softShadow(top, p, 8, 999);
                Ui.IconView up = Ui.icon(a, "chevron", 22, p.text);
                up.setRotation(-90f);
                top.addView(up, new FrameLayout.LayoutParams(
                    Ui.dp(a, 22), Ui.dp(a, 22), Gravity.CENTER));
                FrameLayout.LayoutParams topLp =
                    new FrameLayout.LayoutParams(Ui.dp(a, 44),
                        Ui.dp(a, 44), Gravity.BOTTOM
                            | Gravity.CENTER_HORIZONTAL);
                topLp.setMargins(0, 0, 0, Ui.dp(a, 92)
                    + a.systemBottomInsetPx);
                top.setLayoutParams(topLp);
                top.setContentDescription("Back to top");
                top.setVisibility(View.GONE);
                Ui.ripple(top, p, 999);
                Ui.pressable(top);
                top.setClickable(true);
                top.setOnClickListener(v -> {
                    a.hapticTick(v);
                    if (scrollView != null) {
                        scrollView.smoothScrollTo(0, 0);
                    }
                });
                root.addView(top);
                // Scroll feed that survives the dock listener
                // (it owns setOnScrollChangeListener): title
                // collapse + back-to-top, no ghost, no blink.
                scrollView.getViewTreeObserver()
                    .addOnScrollChangedListener(() -> {
                        if (scrollView == null
                                || !scrollView.isAttachedToWindow()) {
                            return;
                        }
                        int y = scrollView.getScrollY();
                        paintFloatingChrome(y);
                        if (scrollConsumer != null) {
                            scrollConsumer.accept(y);
                        }
                        if (topBtn != null) {
                            boolean show = Logic.backToTopVisible(
                                y, Ui.dp(a, 900))
                                && !hasSelection();
                            int want = show ? View.VISIBLE
                                : View.GONE;
                            if (topBtn.getVisibility() != want) {
                                topBtn.setVisibility(want);
                            }
                        }
                    });
            }
            root.addView(selectionBar());
            buildFastScroller();

            paintPickerTabs();
            paintChrome();
            paintSelectionBar();
            if (browse && homeMode) {
                renderFilesHome();
            } else {
                showState("folder", "Loading your media",
                    "Reading the library on this phone.",
                    null, null);
            }

            lastPermSignature = permissionSignature();
            // Ask once on entry when something needed is missing;
            // the result reloads through scanPermissionCallback.
            root.post(() -> {
                // setScreen's resetTree restores alpha on every
                // view; repaint the bar now that we are attached.
                paintSelectionBar();
                if (!missingPermissions().isEmpty()) {
                    requestPermissions();
                } else {
                    loadData();
                }
            });
            return root;
        }


        /** One internal step back: search, selection, folder
         *  filter, then folder tab. False = leave the manager. */
        boolean handleBack() {
            if (searchWrap != null
                    && searchWrap.getVisibility() == View.VISIBLE
                    && !browse) {
                searchInput.setText("");
                searchWrap.setVisibility(View.GONE);
                return true;
            }
            if (!query.isEmpty()) {
                searchInput.setText("");
                return true;
            }
            if (browse && searchOpen) {
                searchOpen = false;
                paintChrome();
                return true;
            }
            if (hasSelection() || selectMode) {
                clearSelectionState();
                browseSelectedKeys.clear();
                browseSelectedFolderKeys.clear();
                selectMode = false;
                repaintAllRows();
                paintFolderCircles();
                paintSelectionBar();
                return true;
            }
            if (browse && tab == TAB_FOLDERS
                    && !folderPath.isEmpty()) {
                java.util.List<String> segs =
                    Logic.folderSegments(folderPath);
                segs.remove(segs.size() - 1);
                folderPath = String.join("/", segs);
                listDirection = 1;
                paintChrome();
                renderList(true);
                return true;
            }
            if (bucketFilter != null) {
                bucketFilter = null;
                bucketFilterLabel = null;
                tab = TAB_FOLDERS;
                homeMode = false;
                paintPickerTabs();
                paintChrome();
                renderList(true);
                return true;
            }
            if (browse && !homeMode) {
                goFilesHome();
                return true;
            }
            if (tab == TAB_FOLDERS) {
                tab = TAB_RECENT;
                paintPickerTabs();
                renderList(true);
                return true;
            }
            return false;
        }

        // -------------------------------------- Files home nav
        // v1.14.18: home is the Manager landing (categories,
        // storage, recent). Every list keeps search, the All
        // filter and sort reachable; Back from a list returns home, Back
        // from a folder returns to the folder list.

        private void goFilesHome() {
            homeMode = true;
            folderPath = "";
            essentialsOnly = false;
            downloadsOnly = false;
            favouritesOnly = false;
            bucketFilter = null;
            bucketFilterLabel = null;
            typeFilter = 0;
            searchOpen = false;
            listDirection = 1;
            if (!query.isEmpty()) {
                query = "";
                if (searchInput != null) searchInput.setText("");
            }
            paintPickerTabs();
            paintChrome();
            renderList(true);
        }

        private void openBrowseList(int newTab, boolean downloads,
                                    boolean favourites) {
            homeMode = false;
            folderPath = "";
            essentialsOnly = false;
            tab = newTab;
            downloadsOnly = downloads;
            favouritesOnly = favourites;
            bucketFilter = null;
            bucketFilterLabel = null;
            typeFilter = 0;
            listDirection = -1;
            paintPickerTabs();
            paintChrome();
            renderList(true);
        }

        private String breadcrumbText() {
            if (bucketFilter != null) {
                return bucketFilterLabel == null
                    ? "Folder" : bucketFilterLabel;
            }
            if (downloadsOnly) return "Downloads";
            if (favouritesOnly) return "Favourites";
            if (tab == TAB_FOLDERS) return "Internal storage";
            return TABS[tab];
        }

        private String typeFilterLabel() {
            if (essentialsOnly) return "Essentials";
            switch (typeFilter) {
                case 1: return "Videos";
                case 2: return "Audio";
                case 3: return "Images";
                default: return "All";
            }
        }

        /** One place paints browse chrome visibility, so home,
         *  list and selection can never stack or ghost. */
        private void paintChrome() {
            if (!browse) return;
            boolean selecting = selectMode || hasSelection();
            // v1.14.28 Samsung: breadcrumb and All/Sort stay
            // on screen while selecting; only the Files
            // title/PRO/segment above them give up their space.
            boolean list = !homeMode;
            if (selectionConsumer != null
                    && selecting != selectionShown) {
                selectionShown = selecting;
                selectionConsumer.accept(selecting);
            }
            if (breadcrumbRow != null) {
                breadcrumbRow.setVisibility(list
                    ? View.VISIBLE : View.GONE);
            }
            paintBreadcrumb();
            if (searchWrap != null) {
                searchWrap.setVisibility(list
                        && (searchOpen || !query.isEmpty())
                    ? View.VISIBLE : View.GONE);
            }
            if (browseSortRowView != null) {
                browseSortRowView.setVisibility(list
                    ? View.VISIBLE : View.GONE);
            }
            if (filterLabel != null) {
                filterLabel.setText(typeFilterLabel());
            }
            if (filterTapView != null) {
                filterTapView.setContentDescription(
                    "Filter, " + typeFilterLabel()
                        + ", tap to change");
            }
            if (sortLabel != null) {
                sortLabel.setText(Logic.filesSortLabel(sort));
            }
            if (sortTapView != null) {
                sortTapView.setContentDescription("Sort by "
                    + Logic.filesSortLabel(sort)
                    + ", tap to change");
            }
            paintFloatingChrome(scrollView == null
                ? 0 : scrollView.getScrollY());
            if (sortDirLabel != null) {
                boolean ascending = (sort == 3 || sort == 4)
                    != sortReverse;
                sortDirLabel.setText(ascending
                    ? "\u2191" : "\u2193");
                sortDirLabel.setContentDescription(ascending
                    ? "Sort ascending, tap to reverse"
                    : "Sort descending, tap to reverse");
            }
        }

        /** Breadcrumb pill (v1.14.22, owner Samsung
         *  screenshots): one full-width round pill ending
         *  before the round search/menu buttons, home icon
         *  fixed at the left inside the pill, then
         *  > Internal storage > folder > subfolder in a
         *  side-scrolling strip; last part coloured, long
         *  paths rest scrolled so the last part is fully
         *  visible. No count inside the pill. */
        private View breadcrumbRowView() {
            LinearLayout row = Ui.row(a);
            breadcrumbRow = row;
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(a, 8), Ui.dp(a, 8),
                Ui.dp(a, 8), Ui.dp(a, 2));
            // Owner 2027-01-01: round back circle always
            // visible left of breadcrumb in browse lists,
            // at top and scrolled (was scroll-only, read
            // as missing with empty reserved space).
            FrameLayout backBtn = new FrameLayout(a);
            crumbBackBtn = backBtn;
            backBtn.setTag("floatingBack");
            backBtn.setLayoutParams(Ui.lp(Ui.dp(a, 48),
                Ui.dp(a, 48)));
            backBtn.setBackground(Ui.cardSurface(a, p, 999));
            Ui.softShadow(backBtn, p, 8, 999);
            Ui.IconView backIcon = Ui.icon(a, "chevron", 22,
                p.text);
            backIcon.setRotation(180f);
            backBtn.addView(backIcon,
                new FrameLayout.LayoutParams(Ui.dp(a, 22),
                    Ui.dp(a, 22), Gravity.CENTER));
            backBtn.setContentDescription("Back");
            Ui.ripple(backBtn, p, 999);
            Ui.pressable(backBtn);
            backBtn.setClickable(true);
            backBtn.setOnClickListener(v -> {
                a.hapticTick(v);
                handleBack();
            });
            // Always visible: handleBack steps folder up,
            // then Files home. 48dp touch target.
            backBtn.setVisibility(View.VISIBLE);
            row.addView(backBtn);
            LinearLayout pill = Ui.row(a);
            pill.setTag("breadcrumbPill");
            pill.setGravity(Gravity.CENTER_VERTICAL);
            pill.setBackground(Ui.cardSurface(a, p, 999));
            pill.setPadding(Ui.dp(a, 16), 0, Ui.dp(a, 16), 0);
            pill.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(a, 48), 1f));
            // Home fixed: never scrolls away with the path.
            FrameLayout homeBtn = new FrameLayout(a);
            homeBtn.setTag("breadcrumbHome");
            homeBtn.setLayoutParams(Ui.lp(Ui.dp(a, 32),
                Ui.dp(a, 48)));
            homeBtn.addView(Ui.icon(a, "home", 21, p.text),
                new FrameLayout.LayoutParams(Ui.dp(a, 21),
                    Ui.dp(a, 21), Gravity.CENTER));
            homeBtn.setContentDescription("Files home");
            Ui.ripple(homeBtn, p, 999);
            homeBtn.setClickable(true);
            homeBtn.setOnClickListener(v -> {
                a.hapticTick(v);
                goFilesHome();
            });
            pill.addView(homeBtn);
            breadcrumbScroll = new HorizontalScrollView(a);
            breadcrumbScroll.setHorizontalScrollBarEnabled(false);
            breadcrumbScroll.setNestedScrollingEnabled(false);
            breadcrumbScroll.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            breadcrumbInner = Ui.row(a);
            breadcrumbInner.setGravity(Gravity.CENTER_VERTICAL);
            breadcrumbScroll.addView(breadcrumbInner);
            pill.addView(breadcrumbScroll);
            // Count is not inside the pill (owner screenshots).
            row.addView(pill);
            row.addView(Ui.hSpacer(a, 8));
            // Search + menu ride together; on scroll their
            // holder becomes one floating round pill
            // (Samsung), at the top it is transparent.
            crumbActions = Ui.row(a);
            crumbActions.setTag("floatingActions");
            crumbActions.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(crumbActions);
            FrameLayout searchBtn = Ui.iconAction(a, p, "search",
                "Search files", p.text, v -> {
                    searchOpen = !searchOpen;
                    if (!searchOpen && !query.isEmpty()) {
                        searchInput.setText("");
                    }
                    paintChrome();
                    if (searchOpen && searchInput != null) {
                        searchInput.requestFocus();
                    }
                });
            crumbActions.addView(searchBtn);
            FrameLayout menuBtn = Ui.iconAction(a, p, "more",
                "Files menu", p.text, v -> showFilesMenu(v));
            crumbActions.addView(menuBtn);
            return row;
        }

        /** v1.14.29 Samsung floating header, confirmed
         *  against the owner video: scrolled deep, back is
         *  a floating round circle at the left, search and
         *  menu share one floating pill at the right, the
         *  breadcrumb stays sticky between them, and the
         *  selection header becomes the same floating pill
         *  (All + count left, Cancel right). One surface
         *  swap at alpha 1, never a second copy, so no
         *  double or ghost header can paint. */
        private void paintFloatingChrome(int scrollY) {
            if (!browse) return;
            boolean floating = !homeMode
                && Logic.floatingHeaderVisible(scrollY,
                    Ui.dp(a, 160));
            if (floating == floatingChrome) return;
            floatingChrome = floating;
            if (crumbBackBtn != null) {
                // Back never hides on scroll state; owner
                // expects it left of breadcrumb always.
                crumbBackBtn.setVisibility(View.VISIBLE);
            }
            if (crumbActions != null) {
                crumbActions.setBackground(floating
                    ? Ui.cardSurface(a, p, 999) : null);
                if (floating) {
                    Ui.softShadow(crumbActions, p, 8, 999);
                } else {
                    crumbActions.setElevation(0f);
                }
            }
            if (selHeader != null) {
                selHeader.setBackground(floating
                    ? Ui.solid(a,
                        p.dark ? 0xFF2B3049 : 0xFFFFFFFF, 999)
                    : null);
                if (floating) {
                    Ui.softShadow(selHeader, p, 8, 999);
                } else {
                    selHeader.setElevation(0f);
                }
                LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Ui.dp(a, 64));
                // v1.14.31 audit: same vertical margins in
                // both states, so the selection header total
                // height never changes when the floating pill
                // appears (the list used to jump 8dp).
                // v1.14.42: side margins constant in both
                // states; changing them shifted the header
                // text sideways on scroll (double text).
                lp.setMargins(Ui.dp(a, 8),
                    Ui.dp(a, 6), Ui.dp(a, 8),
                    Ui.dp(a, 2));
                selHeader.setLayoutParams(lp);
            }
            // v1.14.31 audit: the back circle appearing (or
            // leaving) shrinks/grows the breadcrumb pill, so
            // the last name could rest cut. Re-scroll to the
            // end on every floating on/off.
            scrollBreadcrumbToEnd();
        }

        private void scrollBreadcrumbToEnd() {
            if (breadcrumbScroll == null) return;
            breadcrumbScroll.getViewTreeObserver()
                .removeOnPreDrawListener(breadcrumbEndListener);
            breadcrumbScroll.getViewTreeObserver()
                .addOnPreDrawListener(breadcrumbEndListener);
            breadcrumbScroll.post(() ->
                breadcrumbScroll.fullScroll(View.FOCUS_RIGHT));
        }

        /** Rebuild breadcrumb segments only when the place
         *  changed, then rest scrolled to the current folder. */
        private void paintBreadcrumb() {
            if (breadcrumbInner == null) return;
            String signature = homeMode + "|" + tab + "|"
                + folderPath + "|" + downloadsOnly + "|"
                + favouritesOnly + "|" + bucketFilter;
            if (signature.equals(breadcrumbSignature)) return;
            breadcrumbSignature = signature;
            breadcrumbInner.removeAllViews();
            java.util.List<String> labels =
                new java.util.ArrayList<>();
            java.util.List<Runnable> jumps =
                new java.util.ArrayList<>();
            if (tab == TAB_FOLDERS && bucketFilter == null
                    && !downloadsOnly && !favouritesOnly) {
                labels.add("Internal storage");
                jumps.add(() -> {
                    folderPath = "";
                    listDirection = 1;
                    paintChrome();
                    renderList(true);
                });
                java.util.List<String> segs =
                    Logic.folderSegments(folderPath);
                StringBuilder acc = new StringBuilder();
                for (String seg : segs) {
                    if (acc.length() > 0) acc.append('/');
                    acc.append(seg);
                    final String target = acc.toString();
                    labels.add(seg);
                    jumps.add(() -> {
                        folderPath = target;
                        listDirection = 1;
                        paintChrome();
                        renderList(true);
                    });
                }
            } else {
                labels.add(breadcrumbText());
                jumps.add(this::goFilesHome);
            }
            for (int i = 0; i < labels.size(); i++) {
                final int idx = i;
                boolean last = i == labels.size() - 1;
                breadcrumbInner.addView(Ui.text(a, "  >  ",
                    13, p.muted, false));
                TextView t = Ui.text(a, labels.get(i), 15,
                    last ? Ui.accentText(p) : p.text, last);
                t.setSingleLine(true);
                View segView = t;
                segView.setPadding(Ui.dp(a, 2), Ui.dp(a, 10),
                    Ui.dp(a, 2), Ui.dp(a, 10));
                if (last) {
                    // v1.14.31: current place is not a button;
                    // tapping it used to re-render the same
                    // list (or jump home from a single label).
                    segView.setContentDescription(
                        labels.get(i) + ", current folder");
                    segView.setClickable(false);
                } else {
                    segView.setContentDescription(labels.get(i));
                    Ui.ripple(segView, p, 999);
                    segView.setClickable(true);
                    segView.setOnClickListener(v -> {
                        a.hapticTick(v);
                        jumps.get(idx).run();
                    });
                }
                breadcrumbInner.addView(segView);
            }
            // Rest at the end before first draw: the last
            // part paints fully visible, never cut then
            // jumping sideways (ghost/overlap class). One
            // reusable listener, never a fresh one per paint.
            scrollBreadcrumbToEnd();
        }

        /** Clean menu beside its button: Select, the three
         *  real views (List, Detailed list, Grid), Settings.
         *  No Recycle, nothing fake. */
        private void showFilesMenu(View anchor) {
            int current = viewChoice == 0
                ? (tab == TAB_FOLDERS ? 2 : 1) : viewChoice;
            showMenuCard(anchor, null, new String[]{
                    "Select",
                    "View: List",
                    "View: Detailed list",
                    "View: Grid",
                    "Settings"},
                new String[]{"select", "menu", "menu", "grid",
                    "settings"},
                null, current == 3 ? 2 : current == 1 ? 3 : 1,
                true, index -> {
                    if (index == 0) {
                        selectMode = true;
                        paintChrome();
                        paintSelectionBar();
                        repaintAllRows();
                        paintFolderCircles();
                        paintSectionCircles();
                    } else if (index >= 1 && index <= 3) {
                        viewChoice = index == 1 ? 2
                            : index == 2 ? 3 : 1;
                        renderList(false);
                    } else {
                        Screens.openSettings(a);
                    }
                });
        }

        /** Select Files header: back, title, search/select/folder
         *  icon actions. No big text buttons (v1.12.9). */
        private View pickerHeader() {
            LinearLayout head = Ui.row(a);
            // v1.14.7 owner: back button fit on the left edge
            // exactly like the Device pill fits on the right.
            // Device is 40dp tall with an 8dp right margin; the
            // back circle is also 40dp drawn inside its 48dp
            // touch box (4dp inset), so 4dp left padding puts
            // its drawn edge at the same 8dp. Same centre line.
            head.setPadding(Ui.dp(a, 4), Ui.dp(a, 8),
                Ui.dp(a, 8), Ui.dp(a, 2));
            head.setGravity(Gravity.CENTER_VERTICAL);
            FrameLayout back = Ui.fadedBackAction(a, p,
                v -> onBack.run());
            head.addView(back);
            TextView t = Ui.text(a, "Select Files", 20, p.text, true);
            t.setSingleLine(true);
            t.setEllipsize(null);
            if (Build.VERSION.SDK_INT >= 26) {
                t.setAutoSizeTextTypeUniformWithConfiguration(
                    15, 20, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            }
            t.setPadding(Ui.dp(a, 4), 0, Ui.dp(a, 4), 0);
            t.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            head.addView(t);
            head.addView(Ui.iconAction(a, p, "search", "Search",
                p.text, v -> {
                    boolean show = searchWrap.getVisibility()
                        != View.VISIBLE;
                    searchWrap.setVisibility(show
                        ? View.VISIBLE : View.GONE);
                    if (show) searchInput.requestFocus();
                    else searchInput.setText("");
                }));
            head.addView(Ui.iconAction(a, p, "select",
                multi ? "Select all" : "Clear selection", p.text,
                v -> {
                    boolean allVisible = multi
                        && !visible.isEmpty();
                    if (allVisible) {
                        for (Item item : visible) {
                            if (!selected.containsKey(
                                    item.key())) {
                                allVisible = false;
                                break;
                            }
                        }
                    }
                    if (!multi) {
                        clearSelectionState();
                    } else if (allVisible) {
                        // Off removes visible only; picks from
                        // another list survive (v1.14.31).
                        for (Item item : visible) {
                            selected.remove(item.key());
                        }
                    } else {
                        for (Item item : visible) {
                            setItemSelected(item, true);
                        }
                    }
                    repaintAllRows();
                    paintSelectionBar();
                }));
            // Explicit device/system manager option, top folder
            // icon with a clear Device label. This is the only
            // route out of Zyro's manager, and only on tap.
            LinearLayout device = Ui.row(a);
            device.setGravity(Gravity.CENTER);
            device.setPadding(Ui.dp(a, 10), 0,
                Ui.dp(a, 8), 0);
            device.setLayoutParams(Ui.lp(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(a, 40)));
            device.setBackground(Ui.tintSurface(a, p,
                Ui.iconColorFor("folder"), 999));
            device.addView(Ui.icon(a, "folder", 20,
                Ui.iconColorFor("folder")));
            TextView deviceLabel = Ui.text(a, "Device", 12.5f,
                p.text, true);
            deviceLabel.setPadding(Ui.dp(a, 6), 0, 0, 0);
            device.addView(deviceLabel);
            device.setContentDescription(
                "Use device file manager");
            Ui.ripple(device, p, 999);
            Ui.pressable(device);
            device.setOnClickListener(v -> {
                a.hapticTick(v);
                openSystemPicker();
            });
            head.addView(device);
            return head;
        }

        /** All | Folder premium segment (v1.14.5): full-width
         *  rounded pill track like Manager | Output Folder,
         *  equal halves, selected white pill with dark text,
         *  unselected muted, soft settle on change. Replaces
         *  the old red text + red underline tabs. */
        private View pickerTabsRow() {
            // v1.14.7 owner video: the selected pill must slide
            // cleanly, never scale-settle with both sides looking
            // white/faded. One white pill view behind the labels
            // translates between halves; labels only change text
            // colour, no background swap, no press scale.
            FrameLayout seg = new FrameLayout(a);
            pickerSegTrack = seg;
            seg.setTag("pickerSegment");
            seg.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
            seg.setBackground(Ui.solid(a, p.card, 999));
            // v1.14.6 owner: thora chota upar neeche se.
            // 30dp halves + 2dp track padding = 34dp total
            // (was 40dp), width/halves/style unchanged.
            seg.setPadding(Ui.dp(a, 2), Ui.dp(a, 2),
                Ui.dp(a, 2), Ui.dp(a, 2));
            pickerSegPill = new View(a);
            pickerSegPill.setBackground(Ui.solid(a, Color.WHITE, 999));
            pickerSegPill.setLayoutParams(new FrameLayout.LayoutParams(
                0, Ui.dp(a, 30), Gravity.START | Gravity.CENTER_VERTICAL));
            seg.addView(pickerSegPill);
            LinearLayout labels = Ui.row(a);
            labels.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
            String[] labelText = {"All", "Folder"};
            pickerTabs = new TextView[2];
            for (int i = 0; i < 2; i++) {
                final int idx = i;
                TextView b = Ui.text(a, labelText[i], 13.5f,
                    p.muted, true);
                b.setGravity(Gravity.CENTER);
                b.setSingleLine(true);
                b.setEllipsize(null);
                b.setLayoutParams(new LinearLayout.LayoutParams(
                    0, Ui.dp(a, 30), 1f));
                b.setContentDescription(labelText[i]);
                Ui.ripple(b, p, 999);
                b.setOnClickListener(v -> {
                    a.hapticTick(v);
                    int target = idx == 0 ? TAB_RECENT : TAB_FOLDERS;
                    if (tab == target) return;
                    listDirection = idx == 1 ? 1 : -1;
                    tab = target;
                    if (idx == 0) {
                        bucketFilter = null;
                        bucketFilterLabel = null;
                    }
                    paintPickerTabs();
                    renderList(true);
                });
                pickerTabs[i] = b;
                labels.addView(b);
            }
            seg.addView(labels);
            // Pill width is half the inner track; snap it (and
            // its resting x) on first layout / resize, never
            // mid-slide.
            seg.addOnLayoutChangeListener((v, l, t, r, btm,
                    ol, ot, orr, ob) -> {
                int inner = (r - l) - seg.getPaddingLeft()
                    - seg.getPaddingRight();
                if (inner <= 0) return;
                FrameLayout.LayoutParams lp =
                    (FrameLayout.LayoutParams)
                        pickerSegPill.getLayoutParams();
                if (lp.width != inner / 2) {
                    lp.width = inner / 2;
                    pickerSegPill.setLayoutParams(lp);
                }
                if (!pickerSegAnimating) {
                    pickerSegPill.setTranslationX(
                        Logic.segmentPillX(inner,
                            Math.max(0, pickerSegPainted)));
                }
            });
            return seg;
        }

        /** Step 31 fast scroller: slim thumb on the right
         *  edge for long libraries, 48dp touch width, drag
         *  jumps through the whole list. Appears only when
         *  the list is long; never covers selection bar. */
        private void buildFastScroller() {
            FrameLayout thumb = new FrameLayout(a);
            fastThumb = thumb;
            View pill = new View(a);
            pill.setBackground(Ui.solid(a,
                p.dark ? 0xFF8FA3D9 : 0xFF5B7DB8, 999));
            FrameLayout.LayoutParams pillLp =
                new FrameLayout.LayoutParams(Ui.dp(a, 6),
                    Ui.dp(a, 56), Gravity.CENTER_VERTICAL
                        | Gravity.END);
            pillLp.setMargins(0, 0, Ui.dp(a, 4), 0);
            thumb.addView(pill, pillLp);
            FrameLayout.LayoutParams lp =
                new FrameLayout.LayoutParams(Ui.dp(a, 48),
                    Ui.dp(a, 72), Gravity.TOP | Gravity.END);
            thumb.setLayoutParams(lp);
            thumb.setContentDescription("Fast scroll");
            thumb.setVisibility(View.GONE);
            thumb.setOnTouchListener((v, ev) -> {
                int act = ev.getActionMasked();
                if (act == MotionEvent.ACTION_DOWN
                        || act == MotionEvent.ACTION_MOVE) {
                    int[] loc = new int[2];
                    root.getLocationOnScreen(loc);
                    float touchFrac = fastTouchFraction(
                        ev.getRawY() - loc[1]);
                    if (act == MotionEvent.ACTION_DOWN) {
                        fastDragging = true;
                        // Grab offset: touching the thumb
                        // must not jump the list.
                        fastGrabOffset = touchFrac
                            - fastCurrentFraction();
                    }
                    float frac = Math.max(0f, Math.min(1f,
                        touchFrac - fastGrabOffset));
                    fastScrollToFraction(frac);
                    paintFastScroller();
                    return true;
                }
                if (act == MotionEvent.ACTION_UP
                        || act == MotionEvent.ACTION_CANCEL) {
                    fastDragging = false;
                    paintFastScroller();
                    return true;
                }
                return false;
            });
            root.addView(thumb);
            scrollView.getViewTreeObserver()
                .addOnScrollChangedListener(() -> {
                    if (scrollView == null
                            || !scrollView.isAttachedToWindow()) {
                        return;
                    }
                    paintFastScroller();
                    // Auto-append the next chunk near the
                    // bottom: 10,000 files scroll without
                    // tapping Show more again and again.
                    if (pendingChunk == null
                            && rendered < renderItems.size()
                            && listCol != null
                            && scrollView.getScrollY()
                                + scrollView.getHeight()
                                > listCol.getHeight()
                                    - Ui.dp(a, 900)) {
                        appendRows();
                    }
                });
        }

        /** Virtual content height for the whole list,
         *  not only rendered chunks: per-item height from
         *  what is rendered, times every item (critic P0:
         *  the thumb could not reach unrendered files). */
        private int fastVirtualHeight() {
            if (listCol == null || rendered <= 0
                    || renderItems.isEmpty()) {
                return listCol == null ? 0
                    : listCol.getHeight();
            }
            float perItem = listCol.getHeight()
                / (float) rendered;
            return (int) (perItem * renderItems.size());
        }

        private float fastCurrentFraction() {
            if (scrollView == null) return 0f;
            return Logic.fastScrollFraction(
                scrollView.getScrollY(), fastVirtualHeight(),
                scrollView.getHeight());
        }

        private float fastTouchFraction(float yInRoot) {
            int top = Ui.dp(a, 70);
            int travel = Math.max(1, root.getHeight()
                - Ui.dp(a, 72) - Ui.dp(a, 140));
            return Math.max(0f, Math.min(1f,
                (yInRoot - top) / (float) travel));
        }

        private void fastScrollToFraction(float frac) {
            if (scrollView == null || renderItems.isEmpty()) {
                return;
            }
            int targetItem = (int) (frac
                * (renderItems.size() - 1));
            if (targetItem + PAGE > rendered
                    && pendingChunk == null) {
                restoreRendered = Math.min(
                    renderItems.size(), targetItem + PAGE);
                appendRows();
            }
            final int y = Logic.fastScrollY(frac,
                fastVirtualHeight(), scrollView.getHeight());
            scrollView.post(() -> scrollView.scrollTo(0, y));
        }

        private void paintFastScroller() {
            if (fastThumb == null || scrollView == null
                    || listCol == null) {
                return;
            }
            boolean listShowing = tab != TAB_FOLDERS
                && !(browse && homeMode && query.isEmpty())
                && rendered > 0 && !renderItems.isEmpty();
            int virtualH = fastVirtualHeight();
            int viewportH = scrollView.getHeight();
            boolean show = listShowing
                && virtualH > viewportH * 3
                && renderItems.size() > PAGE;
            fastThumb.setVisibility(show
                ? View.VISIBLE : View.GONE);
            if (!show || root.getHeight() <= 0) return;
            float frac = fastCurrentFraction();
            int travel = Math.max(0, root.getHeight()
                - Ui.dp(a, 72) - Ui.dp(a, 140));
            fastThumb.setTranslationY(
                Ui.dp(a, 70) + frac * travel);
            fastThumb.setAlpha(fastDragging ? 1f : 0.75f);
        }

        private void paintPickerTabs() {
            if (pickerTabs.length < 2) return;
            boolean folder = tab == TAB_FOLDERS;
            int painted = folder ? 1 : 0;
            for (int i = 0; i < 2; i++) {
                boolean sel = (i == 1) == folder;
                pickerTabs[i].setBackground(null);
                pickerTabs[i].setTextColor(sel
                    ? Ui.INK : p.muted);
            }
            if (pickerSegPill != null && pickerSegTrack != null) {
                int inner = pickerSegTrack.getWidth()
                    - pickerSegTrack.getPaddingLeft()
                    - pickerSegTrack.getPaddingRight();
                float targetX = Logic.segmentPillX(inner, painted);
                // v1.14.42: segment pill jumps instantly to
                // its half; sliding it painted the segment
                // twice (owner video double segment).
                pickerSegAnimating = false;
                if (inner > 0) {
                    pickerSegPill.setTranslationX(targetX);
                }
            }
            pickerSegPainted = painted;
        }

        private String sortName() {
            switch (sort) {
                case 1: return "Size";
                case 2: return "Duration";
                case 3: return "Name";
                default: return "Date";
            }
        }

        /** Sort by: Date row; tap cycles Date/Size/Duration/Name. */
        private View sortRow() {
            LinearLayout row = Ui.row(a);
            row.setPadding(Ui.dp(a, 8), Ui.dp(a, 10),
                Ui.dp(a, 8), Ui.dp(a, 2));
            TextView pre = Ui.text(a, "Sort by:  ", 13.5f,
                p.muted, false);
            row.addView(pre);
            sortLabel = Ui.text(a, sortName(), 13.5f, p.text, true);
            row.addView(sortLabel);
            row.addView(Ui.icon(a, "sort", 16, p.muted));
            row.setContentDescription("Sort by " + sortName()
                + ", tap to change");
            Ui.ripple(row, p, 12);
            row.setClickable(true);
            row.setOnClickListener(v -> {
                a.hapticTick(v);
                sort = (sort + 1) % SORTS.length;
                sortLabel.setText(sortName());
                row.setContentDescription("Sort by " + sortName()
                    + ", tap to change");
                renderList(true);
            });
            return row;
        }

        /** Browse filter + sort row (v1.14.18 preview):
         *  All dropdown left, count, sort name and direction
         *  arrow right. Menus are real cards, no tick marks;
         *  the chosen row is tinted and bold. */
        private View browseSortRow() {
            LinearLayout row = Ui.row(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(a, 12), Ui.dp(a, 2),
                Ui.dp(a, 8), Ui.dp(a, 2));
            row.setLayoutParams(Ui.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 40)));
            LinearLayout filterTap = Ui.row(a);
            filterTapView = filterTap;
            filterTap.setGravity(Gravity.CENTER_VERTICAL);
            filterTap.setPadding(Ui.dp(a, 4), Ui.dp(a, 8),
                Ui.dp(a, 8), Ui.dp(a, 8));
            filterLabel = Ui.text(a, typeFilterLabel(), 14.5f,
                p.text, true);
            filterTap.addView(filterLabel);
            filterTap.addView(Ui.hSpacer(a, 3));
            filterTap.addView(Ui.text(a, "\u25BE", 13, p.muted,
                true));
            filterTap.setContentDescription(
                "Filter, " + typeFilterLabel() + ", tap to change");
            Ui.ripple(filterTap, p, 12);
            Ui.pressable(filterTap);
            filterTap.setClickable(true);
            filterTap.setOnClickListener(v -> {
                a.hapticTick(v);
                int sel = essentialsOnly ? 1
                    : typeFilter == 0 ? 0 : typeFilter + 1;
                showMenuCard(v, "Show", new String[]{
                        "All", "Essentials", "Videos", "Audio",
                        "Images"},
                    null, null, sel, false, index -> {
                        essentialsOnly = index == 1;
                        typeFilter = index <= 1 ? 0 : index - 1;
                        paintChrome();
                        renderList(true);
                    });
            });
            row.addView(filterTap);
            View fill = new View(a);
            fill.setLayoutParams(new LinearLayout.LayoutParams(
                0, 1, 1f));
            row.addView(fill);
            LinearLayout sortTap = Ui.row(a);
            sortTapView = sortTap;
            sortTap.setGravity(Gravity.CENTER_VERTICAL);
            sortTap.setPadding(Ui.dp(a, 6), Ui.dp(a, 8),
                Ui.dp(a, 4), Ui.dp(a, 8));
            sortTap.addView(Ui.icon(a, "menu", 17, p.muted));
            sortTap.addView(Ui.hSpacer(a, 6));
            sortLabel = Ui.text(a, Logic.filesSortLabel(sort),
                14.5f, p.text, true);
            sortTap.addView(sortLabel);
            sortTap.setContentDescription("Sort by "
                + Logic.filesSortLabel(sort) + ", tap to change");
            Ui.ripple(sortTap, p, 12);
            Ui.pressable(sortTap);
            sortTap.setClickable(true);
            sortTap.setOnClickListener(v -> {
                a.hapticTick(v);
                final int[] values = {3, 0, 1, 4, 2};
                int selectedIndex = 1;
                for (int i = 0; i < values.length; i++) {
                    if (values[i] == sort) selectedIndex = i;
                }
                showMenuCard(v, "Sort by", new String[]{
                        "Name", "Date", "Size", "Type",
                        "Duration"},
                    null, null, selectedIndex, true, index -> {
                        sort = values[index];
                        paintChrome();
                        renderList(true);
                    });
            });
            row.addView(sortTap);
            sortDirLabel = Ui.text(a, "\u2193", 17, p.text, true);
            sortDirLabel.setGravity(Gravity.CENTER);
            sortDirLabel.setLayoutParams(Ui.lp(Ui.dp(a, 40),
                Ui.dp(a, 40)));
            Ui.ripple(sortDirLabel, p, 999);
            Ui.pressable(sortDirLabel);
            sortDirLabel.setClickable(true);
            sortDirLabel.setOnClickListener(v -> {
                a.hapticTick(v);
                sortReverse = !sortReverse;
                paintChrome();
                renderList(true);
            });
            row.addView(sortDirLabel);
            return row;
        }

        /** Anchored menu card (v1.14.23, owner screenshots):
         *  opens beside the button that opened it, Samsung
         *  style, never a bottom sheet. Below the button when
         *  it fits, above when it does not (selection More),
         *  clamped on screen, outside tap closes. Icon rows,
         *  hairline dividers, selected tint, never a tick. */
        private void showMenuCard(View anchor, String title,
                String[] labels, String[] icons, int[] colors,
                int selectedIndex, boolean alignEnd,
                java.util.function.IntConsumer click) {
            Dialog dialog = new Dialog(a);
            dialog.setCancelable(true);
            dialog.setCanceledOnTouchOutside(true);
            LinearLayout card = Ui.column(a);
            card.setBackground(Ui.menuSurface(a, p));
            card.setPadding(Ui.dp(a, Logic.MENU_CARD_PAD_DP),
                Ui.dp(a, Logic.MENU_CARD_PAD_DP),
                Ui.dp(a, Logic.MENU_CARD_PAD_DP),
                Ui.dp(a, Logic.MENU_CARD_PAD_DP));
            if (title != null && !title.isEmpty()) {
                TextView head = Ui.text(a, title, 11.5f,
                    p.muted, true);
                head.setPadding(Ui.dp(a, 10), Ui.dp(a, 3),
                    Ui.dp(a, 10), Ui.dp(a, 5));
                card.addView(head);
            }
            for (int i = 0; i < labels.length; i++) {
                final int index = i;
                if (i > 0) {
                    View divider = new View(a);
                    divider.setBackgroundColor(p.cardBorder);
                    LinearLayout.LayoutParams dLp = Ui.lp(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Math.max(1, Ui.dp(a, 1)));
                    dLp.setMargins(Ui.dp(a, 10), 0,
                        Ui.dp(a, 10), 0);
                    divider.setLayoutParams(dLp);
                    card.addView(divider);
                }
                LinearLayout row = Ui.row(a);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Ui.dp(a, 10), 0, Ui.dp(a, 10), 0);
                row.setLayoutParams(Ui.lp(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Ui.dp(a, Logic.MENU_ROW_DP)));
                if (index == selectedIndex) {
                    row.setBackground(Ui.tintSurface(a, p,
                        Ui.SELECTION_BLUE, 14));
                }
                if (icons != null && index < icons.length
                        && icons[index] != null) {
                    int color = colors != null
                            && index < colors.length
                        ? colors[index] : p.text;
                    row.addView(Ui.icon(a, icons[index],
                        Logic.MENU_ICON_DP, color));
                    row.addView(Ui.hSpacer(a, 12));
                }
                TextView label = Ui.text(a, labels[index],
                    Logic.MENU_TEXT_SP, p.text,
                    index == selectedIndex);
                label.setSingleLine(true);
                label.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.addView(label);
                row.setContentDescription(labels[index]
                    + (index == selectedIndex ? ", selected" : ""));
                Ui.ripple(row, p, 14);
                Ui.pressable(row);
                row.setClickable(true);
                row.setOnClickListener(v -> {
                    a.hapticTick(v);
                    dialog.dismiss();
                    click.accept(index);
                });
                card.addView(row);
            }
            android.widget.ScrollView menuScroll =
                new android.widget.ScrollView(a);
            menuScroll.setVerticalScrollBarEnabled(false);
            menuScroll.addView(card);
            dialog.setContentView(menuScroll);
            Window window = dialog.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));
                int screenW = a.getResources().getDisplayMetrics()
                    .widthPixels;
                int screenH = a.getResources().getDisplayMetrics()
                    .heightPixels;
                int widthPx = Ui.menuWidthPx(a, labels,
                    icons != null, false);
                card.measure(
                    View.MeasureSpec.makeMeasureSpec(widthPx,
                        View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0,
                        View.MeasureSpec.UNSPECIFIED));
                int[] loc = new int[2];
                if (anchor != null) {
                    anchor.getLocationOnScreen(loc);
                }
                int menuH = Math.min(
                    card.getMeasuredHeight(),
                    Ui.menuMaxHeightPx(a));
                int[] place = Logic.menuPlacement(loc[0], loc[1],
                    anchor == null ? 0 : anchor.getWidth(),
                    anchor == null ? 0 : anchor.getHeight(),
                    widthPx, menuH,
                    screenW, screenH, Ui.dp(a, 12),
                    Ui.dp(a, 6), alignEnd);
                window.setLayout(widthPx, menuH);
                android.view.WindowManager.LayoutParams attrs =
                    window.getAttributes();
                attrs.gravity = Gravity.TOP | Gravity.LEFT;
                attrs.x = place[0];
                attrs.y = place[1];
                attrs.dimAmount = 0.18f;
                attrs.windowAnimations = 0;
                window.setAttributes(attrs);
                window.addFlags(android.view.WindowManager
                    .LayoutParams.FLAG_DIM_BEHIND);
            }
            dialog.show();
        }

        /** v1.14.28 Samsung selection header: All circle
         *  with "All" under it at the left, big "N selected"
         *  beside it, plain Cancel text at the right. No
         *  pills. The Files title/PRO/segment above hide
         *  while this shows, so the list gets the space. */
        private View selectionHeader() {
            selHeader = Ui.row(a);
            selHeader.setTag("selectionHeader");
            selHeader.setGravity(Gravity.CENTER_VERTICAL);
            selHeader.setPadding(Ui.dp(a, 16), Ui.dp(a, 6),
                Ui.dp(a, 16), Ui.dp(a, 2));
            selHeader.setLayoutParams(Ui.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 64)));
            LinearLayout allCol = Ui.column(a);
            allCol.setGravity(Gravity.CENTER);
            allCol.setLayoutParams(Ui.lp(Ui.dp(a, 48),
                Ui.dp(a, 56)));
            allCircle = new Ui.CheckCircleView(a, p);
            allCircle.setLayoutParams(Ui.lp(Ui.dp(a, 26),
                Ui.dp(a, 26)));
            allCol.addView(allCircle);
            TextView allLabel = Ui.text(a, "All", 12, p.muted,
                false);
            allLabel.setGravity(Gravity.CENTER);
            allLabel.setIncludeFontPadding(false);
            allLabel.setPadding(0, Ui.dp(a, 3), 0, 0);
            allCol.addView(allLabel);
            allCol.setContentDescription("Select all visible");
            Ui.ripple(allCol, p, 14);
            Ui.pressable(allCol);
            allCol.setClickable(true);
            allCol.setOnClickListener(v -> {
                a.hapticTick(v);
                toggleSelectAllVisible();
            });
            selHeader.addView(allCol);
            LinearLayout countCol = Ui.column(a);
            countCol.setGravity(Gravity.CENTER_VERTICAL);
            countCol.setPadding(Ui.dp(a, 14), 0, 0, 0);
            selHeaderText = Ui.text(a, "", 22, p.text, true);
            selHeaderText.setSingleLine(true);
            selHeaderText.setIncludeFontPadding(false);
            countCol.addView(selHeaderText);
            // v1.14.29 Samsung: real total size of the
            // selection sits under the count.
            selHeaderSize = Ui.text(a, "", 13, p.muted, false);
            selHeaderSize.setSingleLine(true);
            selHeaderSize.setIncludeFontPadding(false);
            selHeaderSize.setPadding(0, Ui.dp(a, 3), 0, 0);
            countCol.addView(selHeaderSize);
            selHeader.addView(countCol);
            View fill = new View(a);
            fill.setLayoutParams(new LinearLayout.LayoutParams(
                0, 1, 1f));
            selHeader.addView(fill);
            TextView cancel = Ui.text(a, "Cancel", 17, p.text,
                true);
            cancel.setGravity(Gravity.CENTER);
            cancel.setPadding(Ui.dp(a, 12), Ui.dp(a, 10),
                Ui.dp(a, 4), Ui.dp(a, 10));
            cancel.setLayoutParams(Ui.lp(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Ui.dp(a, 48)));
            cancel.setContentDescription("Cancel selection");
            cancel.setClickable(true);
            Ui.ripple(cancel, p, 14);
            Ui.pressable(cancel);
            cancel.setOnClickListener(v -> {
                a.hapticTick(v);
                clearSelectionState();
                selectMode = false;
                repaintAllRows();
                paintFolderCircles();
                paintSelectionBar();
            });
            selHeader.addView(cancel);
            selHeader.setVisibility(View.GONE);
            return selHeader;
        }

        private void paintCircle(Ui.CheckCircleView c,
                boolean filled) {
            if (c != null) c.setChecked(filled, a.motionEnabled());
        }

        private void paintSectionCircles() {
            for (java.util.Map.Entry<Long, Ui.CheckCircleView> e
                    : sectionCircles.entrySet()) {
                Ui.CheckCircleView c = e.getValue();
                c.setVisibility(selectMode
                        || hasSelection()
                    ? View.VISIBLE : View.GONE);
                int total = 0, sel = 0;
                for (Item it : visible) {
                    long day = Logic.galleryDayKey(it.dateMs,
                        java.util.TimeZone.getDefault()
                            .getOffset(it.dateMs));
                    if (day == e.getKey()) {
                        total++;
                        if (selected.containsKey(it.key())) sel++;
                    }
                }
                paintCircle(c, total > 0 && sel == total);
            }
        }

        private View selectionBar() {
            LinearLayout bar = Ui.row(a);
            selBar = bar;
            // One slim contextual bar replacing the dock:
            // same footprint/position/surface as the slim
            // 64dp dock family, 58dp, never stacked above a
            // second big bar. v1.14.10 premium slim pill:
            // 14dp sides like the dock, count left, Clear,
            // refined Next (owner: old bar was bakwas).
            // v1.14.28 Samsung liquid bar: deep soft grey in
            // dark, white in light, thin floating pill. The
            // old thick near-black bar in both themes is gone.
            bar.setBackground(browse
                ? Ui.solid(a, p.dark ? 0xFF2B3049 : 0xFFFFFFFF,
                    999)
                : Ui.floatingBarSurface(a, p));
            Ui.softShadow(bar, p, 8, 999);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setPadding(Ui.dp(a, 5), Ui.dp(a, 5),
                Ui.dp(a, 5), Ui.dp(a, 5));
            FrameLayout.LayoutParams barLp =
                new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Ui.dp(a, browse ? 54 : 58));
            barLp.gravity = Gravity.BOTTOM;
            int baseBottom = browse ? 10 : 12;
            barLp.setMargins(Ui.dp(a, browse ? 12 : 14), 0,
                Ui.dp(a, browse ? 12 : 14),
                Ui.dp(a, baseBottom) + a.systemBottomInsetPx);
            bar.setLayoutParams(barLp);
            a.registerFloatingBar(bar, baseBottom);

            LinearLayout texts = Ui.column(a);
            texts.setGravity(Gravity.CENTER_VERTICAL);
            texts.setPadding(Ui.dp(a, 12), 0, Ui.dp(a, 4), 0);
            texts.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            selText = Ui.text(a, "0 selected", 13, p.text, true);
            selText.setSingleLine(true);
            selTotal = Ui.text(a, "", 10.5f, p.muted, false);
            selTotal.setSingleLine(true);
            texts.addView(selText);
            texts.addView(selTotal);
            bar.addView(texts);

            clearBtn = Ui.text(a, "\u00D7 Clear", 12, p.muted, true);
            clearBtn.setGravity(Gravity.CENTER);
            clearBtn.setLayoutParams(Ui.lp(Ui.dp(a, 54),
                Ui.dp(a, 48)));
            clearBtn.setContentDescription("Clear selection");
            Ui.ripple(clearBtn, p, 999);
            Ui.pressable(clearBtn);
            clearBtn.setClickable(true);
            clearBtn.setOnClickListener(v -> {
                if (!hasSelection()) return;
                a.hapticTick(v);
                clearSelectionState();
                repaintAllRows();
                paintSelectionBar();
            });
            bar.addView(clearBtn);

            if (browse) {
                texts.setVisibility(View.GONE);
                clearBtn.setVisibility(View.GONE);
                bar.addView(Ui.slimBarAction(a, p, "compress",
                    "Compress", Ui.SELECTION_BLUE, Ui.SELECTION_BLUE,
                    v -> compressSelected()));
                bar.addView(Ui.slimBarAction(a, p, "move", "Move",
                    p.text, p.text,
                    v -> showMoveCopySheet(true)));
                bar.addView(Ui.slimBarAction(a, p, "copy", "Copy",
                    p.text, p.text,
                    v -> showMoveCopySheet(false)));
                bar.addView(Ui.slimBarAction(a, p, "share", "Share",
                    p.text, p.text,
                    v -> shareSelected()));
                bar.addView(Ui.slimBarAction(a, p, "trash", "Delete",
                    p.text, p.text,
                    v -> deleteSelected()));
                bar.addView(Ui.slimBarAction(a, p, "more", "More",
                    p.text, p.text,
                    v -> showMoreMenu(v)));
            }
            if (browse) {
                for (int i = 0; i < bar.getChildCount(); i++) {
                    View child = bar.getChildAt(i);
                    if (child.getVisibility() == View.VISIBLE) {
                        child.setLayoutParams(
                            new LinearLayout.LayoutParams(
                                0, Ui.dp(a, 44), 1f));
                    }
                }
            }
            nextBtn = Ui.text(a, browse ? "Done" : "Next", 14.5f, Color.WHITE, true);
            nextBtn.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams nextLp = Ui.lp(
                Ui.dp(a, browse ? 72 : 82), Ui.dp(a, 46));
            nextLp.setMargins(Ui.dp(a, 4), 0, 0, 0);
            nextBtn.setLayoutParams(nextLp);
            if (browse) nextBtn.setVisibility(View.GONE);
            nextBtn.setContentDescription("Next with selected files");
            nextBtn.setClickable(true);
            Ui.pressable(nextBtn);
            nextBtn.setOnClickListener(v -> {
                if (!hasSelection()) {
                    a.toast("Select at least one file first.");
                    return;
                }
                a.haptic(v);
                List<Uri> out = new ArrayList<>();
                for (Item item : selected.values()) out.add(item.uri);
                cb.onPicked(out);
            });
            bar.addView(nextBtn);
            return bar;
        }

        private String mimeOf(Item item) {
            String t = null;
            try { t = a.getContentResolver().getType(item.uri); }
            catch (Exception ignored) {}
            if (t != null) return t;
            return item.audio ? "audio/*"
                : item.image ? "image/*" : "video/*";
        }
        private void shareSelected() {
            if (!hasSelection()) {
                a.toast("Select at least one file first."); return;
            }
            List<Item> list = expandedSelectedItems();
            if (list.isEmpty()) {
                a.toast("Nothing to share in that folder."); return;
            }
            try {
                Intent intent;
                if (list.size() == 1 && selectedFolders.isEmpty()) {
                    Item item = list.get(0);
                    intent = new Intent(Intent.ACTION_SEND);
                    intent.setType(mimeOf(item));
                    intent.putExtra(Intent.EXTRA_STREAM, item.uri);
                    intent.setClipData(android.content.ClipData
                        .newRawUri("file", item.uri));
                } else {
                    intent = new Intent(Intent.ACTION_SEND_MULTIPLE);
                    intent.setType("*/*");
                    java.util.ArrayList<Uri> uris =
                        new java.util.ArrayList<>();
                    for (Item item : list) uris.add(item.uri);
                    intent.putParcelableArrayListExtra(
                        Intent.EXTRA_STREAM, uris);
                    // v1.14.31: ClipData carries EVERY uri, so
                    // the read grant reaches all files, not
                    // only the first (receivers that read
                    // ClipData dropped the rest).
                    if (!uris.isEmpty()) {
                        android.content.ClipData clip =
                            android.content.ClipData.newRawUri(
                                "files", uris.get(0));
                        for (int i = 1; i < uris.size(); i++) {
                            clip.addItem(new android.content
                                .ClipData.Item(uris.get(i)));
                        }
                        intent.setClipData(clip);
                    }
                }
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                a.startActivity(Intent.createChooser(intent, "Share"));
            } catch (Exception e) {
                a.toast("Could not share those files.");
            }
        }
        private void openSelected() {
            if (!hasSelection()) {
                a.toast("Select a file first."); return;
            }
            List<Item> list = expandedSelectedItems();
            if (list.isEmpty()) {
                a.toast("Nothing to open in that folder."); return;
            }
            if (list.size() > 1) {
                a.toast("Opening the first selected file.");
            }
            Item item = list.get(0);
            try {
                Intent intent = new Intent(Intent.ACTION_VIEW);
                intent.setDataAndType(item.uri, mimeOf(item));
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                a.startActivity(intent);
            } catch (Exception e) {
                a.toast("No player found.");
            }
        }
        /** Step 31 consent helper, critic-corrected:
         *  requests are chunked (system limit 2000 URIs).
         *  For delete, the system deletes the items itself
         *  on approval, so onGranted receives how many URIs
         *  the system deleted - never retry-delete. For
         *  write (move/rename), onGranted runs only when
         *  every chunk was approved, then the caller
         *  retries the update. Declined chunks stop the
         *  sequence; earlier delete chunks stay deleted
         *  and are counted honestly. */
        private void withConsent(List<Uri> refused,
                boolean delete,
                java.util.function.Consumer<Integer> onGranted,
                Runnable declined) {
            withConsentChunk(refused, delete, 0, 0,
                onGranted, declined);
        }

        private void withConsentChunk(List<Uri> refused,
                boolean delete, int from, int grantedSoFar,
                java.util.function.Consumer<Integer> onGranted,
                Runnable declined) {
            if (from >= refused.size()) {
                onGranted.accept(grantedSoFar);
                return;
            }
            int to = Math.min(refused.size(),
                from + Logic.CONSENT_CHUNK);
            List<Uri> chunk = refused.subList(from, to);
            android.app.PendingIntent pending = delete
                ? MediaRepository.deleteRequest(a, chunk)
                : MediaRepository.writeRequest(a, chunk);
            if (pending == null) {
                if (delete && grantedSoFar > 0) {
                    onGranted.accept(grantedSoFar);
                } else {
                    declined.run();
                }
                return;
            }
            a.requestMediaConsent(pending, granted -> {
                if (granted) {
                    withConsentChunk(refused, delete, to,
                        grantedSoFar + (to - from),
                        onGranted, declined);
                } else if (delete && grantedSoFar > 0) {
                    onGranted.accept(grantedSoFar);
                } else {
                    declined.run();
                }
            });
        }

        private void runFileWork(Runnable work) {
            try {
                a.thumbExecutor.execute(work);
            } catch (Exception e) {
                new Thread(work).start();
            }
        }

        private void deleteSelected() {
            if (!hasSelection()) {
                a.toast("Select at least one file first."); return;
            }
            int entries = selectionCount();
            List<Item> list = expandedSelectedItems();
            Screens.confirmDialog(a, "Delete " + entries
                    + (entries == 1 ? " item?" : " items?"),
                "The selected files will be deleted from your phone."
                    + (selectedFolders.isEmpty() ? ""
                        : " A chosen folder deletes the media inside it."),
                "Delete", () -> {
                    a.toast("Deleting...");
                    runFileWork(() -> {
                        int done = 0;
                        List<Item> refused = new ArrayList<>();
                        for (Item item : list) {
                            if (MediaRepository.tryDelete(a,
                                    item.uri)) {
                                done++;
                            } else {
                                refused.add(item);
                            }
                        }
                        final int fDone = done;
                        main.post(() -> {
                            if (detached) return;
                            if (refused.isEmpty()) {
                                finishDelete(list, fDone);
                                return;
                            }
                            List<Uri> uris = new ArrayList<>();
                            for (Item item : refused) {
                                uris.add(item.uri);
                            }
                            // System deleted the granted
                            // chunks itself; count them.
                            withConsent(uris, true,
                                grantedCount -> {
                                    if (!detached) {
                                        finishDelete(list,
                                            fDone
                                                + grantedCount);
                                    }
                                }, () -> finishDelete(list,
                                    fDone));
                        });
                    });
                });
        }

        private void finishDelete(List<Item> list, int done) {
            if (a.prefs != null) {
                java.util.List<String> keys =
                    a.prefs.favouriteKeys();
                boolean changed = false;
                for (Item item : list) {
                    changed |= keys.remove(item.key());
                }
                if (changed) a.prefs.favouriteKeys(keys);
            }
            browseSelectedKeys.clear();
            browseSelectedFolderKeys.clear();
            a.toast(done == list.size() ? "Deleted."
                : "Deleted " + done + " of " + list.size()
                    + " files. Android refused the rest.");
            finishSelectionActionAndLoad();
        }

        /** v1.14.31 audit: one finish path for every
         *  selection action (Delete/Move/Copy/Rename/
         *  Favourites/Compress). Clear + leave select mode +
         *  repaint header/bar/rows FIRST, then reload, so a
         *  stale "N selected" header or bar can never sit
         *  over the refreshed list. */
        private void finishSelectionAction() {
            clearSelectionState();
            // Step 31 critic fix: a finished/cleared
            // selection must never resurrect from the
            // return-restore slots on the next reload.
            browseSelectedKeys.clear();
            browseSelectedFolderKeys.clear();
            selectMode = false;
            repaintAllRows();
            paintFolderCircles();
            paintSectionCircles();
            paintSelectionBar();
        }
        private void finishSelectionActionAndLoad() {
            finishSelectionAction();
            loadData();
        }
        private void clearSelection() {
            finishSelectionAction();
        }

        /** More card beside its button: Open, Rename,
         *  Details, Compress, Favourites. */
        private void showMoreMenu(View anchor) {
            if (!hasSelection()) {
                a.toast("Select at least one file first.");
                return;
            }
            List<Item> list = expandedSelectedItems();
            boolean allFavourite = a.prefs != null && !list.isEmpty();
            if (allFavourite) {
                java.util.Set<String> keys =
                    new HashSet<>(a.prefs.favouriteKeys());
                for (Item item : list) {
                    if (!keys.contains(item.key())) allFavourite = false;
                }
            }
            showMenuCard(anchor, null, new String[]{"Open",
                    "Use in tool", "Rename", "Details",
                    "Compress",
                    allFavourite ? "Remove favourite" : "Favourites"},
                new String[]{"open", "compress", "rename", "info",
                    "compress", "star"},
                new int[]{Ui.accentText(p), Ui.accentText(p),
                    Ui.accentText(p), Ui.accentText(p),
                    Ui.accentText(p), Ui.SELECTION_BLUE},
                -1, true, index -> {
                    if (index == 0) openSelected();
                    else if (index == 1) {
                        showSelectionTools(anchor);
                    } else if (index == 2) showRename();
                    else if (index == 3) showDetails();
                    else if (index == 4) compressSelected();
                    else toggleFavouritesSelected();
                });
        }

        /** Step 31: every matching tool for this selection,
         *  from the one registry. One file gets the full
         *  kind menu; many files get the multi tools with
         *  every file seeded. Mixed types say so plainly. */
        private void showSelectionTools(View anchor) {
            List<Item> list = expandedSelectedItems();
            if (list.isEmpty()) {
                a.toast("Select at least one file first.");
                return;
            }
            String kind = MediaRepository.kindWord(
                list.get(0).audio, list.get(0).image);
            for (Item item : list) {
                if (!kind.equals(MediaRepository.kindWord(
                        item.audio, item.image))) {
                    a.toast("Select files of one type to "
                        + "use a tool.");
                    return;
                }
            }
            String[][] rows = Logic.selectionTools(kind,
                list.size());
            if (rows.length == 0) {
                a.toast("No tool takes many "
                    + kind + " files yet.");
                return;
            }
            String[] labels = new String[rows.length];
            String[] icons = new String[rows.length];
            int[] colors = new int[rows.length];
            for (int i = 0; i < rows.length; i++) {
                labels[i] = rows[i][1];
                ToolRegistry.ToolDef def =
                    ToolRegistry.byId(rows[i][0]);
                icons[i] = def != null ? def.icon : rows[i][0];
                colors[i] = Ui.accentText(p);
            }
            List<Uri> uris = new ArrayList<>();
            for (Item item : list) uris.add(item.uri);
            Item first = list.get(0);
            showMenuCard(anchor, "Use in tool", labels, icons,
                colors, -1, true, index -> {
                    finishSelectionAction();
                    Screens.openSelectionTool(a, kind,
                        rows[index][0], uris, first.name,
                        first.sizeBytes, first.durationMs);
                });
        }

        private void toggleFavouritesSelected() {
            if (!hasSelection() || a.prefs == null) return;
            java.util.List<String> keys = a.prefs.favouriteKeys();
            List<Item> list = expandedSelectedItems();
            boolean allFavourite = !list.isEmpty();
            for (Item item : list) {
                if (!keys.contains(item.key())) {
                    allFavourite = false;
                }
            }
            int n = list.size();
            for (Item item : list) {
                if (allFavourite) keys.remove(item.key());
                else if (!keys.contains(item.key())) {
                    keys.add(item.key());
                }
            }
            a.prefs.favouriteKeys(keys);
            a.toast(allFavourite
                ? "Removed from Favourites."
                : n == 1 ? "Added to Favourites."
                    : n + " files added to Favourites.");
            boolean wasFavouritesList = favouritesOnly;
            finishSelectionAction();
            if (wasFavouritesList) renderList(true);
            else if (homeMode) renderList(false);
        }

        private View detailRow(String label, String value) {
            LinearLayout row = Ui.row(a);
            row.setGravity(Gravity.TOP);
            row.setPadding(0, Ui.dp(a, 7), 0, Ui.dp(a, 7));
            TextView name = Ui.text(a, label, 13, p.muted, true);
            name.setLayoutParams(Ui.lp(Ui.dp(a, 92),
                ViewGroup.LayoutParams.WRAP_CONTENT));
            row.addView(name);
            TextView text = Ui.text(a, value, 13.5f, p.text,
                false);
            text.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(text);
            return row;
        }

        private String detailDate(long ms) {
            if (ms <= 0) return "Unknown";
            return new java.text.SimpleDateFormat(
                "d MMM yyyy, h:mm a", Locale.US)
                .format(new java.util.Date(ms));
        }

        /** Real details from the media row itself. */
        private void showDetails() {
            if (!hasSelection()) return;
            List<Item> list = expandedSelectedItems();
            Dialog dialog = new Dialog(a);
            dialog.setCancelable(true);
            dialog.setCanceledOnTouchOutside(true);
            LinearLayout card = Ui.column(a);
            card.setBackground(Ui.sheetSurface(a, p));
            card.setPadding(Ui.dp(a, 20), Ui.dp(a, 18),
                Ui.dp(a, 20), Ui.dp(a, 14));
            TextView title = Ui.text(a, "Details", 18, p.text,
                true);
            card.addView(title);
            card.addView(Ui.spacer(a, 8));
            if (list.size() == 1) {
                Item item = list.get(0);
                card.addView(detailRow("Name", item.name));
                card.addView(detailRow("Size",
                    Logic.formatBytes(item.sizeBytes)));
                card.addView(detailRow("Date",
                    detailDate(item.dateMs)));
                card.addView(detailRow("Type",
                    (item.audio ? "Audio"
                        : item.image ? "Image" : "Video")
                        + " \u00B7 " + mimeOf(item)));
                String path = item.relPath != null
                        && !item.relPath.trim().isEmpty()
                    ? item.relPath.trim()
                        + (item.relPath.trim().endsWith("/")
                            ? "" : "/") + item.name
                    : (item.bucket == null ? "" : item.bucket
                        + "/") + item.name;
                card.addView(detailRow("Path", path));
                if (item.width > 0 && item.height > 0) {
                    card.addView(detailRow("Dimensions",
                        item.width + " x " + item.height));
                }
                if (item.durationMs > 0) {
                    card.addView(detailRow("Duration",
                        Logic.formatDuration(item.durationMs)));
                }
                if (a.prefs != null
                        && a.prefs.isFavourite(item.key())) {
                    card.addView(detailRow("Favourite", "Yes"));
                }
            } else {
                long total = 0;
                int videos = 0, audios = 0, images = 0;
                long oldest = Long.MAX_VALUE, newest = 0;
                for (Item item : list) {
                    total += item.sizeBytes;
                    if (item.audio) audios++;
                    else if (item.image) images++;
                    else videos++;
                    if (item.dateMs > 0) {
                        oldest = Math.min(oldest, item.dateMs);
                        newest = Math.max(newest, item.dateMs);
                    }
                }
                if (selectedFolders.size() == 1
                        && selected.isEmpty()) {
                    Folder only = selectedFolders.values()
                        .iterator().next();
                    card.addView(detailRow("Name", only.name));
                    card.addView(detailRow("Path",
                        only.path == null ? only.name : only.path));
                }
                card.addView(detailRow("Selected",
                    selectionCount()
                        + (selectionCount() == 1 ? " item" : " items")));
                card.addView(detailRow("Contains",
                    Logic.containsLabel(list.size(),
                        selectedFolders.size())));
                card.addView(detailRow("Total size",
                    Logic.formatBytes(total)));
                StringBuilder types = new StringBuilder();
                if (videos > 0) types.append(videos)
                    .append(videos == 1 ? " video" : " videos");
                if (audios > 0) {
                    if (types.length() > 0) types.append(", ");
                    types.append(audios)
                        .append(audios == 1 ? " audio" : " audio");
                }
                if (images > 0) {
                    if (types.length() > 0) types.append(", ");
                    types.append(images)
                        .append(images == 1 ? " image" : " images");
                }
                card.addView(detailRow("Types", types.toString()));
                if (newest > 0) {
                    card.addView(detailRow("Last modified",
                        oldest == Long.MAX_VALUE || oldest == newest
                            ? detailDate(newest)
                            : detailDate(oldest) + " to "
                                + detailDate(newest)));
                }
            }
            card.addView(Ui.spacer(a, 10));
            LinearLayout closeRow = Ui.row(a);
            closeRow.setGravity(Gravity.END);
            closeRow.addView(Ui.tonalButton(a, p, "Close",
                v -> dialog.dismiss()));
            card.addView(closeRow);
            dialog.setContentView(Ui.cappedScroll(a, card, 560));
            Window window = dialog.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));
                int widthPx = a.getResources().getDisplayMetrics()
                    .widthPixels - Ui.dp(a, 40);
                window.setLayout(widthPx,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
                android.view.WindowManager.LayoutParams attrs =
                    window.getAttributes();
                attrs.gravity = Gravity.CENTER;
                attrs.windowAnimations = 0;
                window.setAttributes(attrs);
            }
            dialog.show();
        }

        // -------------------------------------- Move / Copy
        // v1.14.25: real MediaStore move/copy. A chosen folder
        // moves the media inside it, keeping inner folders.
        // Anything Android refuses is counted and said plainly.
        private final java.util.Set<String> createdFolderPaths =
            new HashSet<>();

        private Uri collectionUri(Item item) {
            if (item.audio) {
                return MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
            }
            if (item.image) {
                return MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
            }
            return MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
        }

        /** Destination relative path for one item: files land
         *  in the chosen folder; a chosen folder keeps its
         *  inner structure under the chosen folder. */
        private String targetRelFor(Item item, String destPath,
                List<Folder> foldersSnapshot) {
            String dest = Logic.normalizeFolderPath(destPath);
            for (Folder f : foldersSnapshot) {
                String rel = Logic.normalizeFolderPath(item.relPath);
                String key = Logic.normalizeFolderPath(f.path);
                if (rel.equalsIgnoreCase(key)
                        || rel.toLowerCase(Locale.US)
                            .startsWith(key.toLowerCase(Locale.US)
                                + "/")) {
                    String inner = rel.length() > key.length()
                        ? rel.substring(key.length() + 1) : "";
                    String base = dest.isEmpty() ? f.name
                        : dest + "/" + f.name;
                    return inner.isEmpty() ? base : base + "/" + inner;
                }
            }
            return dest;
        }

        private String uniqueDisplayName(String name, String rel,
                List<Item> itemsSnapshot) {
            java.util.Set<String> taken = new HashSet<>();
            for (Item it : itemsSnapshot) {
                if (Logic.normalizeFolderPath(it.relPath)
                        .equalsIgnoreCase(
                            Logic.normalizeFolderPath(rel))) {
                    taken.add(it.name.toLowerCase(Locale.US));
                }
            }
            if (!taken.contains(name.toLowerCase(Locale.US))) {
                return name;
            }
            String[] parts = Logic.splitFileName(name);
            for (int i = 1; i < 1000; i++) {
                String cand = parts[0] + " (" + i + ")" + parts[1];
                if (!taken.contains(cand.toLowerCase(Locale.US))) {
                    return cand;
                }
            }
            return name;
        }

        private boolean copyOne(Item item, String destRel,
                String displayName) {
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.MediaColumns.DISPLAY_NAME,
                        displayName);
                    values.put(MediaStore.MediaColumns.MIME_TYPE,
                        mimeOf(item));
                    if (!destRel.isEmpty()) {
                        values.put(
                            MediaStore.MediaColumns.RELATIVE_PATH,
                            Logic.moveTargetRelPath(destRel));
                    }
                    values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                    Uri created = a.getContentResolver().insert(
                        collectionUri(item), values);
                    if (created == null) return false;
                    boolean ok = false;
                    try (InputStream in = a.getContentResolver()
                                .openInputStream(item.uri);
                         OutputStream out = a.getContentResolver()
                                .openOutputStream(created)) {
                        if (in != null && out != null) {
                            byte[] buf = new byte[65536];
                            int read;
                            while ((read = in.read(buf)) > 0) {
                                out.write(buf, 0, read);
                            }
                            ok = true;
                        }
                    }
                    if (!ok) {
                        try {
                            a.getContentResolver().delete(
                                created, null, null);
                        } catch (Exception ignored) {}
                        return false;
                    }
                    ContentValues done = new ContentValues();
                    done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                    a.getContentResolver().update(created, done,
                        null, null);
                    return true;
                }
                File dir = destRel.isEmpty()
                    ? Environment.getExternalStorageDirectory()
                    : new File(
                        Environment.getExternalStorageDirectory(),
                        destRel);
                if (!dir.exists() && !dir.mkdirs()) return false;
                File target = new File(dir, displayName);
                try (InputStream in = a.getContentResolver()
                            .openInputStream(item.uri);
                     OutputStream out =
                            new java.io.FileOutputStream(target)) {
                    if (in == null) return false;
                    byte[] buf = new byte[65536];
                    int read;
                    while ((read = in.read(buf)) > 0) {
                        out.write(buf, 0, read);
                    }
                }
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DATA,
                    target.getAbsolutePath());
                values.put(MediaStore.MediaColumns.DISPLAY_NAME,
                    displayName);
                values.put(MediaStore.MediaColumns.MIME_TYPE,
                    mimeOf(item));
                return a.getContentResolver().insert(
                    collectionUri(item), values) != null;
            } catch (Exception e) {
                return false;
            }
        }

        /** Direct MediaStore move (relative path + name).
         *  True only when the row really moved. */
        private boolean moveUpdate(Item item, String destRel,
                String displayName) {
            if (Build.VERSION.SDK_INT < 29) return false;
            try {
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                    Logic.moveTargetRelPath(destRel));
                values.put(MediaStore.MediaColumns.DISPLAY_NAME,
                    displayName);
                return a.getContentResolver().update(item.uri,
                    values, null, null) > 0;
            } catch (Exception e) {
                return false;
            }
        }

        /** Returns 1 moved, 2 copied-but-original-kept, 0 refused.
         *  Step 31: on Android 11+ a refused direct move is
         *  NOT copied yet; the caller asks system write
         *  consent and retries, so no duplicate is created. */
        private int moveOne(Item item, String destRel,
                String displayName) {
            if (moveUpdate(item, destRel, displayName)) {
                return 1;
            }
            if (Logic.needsMediaConsentFlow(
                    Build.VERSION.SDK_INT)) {
                return 0;
            }
            if (!copyOne(item, destRel, displayName)) return 0;
            return MediaRepository.tryDelete(a, item.uri)
                ? 1 : 2;
        }

        /** Lock/unlock every selection-bar action while a
         *  file operation runs (v1.14.31 race fix). */
        private void setSelectionBarLocked(boolean locked) {
            if (selBar == null) return;
            selBar.setAlpha(locked ? 0.55f : 1f);
            for (int i = 0; i < selBar.getChildCount(); i++) {
                View child = selBar.getChildAt(i);
                // Disabled views take no clicks; clickable
                // state itself is left exactly as built.
                child.setEnabled(!locked);
            }
        }

        private void runMoveCopy(boolean move, String destPath) {
            // v1.14.31 audit race: one file operation at a
            // time, on an immutable snapshot taken at start.
            if (fileOpRunning) {
                a.toast("Wait, the last file operation is "
                    + "still running.");
                return;
            }
            String destNorm = Logic.normalizeFolderPath(destPath);
            for (Folder f : selectedFolders.values()) {
                String fp = Logic.normalizeFolderPath(f.path);
                if (!fp.isEmpty() && (destNorm.equalsIgnoreCase(fp)
                        || destNorm.toLowerCase(Locale.US)
                            .startsWith(fp.toLowerCase(Locale.US)
                                + "/"))) {
                    a.toast("A folder cannot go inside itself.");
                    return;
                }
            }
            final List<Item> list = java.util.Collections
                .unmodifiableList(expandedSelectedItems());
            final List<Folder> foldersSnapshot =
                java.util.Collections.unmodifiableList(
                    new ArrayList<>(selectedFolders.values()));
            final List<Item> itemsSnapshot =
                java.util.Collections.unmodifiableList(
                    new ArrayList<>(items));
            final String destSnapshot = destPath;
            if (list.isEmpty()) {
                a.toast("Nothing to " + (move ? "move" : "copy")
                    + " in that folder.");
                return;
            }
            fileOpRunning = true;
            setSelectionBarLocked(true);
            a.toast(move ? "Moving..." : "Copying...");
            runFileWork(() -> {
                int done = 0, kept = 0, refused = 0;
                List<Item> consentItems = new ArrayList<>();
                List<String[]> consentTargets =
                    new ArrayList<>();
                for (Item item : list) {
                    String rel = targetRelFor(item,
                        destSnapshot, foldersSnapshot);
                    if (move && Logic.normalizeFolderPath(rel)
                            .equalsIgnoreCase(Logic
                                .normalizeFolderPath(item.relPath))) {
                        done++;
                        continue;
                    }
                    String name = uniqueDisplayName(item.name,
                        rel, itemsSnapshot);
                    if (move) {
                        int r = moveOne(item, rel, name);
                        if (r == 1) done++;
                        else if (r == 2) kept++;
                        else {
                            refused++;
                            if (Logic.needsMediaConsentFlow(
                                    Build.VERSION.SDK_INT)) {
                                consentItems.add(item);
                                consentTargets.add(
                                    new String[]{rel, name});
                            }
                        }
                    } else if (copyOne(item, rel, name)) {
                        done++;
                    } else {
                        refused++;
                    }
                }
                final int fDone0 = done, fKept = kept,
                    fRefused0 = refused, fTotal = list.size();
                main.post(() -> {
                    if (detached || a.isFinishing()
                            || a.isDestroyed()) {
                        fileOpRunning = false;
                        setSelectionBarLocked(false);
                        return;
                    }
                    if (move && !consentItems.isEmpty()) {
                        List<Uri> uris = new ArrayList<>();
                        for (Item item : consentItems) {
                            uris.add(item.uri);
                        }
                        withConsent(uris, false, grantedCount ->
                            runFileWork(() -> {
                                int more = 0;
                                for (int i = 0;
                                        i < consentItems.size();
                                        i++) {
                                    Item item =
                                        consentItems.get(i);
                                    String[] t =
                                        consentTargets.get(i);
                                    if (moveUpdate(item, t[0],
                                            t[1])) {
                                        more++;
                                    } else if (copyOne(item,
                                            t[0], t[1])
                                            && MediaRepository
                                                .tryDelete(a,
                                                    item.uri)) {
                                        more++;
                                    }
                                }
                                final int fDone = fDone0 + more;
                                final int fRefused =
                                    fRefused0 - more;
                                main.post(() ->
                                    finishMoveCopy(move, fDone,
                                        fKept, fRefused,
                                        fTotal));
                            }), () -> finishMoveCopy(move,
                                fDone0, fKept, fRefused0,
                                fTotal));
                        return;
                    }
                    finishMoveCopy(move, fDone0, fKept,
                        fRefused0, fTotal);
                });
            });
        }

        private void finishMoveCopy(boolean move, int fDone,
                int fKept, int fRefused, int fTotal) {
            fileOpRunning = false;
            setSelectionBarLocked(false);
            if (detached || a.isFinishing()
                    || a.isDestroyed()) return;
            finishSelectionAction();
            StringBuilder msg = new StringBuilder();
            if (fDone > 0) {
                msg.append(move ? "Moved " : "Copied ")
                    .append(fDone).append(" of ")
                    .append(fTotal).append(" files.");
            }
            if (fKept > 0) {
                if (msg.length() > 0) msg.append(' ');
                msg.append(fKept)
                    .append(" copied, original kept"
                        + " (Android refused delete).");
            }
            if (fRefused > 0) {
                if (msg.length() > 0) msg.append(' ');
                msg.append(fRefused)
                    .append(" refused by Android.");
            }
            a.toast(msg.length() == 0
                ? "Android refused that." : msg.toString());
            loadData();
        }

        /** Child folders of a destination path, real counts. */
        private List<Folder> destFolders(String destPath) {
            Map<String, Folder> map = new LinkedHashMap<>();
            String dest = Logic.normalizeFolderPath(destPath);
            for (Item item : items) {
                String child = Logic.childFolderName(
                    item.relPath, dest);
                if (child == null || child.isEmpty()) continue;
                String path = dest.isEmpty() ? child
                    : dest + "/" + child;
                Folder f = map.get(path.toLowerCase(Locale.US));
                if (f == null) {
                    f = new Folder();
                    f.name = child;
                    f.path = path;
                    f.key = path.toLowerCase(Locale.US);
                    map.put(f.key, f);
                }
                if (item.audio) f.audios++;
                else if (item.image) f.images++;
                else f.videos++;
                f.totalBytes += item.sizeBytes;
                f.latestMs = Math.max(f.latestMs, item.dateMs);
            }
            for (String created : createdFolderPaths) {
                String child = Logic.childFolderName(created, dest);
                if (child == null || child.isEmpty()) continue;
                String path = dest.isEmpty() ? child
                    : dest + "/" + child;
                if (!map.containsKey(path.toLowerCase(Locale.US))) {
                    Folder f = new Folder();
                    f.name = child;
                    f.path = path;
                    f.key = path.toLowerCase(Locale.US);
                    map.put(f.key, f);
                }
            }
            List<Folder> out = new ArrayList<>(map.values());
            out.sort(Comparator.comparing(
                (Folder f) -> f.name.toLowerCase(Locale.US)));
            return out;
        }

        /** Samsung Select folder sheet: folder list or grid,
         *  path strip, Create folder, Cancel / Move here. */
        private void showMoveCopySheet(boolean move) {
            if (fileOpRunning) {
                a.toast("Wait, the last file operation is "
                    + "still running.");
                return;
            }
            if (!hasSelection()) {
                a.toast("Select at least one file first.");
                return;
            }
            if (expandedSelectedItems().isEmpty()) {
                a.toast("Nothing to " + (move ? "move" : "copy")
                    + " in that folder.");
                return;
            }
            Dialog dialog = new Dialog(a);
            dialog.setCancelable(true);
            dialog.setCanceledOnTouchOutside(true);
            LinearLayout card = Ui.column(a);
            card.setBackground(Ui.sheetSurface(a, p));
            card.setPadding(Ui.dp(a, 16), Ui.dp(a, 2),
                Ui.dp(a, 16), Ui.dp(a, 14));
            FrameLayout handle = Ui.sheetHandle(a, p);
            card.addView(handle);
            LinearLayout head = Ui.row(a);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView title = Ui.text(a, "Select folder", 18,
                p.text, true);
            title.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            head.addView(title);
            final boolean[] grid = {false};
            TextView viewToggle = Ui.text(a, "Grid", 13,
                Ui.accentText(p), true);
            viewToggle.setPadding(Ui.dp(a, 12), Ui.dp(a, 8),
                Ui.dp(a, 4), Ui.dp(a, 8));
            viewToggle.setContentDescription("Switch folder view");
            Ui.ripple(viewToggle, p, 999);
            viewToggle.setClickable(true);
            head.addView(viewToggle);
            card.addView(head);
            card.addView(Ui.spacer(a, 10));
            // Path strip, home fixed, last part coloured.
            LinearLayout pill = Ui.row(a);
            pill.setGravity(Gravity.CENTER_VERTICAL);
            pill.setBackground(Ui.solid(a, p.chip, 999));
            pill.setPadding(Ui.dp(a, 14), 0, Ui.dp(a, 14), 0);
            pill.setLayoutParams(Ui.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 46)));
            pill.addView(Ui.icon(a, "home", 20, p.text));
            HorizontalScrollView pathScroll =
                new HorizontalScrollView(a);
            pathScroll.setHorizontalScrollBarEnabled(false);
            pathScroll.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            LinearLayout pathInner = Ui.row(a);
            pathInner.setGravity(Gravity.CENTER_VERTICAL);
            pathScroll.addView(pathInner);
            pill.addView(pathScroll);
            card.addView(pill);
            card.addView(Ui.spacer(a, 8));
            LinearLayout listColSheet = Ui.column(a);
            ScrollView sheetScroll = new ScrollView(a);
            sheetScroll.setVerticalScrollBarEnabled(false);
            sheetScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
            sheetScroll.addView(listColSheet);
            final int sheetH = Math.round(a.getResources()
                .getDisplayMetrics().heightPixels * 0.46f);
            final int sheetExpandedH = Math.round(a.getResources()
                .getDisplayMetrics().heightPixels * 0.75f);
            sheetScroll.setLayoutParams(Ui.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, sheetH));
            card.addView(sheetScroll);
            card.addView(Ui.spacer(a, 10));
            LinearLayout actions = Ui.row(a);
            actions.setGravity(Gravity.CENTER_VERTICAL);
            TextView create = Ui.text(a, "Create folder", 13.5f,
                Ui.accentText(p), true);
            create.setPadding(Ui.dp(a, 10), Ui.dp(a, 10),
                Ui.dp(a, 10), Ui.dp(a, 10));
            create.setContentDescription("Create folder here");
            Ui.ripple(create, p, 999);
            create.setClickable(true);
            actions.addView(create);
            View fill = new View(a);
            fill.setLayoutParams(new LinearLayout.LayoutParams(
                0, 1, 1f));
            actions.addView(fill);
            actions.addView(Ui.tonalButton(a, p, "Cancel",
                v -> dialog.dismiss()));
            actions.addView(Ui.hSpacer(a, 10));
            final String[] dest = {""};
            actions.addView(Ui.primaryButton(a,
                move ? "Move here" : "Copy here", v -> {
                    dialog.dismiss();
                    runMoveCopy(move, dest[0]);
                }));
            card.addView(actions);

            Runnable[] render = new Runnable[1];
            render[0] = () -> {
                pathInner.removeAllViews();
                java.util.List<String> labels = new ArrayList<>();
                java.util.List<String> targets = new ArrayList<>();
                labels.add("Internal storage");
                targets.add("");
                StringBuilder acc = new StringBuilder();
                for (String seg : Logic.folderSegments(dest[0])) {
                    if (acc.length() > 0) acc.append('/');
                    acc.append(seg);
                    labels.add(seg);
                    targets.add(acc.toString());
                }
                for (int i = 0; i < labels.size(); i++) {
                    final String target = targets.get(i);
                    boolean last = i == labels.size() - 1;
                    pathInner.addView(Ui.text(a, "  >  ", 13,
                        p.muted, false));
                    TextView t = Ui.text(a, labels.get(i), 14.5f,
                        last ? Ui.accentText(p) : p.text, last);
                    t.setSingleLine(true);
                    t.setPadding(Ui.dp(a, 2), Ui.dp(a, 10),
                        Ui.dp(a, 2), Ui.dp(a, 10));
                    Ui.ripple(t, p, 999);
                    t.setClickable(true);
                    t.setOnClickListener(v -> {
                        a.hapticTick(v);
                        dest[0] = target;
                        render[0].run();
                    });
                    pathInner.addView(t);
                }
                pathScroll.post(() ->
                    pathScroll.fullScroll(View.FOCUS_RIGHT));
                listColSheet.removeAllViews();
                List<Folder> folders = destFolders(dest[0]);
                if (folders.isEmpty()) {
                    TextView empty = Ui.text(a,
                        "No folders here. Create one, or use "
                            + (move ? "Move here" : "Copy here")
                            + " for this place.",
                        13.5f, p.muted, false);
                    empty.setPadding(Ui.dp(a, 6), Ui.dp(a, 16),
                        Ui.dp(a, 6), Ui.dp(a, 16));
                    listColSheet.addView(empty);
                } else if (!grid[0]) {
                    for (Folder f : folders) {
                        LinearLayout row = Ui.row(a);
                        row.setGravity(Gravity.CENTER_VERTICAL);
                        row.setPadding(Ui.dp(a, 8), Ui.dp(a, 10),
                            Ui.dp(a, 8), Ui.dp(a, 10));
                        row.addView(Ui.icon(a, "folderYellow",
                            42, 0xFFFFC61A));
                        row.addView(Ui.hSpacer(a, 14));
                        LinearLayout texts = Ui.column(a);
                        texts.setLayoutParams(
                            new LinearLayout.LayoutParams(0,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                1f));
                        TextView name = Ui.text(a, f.name, 15.5f,
                            p.text, false);
                        name.setSingleLine(true);
                        name.setEllipsize(TextUtils.TruncateAt.END);
                        texts.addView(name);
                        TextView sub = Ui.text(a, f.count()
                                + (f.count() == 1
                                    ? " item" : " items"),
                            12.5f, p.muted, false);
                        sub.setPadding(0, Ui.dp(a, 3), 0, 0);
                        texts.addView(sub);
                        row.addView(texts);
                        row.addView(Ui.icon(a, "chevron", 20,
                            p.muted));
                        Ui.ripple(row, p, 14);
                        Ui.pressable(row);
                        row.setClickable(true);
                        row.setOnClickListener(v -> {
                            a.hapticTick(v);
                            dest[0] = f.path;
                            render[0].run();
                        });
                        listColSheet.addView(row);
                    }
                } else {
                    LinearLayout gridRowSheet = null;
                    int inRow = 0;
                    for (Folder f : folders) {
                        if (gridRowSheet == null || inRow >= 3) {
                            gridRowSheet = Ui.row(a);
                            listColSheet.addView(gridRowSheet);
                            inRow = 0;
                        }
                        LinearLayout cell = Ui.column(a);
                        cell.setGravity(Gravity.CENTER_HORIZONTAL);
                        cell.setPadding(Ui.dp(a, 6), Ui.dp(a, 12),
                            Ui.dp(a, 6), Ui.dp(a, 12));
                        cell.setLayoutParams(
                            new LinearLayout.LayoutParams(0,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                1f));
                        cell.addView(Ui.icon(a, "folderYellow",
                            48, 0xFFFFC61A));
                        TextView name = Ui.text(a, f.name, 13,
                            p.text, false);
                        name.setSingleLine(true);
                        name.setEllipsize(TextUtils.TruncateAt.END);
                        name.setGravity(Gravity.CENTER);
                        name.setPadding(0, Ui.dp(a, 6), 0, 0);
                        cell.addView(name);
                        Ui.ripple(cell, p, 14);
                        Ui.pressable(cell);
                        cell.setClickable(true);
                        cell.setOnClickListener(v -> {
                            a.hapticTick(v);
                            dest[0] = f.path;
                            render[0].run();
                        });
                        gridRowSheet.addView(cell);
                        inRow++;
                    }
                    while (gridRowSheet != null && inRow < 3) {
                        View pad = new View(a);
                        pad.setLayoutParams(
                            new LinearLayout.LayoutParams(0, 1, 1f));
                        gridRowSheet.addView(pad);
                        inRow++;
                    }
                }
                sheetScroll.scrollTo(0, 0);
            };
            viewToggle.setOnClickListener(v -> {
                a.hapticTick(v);
                grid[0] = !grid[0];
                viewToggle.setText(grid[0] ? "List" : "Grid");
                render[0].run();
            });
            create.setOnClickListener(v -> {
                a.hapticTick(v);
                showNameDialog("Create folder", "New folder", "",
                    name -> {
                        String path = dest[0].isEmpty() ? name
                            : dest[0] + "/" + name;
                        boolean made = false;
                        try {
                            File dir = new File(Environment
                                .getExternalStorageDirectory(), path);
                            made = dir.exists() || dir.mkdirs();
                        } catch (Exception ignored) {}
                        if (made) {
                            createdFolderPaths.add(path);
                            dest[0] = path;
                            render[0].run();
                            a.toast("Folder created.");
                        } else {
                            a.toast("Android did not allow "
                                + "creating a folder here.");
                        }
                    });
            });
            render[0].run();
            dialog.setContentView(card);
            Window window = dialog.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));
                int widthPx = a.getResources().getDisplayMetrics()
                    .widthPixels - Ui.dp(a, 24);
                window.setLayout(widthPx,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
                android.view.WindowManager.LayoutParams attrs =
                    window.getAttributes();
                attrs.gravity = Gravity.BOTTOM;
                attrs.y = Ui.dp(a, 12) + a.systemBottomInsetPx;
                attrs.windowAnimations = 0;
                window.setAttributes(attrs);
            }
            Ui.attachSheetDrag(dialog, card, sheetScroll,
                sheetH, sheetExpandedH, handle, title);
            dialog.show();
            Ui.riseIn(a, card, a.motionEnabled());
        }

        /** Small name dialog shared by Create folder / Rename. */
        private void showNameDialog(String title, String initial,
                String suffix,
                java.util.function.Consumer<String> onSave) {
            Dialog dialog = new Dialog(a);
            dialog.setCancelable(true);
            dialog.setCanceledOnTouchOutside(true);
            LinearLayout card = Ui.column(a);
            card.setBackground(Ui.sheetSurface(a, p));
            card.setPadding(Ui.dp(a, 20), Ui.dp(a, 18),
                Ui.dp(a, 20), Ui.dp(a, 14));
            card.addView(Ui.text(a, title, 18, p.text, true));
            card.addView(Ui.spacer(a, 12));
            LinearLayout fieldRow = Ui.row(a);
            fieldRow.setGravity(Gravity.CENTER_VERTICAL);
            fieldRow.setBackground(Ui.solid(a, p.chip, 14));
            fieldRow.setPadding(Ui.dp(a, 14), 0, Ui.dp(a, 14), 0);
            EditText input = new EditText(a);
            input.setText(initial);
            input.setSelection(input.getText().length());
            input.setSingleLine(true);
            input.setTextColor(p.text);
            input.setHintTextColor(p.muted);
            input.setTextSize(15);
            input.setBackground(null);
            input.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(a, 50), 1f));
            fieldRow.addView(input);
            if (suffix != null && !suffix.isEmpty()) {
                fieldRow.addView(Ui.text(a, suffix, 14, p.muted,
                    false));
            }
            card.addView(fieldRow);
            card.addView(Ui.spacer(a, 14));
            LinearLayout actions = Ui.row(a);
            actions.setGravity(Gravity.END);
            actions.addView(Ui.tonalButton(a, p, "Cancel",
                v -> dialog.dismiss()));
            actions.addView(Ui.hSpacer(a, 10));
            actions.addView(Ui.primaryButton(a, "Save", v -> {
                String name = input.getText() == null ? ""
                    : input.getText().toString().trim();
                if (!Logic.validRenameBase(name)) {
                    a.toast("Write a valid name first.");
                    return;
                }
                dialog.dismiss();
                onSave.accept(name);
            }));
            card.addView(actions);
            dialog.setContentView(card);
            Window window = dialog.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));
                int widthPx = a.getResources().getDisplayMetrics()
                    .widthPixels - Ui.dp(a, 40);
                window.setLayout(widthPx,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
                android.view.WindowManager.LayoutParams attrs =
                    window.getAttributes();
                attrs.gravity = Gravity.CENTER;
                attrs.windowAnimations = 0;
                window.setAttributes(attrs);
            }
            dialog.show();
            input.requestFocus();
        }

        /** Real rename: one file, or one folder's media path. */
        private boolean renameUpdate(Uri uri,
                ContentValues values) {
            try {
                return a.getContentResolver().update(uri,
                    values, null, null) > 0;
            } catch (Exception e) {
                return false;
            }
        }

        private void showRename() {
            if (selectionCount() != 1) {
                a.toast("Select one file or folder to rename.");
                return;
            }
            if (!selectedFolders.isEmpty()) {
                Folder folder = selectedFolders.values()
                    .iterator().next();
                showNameDialog("Rename folder", folder.name, "",
                    name -> {
                        if (name.equals(folder.name)) return;
                        String parent = Logic.normalizeFolderPath(
                            folder.path);
                        int cut = parent.lastIndexOf('/');
                        String wantedPath = (cut < 0 ? name
                            : parent.substring(0, cut + 1) + name);
                        for (Item other : items) {
                            String rel = Logic.normalizeFolderPath(
                                other.relPath);
                            if (rel.equalsIgnoreCase(wantedPath)
                                    || rel.toLowerCase(Locale.US)
                                        .startsWith(wantedPath
                                            .toLowerCase(Locale.US)
                                            + "/")) {
                                a.toast("That name is already "
                                    + "used here.");
                                return;
                            }
                        }
                        List<Item> inside = folderItems(folder);
                        String oldPath = Logic.normalizeFolderPath(
                            folder.path);
                        java.util.List<String> segs =
                            Logic.folderSegments(oldPath);
                        if (!segs.isEmpty()) {
                            segs.set(segs.size() - 1, name);
                        }
                        String newPath = segs.isEmpty() ? name
                            : String.join("/", segs);
                        a.toast("Renaming...");
                        runFileWork(() -> {
                            int done = 0;
                            List<Item> refused =
                                new ArrayList<>();
                            List<ContentValues> refusedValues =
                                new ArrayList<>();
                            for (Item item : inside) {
                                String rel = Logic
                                    .normalizeFolderPath(item.relPath);
                                String next = rel.equalsIgnoreCase(
                                        oldPath) ? newPath
                                    : newPath + rel.substring(
                                        oldPath.length());
                                ContentValues values =
                                    new ContentValues();
                                values.put(MediaStore.MediaColumns
                                        .RELATIVE_PATH,
                                    Logic.moveTargetRelPath(next));
                                if (renameUpdate(item.uri,
                                        values)) {
                                    done++;
                                } else {
                                    refused.add(item);
                                    refusedValues.add(values);
                                }
                            }
                            final int fDone0 = done;
                            main.post(() -> {
                                if (detached) return;
                                if (refused.isEmpty()) {
                                    a.toast("Renamed.");
                                    finishSelectionActionAndLoad();
                                    return;
                                }
                                List<Uri> uris =
                                    new ArrayList<>();
                                for (Item item : refused) {
                                    uris.add(item.uri);
                                }
                                withConsent(uris, false, grantedCount ->
                                    runFileWork(() -> {
                                        int more = 0;
                                        for (int i = 0; i
                                                < refused.size();
                                                i++) {
                                            if (renameUpdate(
                                                    refused.get(i)
                                                        .uri,
                                                    refusedValues
                                                        .get(i))) {
                                                more++;
                                            }
                                        }
                                        final int fDone =
                                            fDone0 + more;
                                        final int fRefused =
                                            refused.size()
                                                - more;
                                        main.post(() -> {
                                            if (detached) {
                                                return;
                                            }
                                            a.toast(fRefused == 0
                                                ? "Renamed."
                                                : "Renamed "
                                                    + fDone
                                                    + " files, Android refused "
                                                    + fRefused
                                                    + ".");
                                            finishSelectionActionAndLoad();
                                        });
                                    }), () -> {
                                        a.toast("Renamed "
                                            + fDone0
                                            + " files, Android refused "
                                            + refused.size()
                                            + ".");
                                        finishSelectionActionAndLoad();
                                    });
                            });
                        });
                    });
                return;
            }
            Item item = selected.values().iterator().next();
            String[] parts = Logic.splitFileName(item.name);
            showNameDialog("Rename", parts[0], parts[1], name -> {
                String next = name + parts[1];
                if (next.equals(item.name)) return;
                for (Item other : items) {
                    if (!other.key().equals(item.key())
                            && Logic.normalizeFolderPath(
                                    other.relPath)
                                .equalsIgnoreCase(Logic
                                    .normalizeFolderPath(
                                        item.relPath))
                            && other.name.equalsIgnoreCase(next)) {
                        a.toast("That name is already used here.");
                        return;
                    }
                }
                ContentValues values = new ContentValues();
                values.put(
                    MediaStore.MediaColumns.DISPLAY_NAME, next);
                runFileWork(() -> {
                    boolean ok = renameUpdate(item.uri, values);
                    main.post(() -> {
                        if (detached) return;
                        if (ok) {
                            a.toast("Renamed.");
                            finishSelectionActionAndLoad();
                            return;
                        }
                        List<Uri> uris = new ArrayList<>();
                        uris.add(item.uri);
                        withConsent(uris, false, grantedCount ->
                            runFileWork(() -> {
                                boolean retry = renameUpdate(
                                    item.uri, values);
                                main.post(() -> {
                                    if (detached) return;
                                    a.toast(retry
                                        ? "Renamed."
                                        : "Android refused that rename.");
                                    finishSelectionActionAndLoad();
                                });
                            }), () -> {
                                a.toast(
                                    "Android refused that rename.");
                                finishSelectionActionAndLoad();
                            });
                    });
                });
            });
        }

        /**
         * Compress from Files: many videos go to the real
         * Batch setup, one video to Quick Compress setup,
         * audio to Compress Audio (many audio files batch
         * there, Step 16), images to the Image screen
         * batch (Step 24). Mixed selections use the
         * first file and say so.
         */
        private void compressSelected() {
            if (!hasSelection()) {
                a.toast("Select at least one file first.");
                return;
            }
            List<Item> list = expandedSelectedItems();
            if (list.isEmpty()) {
                a.toast("Nothing to compress in that folder.");
                return;
            }
            int videos = 0, audios = 0, images = 0;
            for (Item item : list) {
                if (item.audio) audios++;
                else if (item.image) images++;
                else videos++;
            }
            String route = Logic.filesCompressRoute(videos,
                audios, images);
            Item first = list.get(0);
            boolean firstOnly = list.size() > 1
                && !"batchVideo".equals(route)
                && !"batchAudioCompress".equals(route)
                && !"image".equals(route);
            String note = firstOnly
                ? "Mixed types: compressing the first file only."
                : null;
            if ("image".equals(route)) {
                // Step 24: many images batch in the Image
                // screen, every selected file seeded.
                finishSelectionAction();
                java.util.List<Uri> seeded =
                    new ArrayList<>();
                for (Item item : list) seeded.add(item.uri);
                ImageScreen.show(a, seeded,
                    Logic.IMAGE_COMPRESS);
                return;
            }
            if ("mixedFirst".equals(route) && first.image) {
                finishSelectionAction();
                a.compressImage(first.uri,
                    () -> a.showMain("Files"));
                if (note != null) {
                    main.postDelayed(() -> a.toast(note), 1400);
                }
                return;
            }
            List<Item> probe = "batchVideo".equals(route)
                    || "batchAudioCompress".equals(route)
                ? list : java.util.Collections.singletonList(first);
            a.toast("Opening compress...");
            Runnable work = () -> {
                List<Store.VideoInfo> infos = new ArrayList<>();
                for (Item item : probe) {
                    Store.VideoInfo info =
                        Store.videoInfo(a, item.uri);
                    if (info != null && info.durationMs > 0) {
                        infos.add(info);
                    }
                }
                main.post(() -> {
                    if (detached || a.isFinishing()
                            || a.isDestroyed()) return;
                    if (infos.isEmpty()) {
                        a.toast("Could not read that file. "
                            + "Try another file.");
                        return;
                    }
                    if (first.audio
                            && infos.get(0).audioCodec == null) {
                        a.toast("That file has no audio track.");
                        return;
                    }
                    finishSelectionAction();
                    if ("batchVideo".equals(route)
                            && infos.size() > 1) {
                        if (infos.size() < probe.size()) {
                            a.toast((probe.size() - infos.size())
                                + " file(s) could not be read.");
                        }
                        Screens.batch(a, infos);
                    } else if ("batchAudioCompress"
                            .equals(route)) {
                        if (infos.size() < probe.size()) {
                            a.toast((probe.size()
                                - infos.size())
                                + " file(s) could not be read.");
                        }
                        java.util.List<Uri> uris =
                            new ArrayList<>();
                        for (Store.VideoInfo info : infos) {
                            uris.add(info.uri);
                        }
                        AudioCompressScreen.show(a, uris);
                    } else if (first.audio) {
                        Screens.audioTool(a, infos.get(0),
                            "Compress Audio");
                        if (note != null) a.toast(note);
                    } else {
                        if (probe.size() > infos.size()) {
                            a.toast((probe.size() - infos.size())
                                + " file(s) could not be read.");
                        }
                        Screens.setup(a, infos.get(0), "Quick");
                        if (note != null) a.toast(note);
                    }
                });
            };
            try {
                a.thumbExecutor.execute(work);
            } catch (Exception e) {
                new Thread(work).start();
            }
        }

        /** In-place repaint only: same views, new text/background. */
        private void paintSelectionBar() {
            // Keep return-restore slots in sync with every
            // selection change, so deselect-all can never
            // resurrect on a live reload (critic P0).
            if (browse && loadedOnce) {
                browseSelectedKeys.clear();
                browseSelectedKeys.addAll(selected.keySet());
                browseSelectedFolderKeys.clear();
                browseSelectedFolderKeys.addAll(
                    selectedFolders.keySet());
            }
            int n = selectionCount();
            if (selBar != null) {
                // Next pill only when selected; browse toolbar
                // likewise appears only with a selection.
                boolean wasGone =
                    selBar.getVisibility() == View.GONE;
                selBar.setVisibility(n == 0
                    ? View.GONE : View.VISIBLE);
                a.setSelectionMode(n > 0 || selectMode);
                if (n == 0) {
                    selBar.setTranslationY(0f);
                    a.showDock();
                } else {
                    // Fresh selection: bar replaces dock with a
                    // soft rise; count updates never jump.
                    a.showDock();
                    // v1.14.42: selection bar appears at
                    // rest, no rise over the list.
                    selBar.animate().cancel();
                    selBar.setAlpha(1f);
                    selBar.setTranslationY(0f);
                }
            }
            long total = 0;
            for (Item item : expandedSelectedItems()) {
                total += item.sizeBytes;
            }
            if (browse && selHeader != null) {
                selHeader.setVisibility(n > 0 || selectMode
                    ? View.VISIBLE : View.GONE);
                paintChrome();
                selHeaderText.setText(n + " selected");
                if (selHeaderSize != null) {
                    selHeaderSize.setText(n == 0 ? ""
                        : Logic.formatBytes(total));
                }
                // v1.14.42: count text never scales; a
                // scaling count painted double numbers.
                selHeaderText.animate().cancel();
                selHeaderText.setScaleX(1f);
                selHeaderText.setScaleY(1f);
                lastCountShown = n;
                paintCircle(allCircle, allVisibleSelected());
                paintSectionCircles();
                paintFolderCircles();
            }
            if (browse) return;
            // Picker only below: in browse these views are
            // GONE (header carries count/size), updating them
            // was invisible work on every paint (v1.14.31).
            selText.setText(n == 1 ? "1 selected" : n + " selected");
            selTotal.setText(n == 0
                ? (multi ? "Long-press to select more" : "Tap a file to select")
                : Logic.formatBytes(total) + " total");
            clearBtn.setAlpha(n == 0 ? 0.45f : 1f);
            if (n == 0) {
                GradientDrawable d = new GradientDrawable();
                d.setColor(p.dark ? 0xFF2A3050 : 0xFFEEF0F6);
                d.setCornerRadius(Ui.dp(a, 999));
                d.setStroke(Math.max(1, Ui.dp(a, 1)), p.cardBorder);
                Ui.setBackgroundKeepPadding(nextBtn, d);
                nextBtn.setTextColor(p.muted);
            } else {
                // Refined Next pill (v1.14.10): ink in light,
                // white in dark, no huge orange blob.
                Ui.setBackgroundKeepPadding(nextBtn,
                    Ui.solid(a, p.dark ? Color.WHITE : Ui.INK, 999));
                nextBtn.setTextColor(p.dark ? Ui.INK : Color.WHITE);
                Ui.ripple(nextBtn, p, 999);
            }
        }

        // ------------------------------------------------- permission

        private boolean granted(String perm) {
            return a.checkSelfPermission(perm)
                == PackageManager.PERMISSION_GRANTED;
        }

        private boolean canVideo() {
            if (Build.VERSION.SDK_INT >= 34
                    && granted("android.permission"
                        + ".READ_MEDIA_VISUAL_USER_SELECTED")) {
                return true;
            }
            return Build.VERSION.SDK_INT >= 33
                ? granted("android.permission.READ_MEDIA_VIDEO")
                : granted("android.permission.READ_EXTERNAL_STORAGE");
        }

        private boolean canImage() {
            if (Build.VERSION.SDK_INT >= 34
                    && granted("android.permission"
                        + ".READ_MEDIA_VISUAL_USER_SELECTED")) {
                return true;
            }
            return Build.VERSION.SDK_INT >= 33
                ? granted("android.permission.READ_MEDIA_IMAGES")
                : granted("android.permission.READ_EXTERNAL_STORAGE");
        }
        private boolean canAudio() {
            return Build.VERSION.SDK_INT >= 33
                ? granted("android.permission.READ_MEDIA_AUDIO")
                : granted("android.permission.READ_EXTERNAL_STORAGE");
        }

        private boolean fullVideo() {
            return Build.VERSION.SDK_INT >= 33
                ? granted("android.permission.READ_MEDIA_VIDEO")
                : granted("android.permission.READ_EXTERNAL_STORAGE");
        }
        private boolean fullImage() {
            return Build.VERSION.SDK_INT >= 33
                ? granted("android.permission.READ_MEDIA_IMAGES")
                : granted("android.permission.READ_EXTERNAL_STORAGE");
        }
        private boolean visualSelected() {
            return Build.VERSION.SDK_INT >= 34 && granted(
                "android.permission.READ_MEDIA_VISUAL_USER_SELECTED");
        }
        /** Partial access is real access, never a false prompt. */
        private boolean limitedVisual() {
            return visualSelected() && (!fullVideo() || !fullImage());
        }
        private String permissionSignature() {
            return fullVideo() + "|" + fullImage() + "|"
                + canAudio() + "|" + visualSelected();
        }
        void refreshIfPermissionChanged() {
            if (root == null || !root.isAttachedToWindow()) return;
            String now = permissionSignature();
            if (!now.equals(lastPermSignature)) {
                lastPermSignature = now;
                loadData();
            }
        }
        private static void addMissing(List<String> out, String perm) {
            if (!out.contains(perm)) out.add(perm);
        }

        private List<String> missingPermissions() {
            List<String> out = new ArrayList<>();
            if (Build.VERSION.SDK_INT >= 33) {
                // Full OR selected access satisfies a visual type.
                // Only neither state may prompt, so Allow all in
                // Settings can never produce a false storage ask.
                if ((kind == KIND_VIDEO || browse) && !canVideo()) {
                    addMissing(out,
                        "android.permission.READ_MEDIA_VIDEO");
                    if (Build.VERSION.SDK_INT >= 34) addMissing(out,
                        "android.permission"
                            + ".READ_MEDIA_VISUAL_USER_SELECTED");
                }
                if ((kind == KIND_IMAGE || browse) && !canImage()) {
                    addMissing(out,
                        "android.permission.READ_MEDIA_IMAGES");
                    if (Build.VERSION.SDK_INT >= 34) addMissing(out,
                        "android.permission"
                            + ".READ_MEDIA_VISUAL_USER_SELECTED");
                }
                if ((kind == KIND_AUDIO || browse) && !canAudio()) {
                    addMissing(out,
                        "android.permission.READ_MEDIA_AUDIO");
                }
            } else if (!granted(
                    "android.permission.READ_EXTERNAL_STORAGE")) {
                addMissing(out,
                    "android.permission.READ_EXTERNAL_STORAGE");
            }
            return out;
        }

        private void requestPermissions() {
            requestPermissions(false);
        }

        private void requestPermissions(boolean upgradeLimited) {
            List<String> visual = new ArrayList<>();
            List<String> audio = new ArrayList<>();
            if (upgradeLimited && Build.VERSION.SDK_INT >= 34) {
                // Allow all / select more must request BOTH visual
                // types with VISUAL_USER_SELECTED together (official
                // Android 14+ flow). Requesting video alone could
                // drop selected-image access and make Images ask
                // again after the user had allowed everything.
                visual.add("android.permission.READ_MEDIA_IMAGES");
                visual.add("android.permission.READ_MEDIA_VIDEO");
                visual.add("android.permission"
                    + ".READ_MEDIA_VISUAL_USER_SELECTED");
            } else {
                for (String perm : missingPermissions()) {
                    if (perm.endsWith("READ_MEDIA_AUDIO")) {
                        audio.add(perm);
                    } else visual.add(perm);
                }
            }
            if (upgradeLimited && Build.VERSION.SDK_INT >= 33
                    && Build.VERSION.SDK_INT < 34) {
                if (!fullImage()) visual.add(
                    "android.permission.READ_MEDIA_IMAGES");
                if (!fullVideo()) visual.add(
                    "android.permission.READ_MEDIA_VIDEO");
            }
            if ((kind == KIND_AUDIO || browse) && !canAudio()
                    && !audio.contains(
                        "android.permission.READ_MEDIA_AUDIO")) {
                audio.add("android.permission.READ_MEDIA_AUDIO");
            }
            if (visual.isEmpty() && audio.isEmpty()) {
                loadData();
                return;
            }
            askedPermission = true;
            if (a.prefs != null) a.prefs.mediaAsked(true);
            // Visual first, audio second: mixing audio into the
            // selected-photos request is not the documented flow.
            requestBatch(visual, () -> requestBatch(audio,
                this::loadData));
        }
        private void requestBatch(List<String> perms, Runnable next) {
            if (perms == null || perms.isEmpty()) {
                next.run();
                return;
            }
            a.scanPermissionCallback = () -> {
                lastPermSignature = permissionSignature();
                if (root.isAttachedToWindow()) next.run();
            };
            try {
                a.requestPermissions(perms.toArray(new String[0]),
                    MainActivity.REQ_SCAN_PERMISSION);
            } catch (Exception e) {
                next.run();
            }
        }

        private boolean permanentlyDenied() {
            if (!askedPermission) return false;
            for (String perm : missingPermissions()) {
                if (a.shouldShowRequestPermissionRationale(perm)) {
                    return false;
                }
            }
            return !missingPermissions().isEmpty();
        }

        private void openAppSettings() {
            try {
                Intent intent = new Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", a.getPackageName(), null));
                a.startActivity(intent);
            } catch (Exception e) {
                a.toast("Open Settings and allow media access.");
            }
        }

        /**
         * Denied / empty-library fallback through the system picker,
         * reusing MainActivity's activity-result routing so the
         * persistable grant and pickerOpen guard stay consistent.
         */
        private void openSystemPicker() {
            if (browse) {
                a.toast("Allow media access to browse Files here.");
                return;
            }
            String mime = kind == KIND_VIDEO ? "video/*"
                : kind == KIND_AUDIO ? "audio/*"
                : kind == KIND_IMAGE ? "image/*" : "*/*";
            String title = kind == KIND_VIDEO ? "Select video"
                : kind == KIND_AUDIO ? "Select audio"
                : kind == KIND_IMAGE ? "Select image"
                : "Select files";
            a.systemPick(mime, multi, title,
                uri -> {
                    List<Uri> out = new ArrayList<>();
                    out.add(uri);
                    cb.onPicked(out);
                },
                uris -> cb.onPicked(new ArrayList<>(uris)));
        }

        // ------------------------------------------------------- data

        private void loadData() {
            // Coalesce: sustained media changes queue at
            // most one extra scan, never a storm.
            if (loadRunning) {
                loadQueued = true;
                return;
            }
            loadRunning = true;
            final int gen = ++loadGen;
            loading = true;
            if (!loadedOnce && !(browse && homeMode)) {
                showState("folder", "Loading your media",
                    "Reading the library on this phone.", null, null);
            }
            Runnable work = () -> {
                // Step 31: MediaRepository pages through the
                // whole library, no per-type cap. Metadata
                // only, so 10,000 files stay light; rows
                // render in chunks and thumbnails load in
                // the background.
                List<Item> found = new ArrayList<>();
                java.util.function.Consumer<MediaRepository.Row>
                    sink = row -> {
                        Item item = new Item();
                        item.uri = row.uri;
                        item.id = row.id;
                        item.name = row.name;
                        item.sizeBytes = row.sizeBytes;
                        item.durationMs = row.durationMs;
                        item.dateMs = row.dateMs;
                        item.bucket = row.bucket;
                        item.relPath = row.relPath;
                        item.audio = row.audio;
                        item.image = row.image;
                        item.width = row.width;
                        item.height = row.height;
                        found.add(item);
                    };
                if ((kind == KIND_VIDEO || browse) && canVideo()) {
                    MediaRepository.loadKind(a,
                        MediaRepository.KIND_VIDEO, sink);
                }
                if ((kind == KIND_AUDIO || browse) && canAudio()) {
                    MediaRepository.loadKind(a,
                        MediaRepository.KIND_AUDIO, sink);
                }
                if ((kind == KIND_IMAGE || browse) && canImage()) {
                    MediaRepository.loadKind(a,
                        MediaRepository.KIND_IMAGE, sink);
                }
                main.post(() -> {
                    loadRunning = false;
                    if (loadQueued) {
                        loadQueued = false;
                        loadData();
                        return;
                    }
                    if (gen != loadGen || detached
                            || root == null
                            || !root.isAttachedToWindow()
                            || a.isFinishing()
                            || a.isDestroyed()) {
                        return;
                    }
                    loading = false;
                    loadedOnce = true;
                    items.clear();
                    items.addAll(found);
                    pruneSelectionToLibrary();
                    restoreBrowseSelection();
                    lastPermSignature = permissionSignature();
                    boolean limited = "limited".equals(
                        Logic.mediaAccessState(
                            Build.VERSION.SDK_INT, fullVideo(),
                            fullImage(), visualSelected()));
                    // Kind-aware: never in the audio
                    // picker, never when this picker's own
                    // type already has full access.
                    boolean relevant = browse
                        || (kind == KIND_VIDEO && !fullVideo())
                        || (kind == KIND_IMAGE && !fullImage());
                    limitedRow.setVisibility(
                        limited && relevant
                            ? View.VISIBLE : View.GONE);
                    renderList(false);
                });
            };
            try {
                a.scanExecutor.execute(work);
            } catch (Exception e) {
                new Thread(work).start();
            }
        }

        /** Critic fix: externally deleted/renamed files
         *  must not stay selected as ghosts; refresh the
         *  selected objects from the new library. */
        private void pruneSelectionToLibrary() {
            if (!selected.isEmpty()) {
                java.util.Map<String, Item> fresh =
                    new java.util.HashMap<>();
                for (Item item : items) {
                    fresh.put(item.key(), item);
                }
                java.util.Iterator<java.util.Map.Entry<
                    String, Item>> it =
                    selected.entrySet().iterator();
                while (it.hasNext()) {
                    java.util.Map.Entry<String, Item> e =
                        it.next();
                    Item now = fresh.get(e.getKey());
                    if (now == null) it.remove();
                    else e.setValue(now);
                }
            }
            if (!selectedFolders.isEmpty()) {
                java.util.Set<String> alive =
                    new java.util.HashSet<>();
                for (Folder f : folders()) alive.add(f.key);
                selectedFolders.keySet().retainAll(alive);
            }
            if (browse && !hasSelection()) {
                selectMode = false;
            }
        }

        /** Step 31: picks survive leaving Files. Only files
         *  still in the library come back selected. */
        private void restoreBrowseSelection() {
            if (!browse || browseSelectedKeys.isEmpty()
                    && browseSelectedFolderKeys.isEmpty()) {
                return;
            }
            if (!selected.isEmpty()
                    || !selectedFolders.isEmpty()) {
                return;
            }
            for (Item item : items) {
                if (browseSelectedKeys.contains(item.key())) {
                    selected.put(item.key(), item);
                }
            }
            if (!browseSelectedFolderKeys.isEmpty()) {
                for (Folder f : folders()) {
                    if (browseSelectedFolderKeys
                            .contains(f.key)) {
                        selectedFolders.put(f.key, f);
                    }
                }
            }
            if (hasSelection()) selectMode = true;
        }


        // ----------------------------------------------------- render

        private Comparator<Item> itemComparator() {
            Comparator<Item> byName = Comparator.comparing(
                (Item i) -> i.lowerName());
            Comparator<Item> base;
            switch (sort) {
                case 1:
                    base = Comparator.comparingLong(
                        (Item i) -> i.sizeBytes).reversed()
                        .thenComparing(byName);
                    break;
                case 2:
                    base = Comparator.comparingLong(
                        (Item i) -> i.durationMs).reversed()
                        .thenComparing(byName);
                    break;
                case 3:
                    base = byName;
                    break;
                case 4:
                    // Type: Audio, Images, Videos, then name.
                    base = Comparator.comparingInt(
                        (Item i) -> i.audio ? 0 : i.image ? 1 : 2)
                        .thenComparing(byName);
                    break;
                default:
                    base = Comparator.comparingLong(
                        (Item i) -> i.dateMs).reversed()
                        .thenComparing(byName);
                    break;
            }
            return browse && sortReverse ? base.reversed() : base;
        }

        private boolean passesBrowseFilters(Item item,
                java.util.Set<String> favouriteKeys) {
            if (!browse) return true;
            if (downloadsOnly && !Logic.isDownloadPath(
                    item.bucket, item.relPath)) return false;
            if (essentialsOnly && tab != TAB_FOLDERS
                    && !Logic.isEssentialFolder(item.bucket,
                        item.relPath)) return false;
            if (favouritesOnly && (favouriteKeys == null
                    || !favouriteKeys.contains(item.key()))) {
                return false;
            }
            if (typeFilter == 1 && (item.audio || item.image)) {
                return false;
            }
            if (typeFilter == 2 && !item.audio) return false;
            if (typeFilter == 3 && !item.image) return false;
            return true;
        }

        private java.util.Set<String> favouriteKeySet() {
            if (!browse || !favouritesOnly || a.prefs == null) {
                return null;
            }
            return new HashSet<>(a.prefs.favouriteKeys());
        }

        private List<Item> filteredItems() {
            List<Item> out = new ArrayList<>();
            java.util.Set<String> favKeys = favouriteKeySet();
            for (Item item : items) {
                if (!passesBrowseFilters(item, favKeys)) continue;
                if (kind == KIND_VIDEO && (item.audio || item.image)) continue;
                if (kind == KIND_AUDIO && !item.audio) continue;
                if (kind == KIND_IMAGE && !item.image) continue;
                if (tab == TAB_VIDEOS && (item.audio || item.image)) continue;
                if (tab == TAB_AUDIO && !item.audio) continue;
                if (tab == TAB_IMAGES && !item.image) continue;
                if (bucketFilter != null
                        && !bucketFilter.equals(item.folderKey())) {
                    continue;
                }
                if (!Logic.matchesSearch(query,
                        item.name + " " + item.bucket + " "
                        + (item.relPath == null ? "" : item.relPath))) {
                    continue;
                }
                out.add(item);
            }
            Comparator<Item> cmp = itemComparator();
            if (startInFolders) {
                // Ringtone All tab: ringtone locations first,
                // then every other audio file by the sort.
                cmp = Comparator.comparingInt((Item i) ->
                        Logic.folderRank(i.bucket, i.relPath,
                            preferredFolders))
                    .thenComparing(cmp);
            }
            out.sort(cmp);
            return out;
        }

        private List<Folder> folders() {
            Map<String, Folder> map = new LinkedHashMap<>();
            for (Item item : items) {
                if (browse && typeFilter == 1
                        && (item.audio || item.image)) continue;
                if (browse && typeFilter == 2 && !item.audio) continue;
                if (browse && typeFilter == 3 && !item.image) continue;
                if (kind == KIND_VIDEO && (item.audio || item.image)) continue;
                if (kind == KIND_AUDIO && !item.audio) continue;
                if (kind == KIND_IMAGE && !item.image) continue;
                String groupKey;
                String groupName;
                String groupPath;
                if (browse) {
                    // Real nested folders: group by the
                    // immediate child of the folder we are
                    // inside; direct files are not a folder.
                    String child = Logic.childFolderName(
                        item.relPath, folderPath);
                    if (child == null || child.isEmpty()) {
                        continue;
                    }
                    groupPath = folderPath.isEmpty() ? child
                        : folderPath + "/" + child;
                    groupName = child;
                    groupKey = groupPath.toLowerCase(Locale.US);
                    if (essentialsOnly && folderPath.isEmpty()
                            && !Logic.isEssentialFolder(
                                groupName, groupPath)) {
                        continue;
                    }
                } else {
                    groupKey = item.folderKey();
                    groupName = item.bucket;
                    groupPath = item.relPath;
                }
                Folder f = map.get(groupKey);
                if (f == null) {
                    f = new Folder();
                    f.name = groupName;
                    f.key = groupKey;
                    f.path = groupPath;
                    map.put(groupKey, f);
                }
                if (item.audio) f.audios++;
                else if (item.image) f.images++;
                else f.videos++;
                f.totalBytes += item.sizeBytes;
                f.totalDurationMs += item.durationMs;
                if (item.dateMs >= f.latestMs) {
                    f.latestMs = item.dateMs;
                    f.cover = item;
                }
            }
            List<Folder> out = new ArrayList<>();
            for (Folder f : map.values()) {
                if (Logic.matchesSearch(query, f.name + " "
                        + (f.path == null ? "" : f.path))) {
                    out.add(f);
                }
            }
            Comparator<Folder> byName = Comparator.comparing(
                (Folder f) -> f.name.toLowerCase(Locale.US));
            Comparator<Folder> folderCmp;
            switch (sort) {
                case 1:
                    folderCmp = Comparator.comparingLong(
                        (Folder f) -> f.totalBytes).reversed()
                        .thenComparing(byName);
                    break;
                case 2:
                    folderCmp = Comparator.comparingLong(
                        (Folder f) -> f.totalDurationMs).reversed()
                        .thenComparing(byName);
                    break;
                case 3:
                    folderCmp = byName;
                    break;
                case 4:
                    // Type by the folder's main media type.
                    folderCmp = Comparator.comparingInt(
                        (Folder f) -> f.audios >= f.images
                                && f.audios >= f.videos ? 0
                            : f.images >= f.videos ? 1 : 2)
                        .thenComparing(byName);
                    break;
                default:
                    folderCmp = Comparator.comparingLong(
                        (Folder f) -> f.latestMs).reversed()
                        .thenComparing(byName);
                    break;
            }
            out.sort(browse && sortReverse
                ? folderCmp.reversed() : folderCmp);
            if (!browse && preferredFolders.length > 0) {
                // Tool location first: preferred folders on
                // top, chosen sort kept inside each group.
                out.sort(Comparator.comparingInt((Folder f) ->
                    Logic.folderRank(f.name, f.path,
                        preferredFolders)));
            }
            return out;
        }

        /**
         * Rebuilds only the list column. Header, search, tabs, sort
         * and the selection bar are stable views, and selection
         * state lives in the map, so filtering never loses picks
         * and never repaints the whole screen.
         */
        /** Dedicated Manager list position: applied once the
         *  chunked rows are all in, so a deep position is not
         *  clamped by the first screenful and lost. */
        private void applyPendingRestore() {
            if (pendingRestoreY <= 0
                    || scrollView == null) return;
            final int y = pendingRestoreY;
            pendingRestoreY = 0;
            scrollView.post(() -> scrollView.scrollTo(0, y));
        }

        private void renderList(boolean resetScroll) {
            if (listCol == null) return;
            renderGen++;
            if (pendingChunk != null) {
                main.removeCallbacks(pendingChunk);
                pendingChunk = null;
            }
            // A debounced search repaint landing mid-switch
            // rebuilt the list and restarted the transition:
            // ghost/double rows. This render already applies
            // the current query, so the pending one is stale.
            if (pendingSearch != null) {
                main.removeCallbacks(pendingSearch);
                pendingSearch = null;
            }
            // v1.14.7 owner video: one clean soft slide. Old
            // rows are removed in this same frame, the new list
            // slides 16dp with alpha 1 (no fade layer, no ghost,
            // no blank), and chunks join after the slide ends.
            int direction = listDirection;
            listDirection = 0;
            if (fastThumb != null) {
                fastThumb.setVisibility(View.GONE);
            }
            holders.clear();
            sectionCircles.clear();
            folderCircles.clear();
            folderRows.clear();
            dragTargets.clear();
            dragMap.clear();
            Ui.resetView(listCol);
            listCol.removeAllViews();
            if (direction != 0) {
                Ui.listSlideIn(a, listCol, direction,
                    a.motionEnabled(), browse
                        ? Logic.BROWSE_LIST_SLIDE_DP
                        : Logic.LIST_SLIDE_DP);
            }
            rendered = 0;
            gridRow = null;
            gridCount = 0;
            lastDayKey = Long.MIN_VALUE;
            listCol.setPadding(0, 0, 0, Ui.dp(a, 122));
            if (resetScroll) pendingRestoreY = 0;
            if (browse) paintChrome();
            if (resetScroll && scrollView != null) {
                scrollView.scrollTo(0, 0);
                // Again after layout: scrollTo on the just-emptied
                // column could be clamped/restored once the new
                // rows land, leaving Folder mid-scroll with the
                // first row cut (owner video).
                final int gen = renderGen;
                scrollView.post(() -> {
                    if (gen == renderGen) {
                        scrollView.scrollTo(0, 0);
                    }
                });
            }
            if (browse && homeMode && query.isEmpty()) {
                renderFilesHome();
                return;
            }
            if (loading && !loadedOnce) {
                showState("folder", "Loading your media",
                    "Reading the library on this phone.", null, null);
                return;
            }
            if (tab == TAB_FOLDERS) {
                renderFolders(direction != 0);
                return;
            }
            if (audioOnly && tab == TAB_VIDEOS) {
                showState("audio", "This tool needs audio",
                    "Videos cannot be selected here. "
                        + "Pick from Recent, Audio or Folders.",
                    "Go to Audio", () -> {
                        tab = TAB_AUDIO;
                        paintPickerTabs();
                        renderList(true);
                    });
                return;
            }
            boolean tabNeedsVideo = tab == TAB_VIDEOS
                || (tab == TAB_RECENT && kind == KIND_VIDEO);
            boolean tabNeedsAudio = tab == TAB_AUDIO
                || (tab == TAB_RECENT && kind == KIND_AUDIO);
            boolean tabNeedsImage = tab == TAB_IMAGES
                || (tab == TAB_RECENT && kind == KIND_IMAGE);
            visible = filteredItems();
            if (!visible.isEmpty()) {
                appendRows(direction != 0);
                return;
            }
            boolean missingForTab =
                (tabNeedsVideo && !canVideo())
                    || (tabNeedsAudio && !canAudio())
                    || (tabNeedsImage && !canImage());
            if (missingForTab) {
                showPermissionState();
            } else if (visualSelected()
                    && ((tabNeedsVideo && !fullVideo())
                        || (tabNeedsImage && !fullImage())
                        || (browse && tab == TAB_RECENT
                            && limitedVisual()))) {
                showLimitedState();
            } else if (browse && typeFilter != 0) {
                showState("search", "No matches",
                    "Nothing here matches the "
                        + typeFilterLabel() + " filter.",
                    "Show all", () -> {
                        typeFilter = 0;
                        paintChrome();
                        renderList(true);
                    });
            } else if (browse && favouritesOnly) {
                showState("star", "No favourites yet",
                    "Long-press a file, then More and Favourites "
                        + "to keep it here.",
                    "Go to Recent", () -> openBrowseList(
                        TAB_RECENT, false, false));
            } else if (browse && downloadsOnly) {
                showState("download", "No downloads found",
                    "No media was found in your Download folder.",
                    "Go to Recent", () -> openBrowseList(
                        TAB_RECENT, false, false));
            } else if (!query.isEmpty() || bucketFilter != null) {
                showState("search", "No matches",
                    "Nothing here matches your search"
                        + (bucketFilter == null ? "."
                            : " in " + (bucketFilterLabel == null
                                ? bucketFilter : bucketFilterLabel)
                                + "."),
                    "Clear search and filter", () -> {
                        bucketFilter = null;
                bucketFilterLabel = null;
                                searchInput.setText("");
                        renderList(true);
                    });
            } else {
                showState("folder", "Nothing found",
                    kind == KIND_AUDIO
                        ? "No audio files were found on this phone."
                        : kind == KIND_VIDEO
                        ? "No videos were found on this phone."
                        : kind == KIND_IMAGE
                        ? "No images were found on this phone."
                        : "No media was found on this phone.",
                    "Use device files", this::openSystemPicker);
            }
        }

        // ------------------------------------------ Files home
        // v1.14.18 preview 1: categories card, Folders and
        // Favourites entries, real storage, recent thumbnails.
        // Everything taps into a real list or viewer.

        private View categoryCell(String icon, String label,
                                  int color, Runnable tap) {
            LinearLayout cell = Ui.row(a);
            cell.setGravity(Gravity.CENTER_VERTICAL);
            cell.setPadding(Ui.dp(a, 6), Ui.dp(a, 10),
                Ui.dp(a, 6), Ui.dp(a, 10));
            cell.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            FrameLayout circle = new FrameLayout(a);
            circle.setLayoutParams(Ui.lp(Ui.dp(a, 46),
                Ui.dp(a, 46)));
            circle.setBackground(Ui.tintSurface(a, p, color, 999));
            Ui.IconView iv = Ui.icon(a, icon, 24, color);
            circle.addView(iv, new FrameLayout.LayoutParams(
                Ui.dp(a, 24), Ui.dp(a, 24), Gravity.CENTER));
            cell.addView(circle);
            cell.addView(Ui.hSpacer(a, 12));
            TextView text = Ui.text(a, label, 15, p.text, false);
            text.setSingleLine(true);
            cell.addView(text);
            cell.setContentDescription(label);
            Ui.ripple(cell, p, 16);
            Ui.pressable(cell);
            cell.setClickable(true);
            cell.setOnClickListener(v -> {
                a.hapticTick(v);
                tap.run();
            });
            return cell;
        }

        private View homeEntry(String icon, String label,
                               int color, int count, Runnable tap) {
            LinearLayout cell = Ui.row(a);
            cell.setGravity(Gravity.CENTER_VERTICAL);
            cell.setBackground(Ui.cardSurface(a, p, 18));
            cell.setPadding(Ui.dp(a, 14), 0, Ui.dp(a, 14), 0);
            cell.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(a, 56), 1f));
            cell.addView(Ui.icon(a, icon, 28, color));
            cell.addView(Ui.hSpacer(a, 10));
            TextView text = Ui.text(a, label, 14.5f, p.text,
                true);
            text.setSingleLine(true);
            text.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            cell.addView(text);
            TextView countView = Ui.text(a,
                String.valueOf(count), 13, p.muted, true);
            cell.addView(countView);
            cell.setContentDescription(label + ", " + count);
            Ui.ripple(cell, p, 18);
            Ui.pressable(cell);
            cell.setClickable(true);
            cell.setOnClickListener(v -> {
                a.hapticTick(v);
                tap.run();
            });
            return cell;
        }

        private View recentCell(Item item, boolean last) {
            RowHolder holder = new RowHolder();
            holder.item = item;
            LinearLayout cell = Ui.column(a);
            holder.row = cell;
            LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            // Last cell touches the right edge: no trailing
            // margin after it (v1.14.31 audit).
            lp.setMargins(0, 0, last ? 0 : Ui.dp(a, 8), 0);
            cell.setLayoutParams(lp);
            int screenW = a.getResources().getDisplayMetrics()
                .widthPixels;
            int thumbSize = Math.max(Ui.dp(a, 56),
                (screenW - Ui.dp(a, 32) - Ui.dp(a, 24)) / 4);
            FrameLayout thumbBox = new FrameLayout(a);
            thumbBox.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, thumbSize));
            thumbBox.setBackground(Ui.tintSurface(a, p,
                item.audio ? 0xFF8B5CF6
                    : item.image ? Ui.SELECTION_BLUE : 0xFF2F7CF6, 14));
            thumbBox.setClipToOutline(true);
            thumbBox.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View view,
                        Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(),
                        view.getHeight(), Ui.dp(a, 14));
                }
            });
            Ui.IconView placeholder = Ui.icon(a,
                item.audio ? "music"
                    : item.image ? "imageLine" : "videoLine",
                26, item.audio ? 0xFF8B5CF6
                    : item.image ? Ui.SELECTION_BLUE : 0xFF2F7CF6);
            thumbBox.addView(placeholder,
                new FrameLayout.LayoutParams(Ui.dp(a, 26),
                    Ui.dp(a, 26), Gravity.CENTER));
            ImageView thumb = new ImageView(a);
            holder.thumb = thumb;
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setTag(item.key());
            thumbBox.addView(thumb, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            if (!item.audio && !item.image) {
                FrameLayout play = new FrameLayout(a);
                play.setBackground(Ui.solid(a, 0x66000000, 999));
                Ui.IconView playIcon = Ui.icon(a, "play", 16,
                    Color.WHITE);
                play.addView(playIcon,
                    new FrameLayout.LayoutParams(Ui.dp(a, 16),
                        Ui.dp(a, 16), Gravity.CENTER));
                thumbBox.addView(play,
                    new FrameLayout.LayoutParams(Ui.dp(a, 30),
                        Ui.dp(a, 30), Gravity.CENTER));
            }
            View overlay = new View(a);
            holder.selOverlay = overlay;
            GradientDrawable od = new GradientDrawable();
            od.setColor(0x22000000);
            od.setCornerRadius(Ui.dp(a, 14));
            od.setStroke(Ui.dp(a, 3), Ui.SELECTION_BLUE);
            overlay.setBackground(od);
            overlay.setVisibility(View.GONE);
            thumbBox.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            TextView badge = Ui.text(a, "", 11, Color.WHITE,
                true);
            holder.badge = badge;
            badge.setGravity(Gravity.CENTER);
            FrameLayout.LayoutParams bLp =
                new FrameLayout.LayoutParams(Ui.dp(a, 22),
                    Ui.dp(a, 22), Gravity.TOP | Gravity.START);
            bLp.setMargins(Ui.dp(a, 6), Ui.dp(a, 6), 0, 0);
            badge.setLayoutParams(bLp);
            badge.setVisibility(View.GONE);
            thumbBox.addView(badge);
            cell.addView(thumbBox);
            TextView name = Ui.text(a, item.name, 11.5f,
                p.muted, false);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setPadding(Ui.dp(a, 2), Ui.dp(a, 6),
                Ui.dp(a, 2), 0);
            cell.addView(name);
            cell.setClickable(true);
            cell.setLongClickable(true);
            Ui.pressable(cell);
            cell.setOnClickListener(v -> {
                if (!hasSelection() && !selectMode) {
                    a.hapticTick(v);
                    showPreview(item);
                } else {
                    toggleSelect(holder);
                }
            });
            cell.setOnLongClickListener(v -> {
                a.hapticTick(v);
                if (!selected.containsKey(item.key())) {
                    toggleSelect(holder);
                }
                beginDragSelect(item.key(),
                    selected.containsKey(item.key()));
                return true;
            });
            holders.put(item.key(), holder);
            registerDragTarget(cell, item.key(), item, null);
            paintRow(holder);
            loadThumb(holder);
            return cell;
        }

        private void renderFilesHome() {
            listCol.setPadding(Ui.dp(a, 16), Ui.dp(a, 10),
                Ui.dp(a, 16), Ui.dp(a, 18));
            // Recent order for the row and viewer neighbours.
            // Visible is the shown four, so select-all on the
            // home never silently selects the whole library.
            List<Item> recent = new ArrayList<>(items);
            recent.sort(Comparator.comparingLong(
                (Item i) -> i.dateMs).reversed());
            visible = new ArrayList<>(recent.subList(0,
                Math.min(4, recent.size())));

            LinearLayout categories = Ui.card(a, p);
            categories.setPadding(Ui.dp(a, 10), Ui.dp(a, 8),
                Ui.dp(a, 10), Ui.dp(a, 8));
            LinearLayout catRow1 = Ui.row(a);
            catRow1.addView(categoryCell("download", "Downloads",
                0xFF1F8FC9,
                () -> openBrowseList(TAB_RECENT, true, false)));
            catRow1.addView(categoryCell("imageLine", "Images",
                Ui.SELECTION_BLUE,
                () -> openBrowseList(TAB_IMAGES, false, false)));
            categories.addView(catRow1);
            LinearLayout catRow2 = Ui.row(a);
            catRow2.addView(categoryCell("music", "Audio",
                0xFF8B5CF6,
                () -> openBrowseList(TAB_AUDIO, false, false)));
            catRow2.addView(categoryCell("videoLine", "Videos",
                0xFF2F7CF6,
                () -> openBrowseList(TAB_VIDEOS, false, false)));
            categories.addView(catRow2);
            listCol.addView(categories);
            listCol.addView(Ui.spacer(a, 12));

            int favouriteCount = 0;
            if (a.prefs != null) {
                java.util.Set<String> keys =
                    new HashSet<>(a.prefs.favouriteKeys());
                for (Item item : items) {
                    if (keys.contains(item.key())) favouriteCount++;
                }
            }
            LinearLayout entries = Ui.row(a);
            entries.addView(homeEntry("folderYellow", "Folders",
                0xFFFFC61A, folders().size(),
                () -> openBrowseList(TAB_FOLDERS, false, false)));
            entries.addView(Ui.hSpacer(a, 12));
            entries.addView(homeEntry("star", "Favourites",
                Ui.SELECTION_BLUE, favouriteCount,
                () -> openBrowseList(TAB_RECENT, false, true)));
            listCol.addView(entries);
            listCol.addView(Ui.spacer(a, 20));

            TextView storageLabel = Ui.text(a, "Storage", 13.5f,
                p.muted, true);
            storageLabel.setPadding(Ui.dp(a, 2), 0, 0,
                Ui.dp(a, 8));
            listCol.addView(storageLabel);
            long totalBytes = 0;
            long usedBytes = 0;
            try {
                StatFs stat = new StatFs(
                    Environment.getDataDirectory().getPath());
                totalBytes = stat.getTotalBytes();
                usedBytes = totalBytes - stat.getAvailableBytes();
            } catch (Exception ignored) {}
            int percent = Logic.storageUsedPercent(usedBytes,
                totalBytes);
            LinearLayout storage = Ui.card(a, p);
            storage.setPadding(Ui.dp(a, 16), Ui.dp(a, 14),
                Ui.dp(a, 16), Ui.dp(a, 16));
            LinearLayout storageRow = Ui.row(a);
            storageRow.setGravity(Gravity.CENTER_VERTICAL);
            storageRow.addView(Ui.icon(a, "phone", 34, p.text));
            storageRow.addView(Ui.hSpacer(a, 14));
            LinearLayout storageTexts = Ui.column(a);
            storageTexts.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            storageTexts.addView(Ui.text(a, "Internal storage",
                16, p.text, true));
            storageTexts.addView(Ui.spacer(a, 5));
            LinearLayout usageRow = Ui.row(a);
            TextView usedText = Ui.text(a,
                percent + "% used", 13.5f,
                Ui.accentText(p), true);
            usedText.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            usageRow.addView(usedText);
            usageRow.addView(Ui.text(a,
                Logic.formatGb(usedBytes) + " / "
                    + Logic.formatGb(totalBytes),
                12.5f, p.muted, false));
            storageTexts.addView(usageRow);
            storageTexts.addView(Ui.spacer(a, 8));
            LinearLayout track = Ui.row(a);
            track.setBackground(Ui.solid(a, p.chip, 999));
            track.setLayoutParams(Ui.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 7)));
            View fill = new View(a);
            GradientDrawable fillBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Ui.SELECTION_BLUE, 0xFF6FA8FF});
            fillBg.setCornerRadius(Ui.dp(a, 999));
            fill.setBackground(fillBg);
            fill.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(a, 7), percent));
            track.addView(fill);
            View rest = new View(a);
            rest.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(a, 7), 100 - percent));
            track.addView(rest);
            storageTexts.addView(track);
            storageRow.addView(storageTexts);
            storage.addView(storageRow);
            storage.setContentDescription("Internal storage, "
                + percent + "% used, open folders");
            Ui.ripple(storage, p, 22);
            storage.setClickable(true);
            storage.setOnClickListener(v -> {
                a.hapticTick(v);
                openBrowseList(TAB_FOLDERS, false, false);
            });
            listCol.addView(storage);
            listCol.addView(Ui.spacer(a, 22));

            LinearLayout recentHead = Ui.row(a);
            recentHead.setGravity(Gravity.CENTER_VERTICAL);
            TextView recentTitle = Ui.text(a, "Recent files",
                17, p.text, true);
            recentTitle.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            recentHead.addView(recentTitle);
            TextView seeAll = Ui.text(a, "See all", 13.5f,
                Ui.accentText(p), true);
            seeAll.setGravity(Gravity.CENTER);
            seeAll.setPadding(Ui.dp(a, 12), Ui.dp(a, 10),
                Ui.dp(a, 2), Ui.dp(a, 10));
            seeAll.setContentDescription("See all recent files");
            Ui.ripple(seeAll, p, 999);
            Ui.pressable(seeAll);
            seeAll.setClickable(true);
            seeAll.setOnClickListener(v -> {
                a.hapticTick(v);
                openBrowseList(TAB_RECENT, false, false);
            });
            recentHead.addView(seeAll);
            listCol.addView(recentHead);
            listCol.addView(Ui.spacer(a, 10));

            if (!recent.isEmpty()) {
                LinearLayout recentRow = Ui.row(a);
                recentRow.setGravity(Gravity.TOP);
                int shown = Math.min(4, recent.size());
                for (int i = 0; i < shown; i++) {
                    recentRow.addView(recentCell(recent.get(i),
                        i == 3));
                }
                for (int i = shown; i < 4; i++) {
                    View pad = new View(a);
                    LinearLayout.LayoutParams padLp =
                        new LinearLayout.LayoutParams(0, 1, 1f);
                    padLp.setMargins(0, 0,
                        i == 3 ? 0 : Ui.dp(a, 8), 0);
                    pad.setLayoutParams(padLp);
                    recentRow.addView(pad);
                }
                listCol.addView(recentRow);
            } else if (!missingPermissions().isEmpty()) {
                LinearLayout note = Ui.card(a, p);
                note.addView(Ui.text(a, "Allow media access",
                    15, p.text, true));
                note.addView(Ui.spacer(a, 6));
                note.addView(Ui.text(a,
                    "Zyro needs permission to show your recent "
                        + "files here.",
                    13, p.muted, false));
                note.addView(Ui.spacer(a, 12));
                note.addView(Ui.primaryButton(a,
                    permanentlyDenied()
                        ? "Open Settings" : "Allow access",
                    v -> {
                        if (permanentlyDenied()) openAppSettings();
                        else requestPermissions();
                    }));
                listCol.addView(note);
            } else {
                TextView empty = Ui.text(a,
                    loading ? "Loading your media..."
                        : "No recent files yet.",
                    13.5f, p.muted, false);
                empty.setPadding(Ui.dp(a, 2), Ui.dp(a, 8), 0,
                    Ui.dp(a, 8));
                listCol.addView(empty);
            }
            applyPendingRestore();
        }

        /** Files sitting directly in the current folder. */
        private List<Item> directFiles() {
            List<Item> out = new ArrayList<>();
            for (Item item : items) {
                if (!passesBrowseFilters(item, null)) continue;
                String child = Logic.childFolderName(
                    item.relPath, folderPath);
                if (child != null && child.isEmpty()
                        && Logic.matchesSearch(query,
                            item.name)) {
                    out.add(item);
                }
            }
            out.sort(itemComparator());
            return out;
        }

        private void renderFolders(boolean afterTransition) {
            // v1.14.30 owner screenshot: media grid was not
            // full screen, empty space on both sides. Root
            // cause: this folder view padded the whole list
            // column 8dp and the direct-files grid inherited
            // it. Browse list column now has NO side padding
            // (Samsung Gallery edge-to-edge); folder rows and
            // headers carry their own inset instead.
            listCol.setPadding(browse ? 0 : Ui.dp(a, 16),
                Ui.dp(a, 2), browse ? 0 : Ui.dp(a, 16),
                Ui.dp(a, 18));
            List<Folder> list = folders();
            currentFolders = list;
            List<Item> direct = browse
                ? directFiles() : new ArrayList<>();
            if (browse) {
                // v1.14.25: visible entries are the folders on
                // show (one each) plus direct files here.
                // Select-all selects those entries, never the
                // hidden files inside a folder as extra count.
                directVisible = direct;
                visible = new ArrayList<>(direct);
            }
            if (list.isEmpty() && direct.isEmpty()) {
                if (!canVideo() && !canAudio() && !canImage()) {
                    showPermissionState();
                } else if (limitedVisual()) {
                    showLimitedState();
                } else if (browse && essentialsOnly
                        && folderPath.isEmpty()) {
                    showState("folder", "No essential folders",
                        "None of the usual folders hold media "
                            + "here yet.",
                        "Show all", () -> {
                            essentialsOnly = false;
                            paintChrome();
                            renderList(true);
                        });
                } else if (browse && typeFilter != 0) {
                    showState("search", "No folders match",
                        "No folder holds "
                            + typeFilterLabel().toLowerCase(
                                Locale.US) + " here.",
                        "Show all", () -> {
                            typeFilter = 0;
                            paintChrome();
                            renderList(true);
                        });
                } else if (!query.isEmpty()) {
                    showState("search", "No folders match",
                        "No folder name matches your search.",
                        "Clear search",
                        () -> searchInput.setText(""));
                } else {
                    showState("folder", "No folders found",
                        "No media folders were found on this phone.",
                        "Use device files", this::openSystemPicker);
                }
                return;
            }
            // First screenful now (light, so the tap paints in
            // the same frame), rest in chunks only after the
            // slide ends: rows landing mid-transition read as
            // double/overlapping text (owner video).
            final int gen = renderGen;
            final int[] idx = {0};
            final boolean folderGrid = browse && viewChoice == 1;
            Runnable finish = () -> {
                if (!direct.isEmpty()) {
                    TextView head = Ui.text(a, "Files", 17,
                        p.text, true);
                    head.setPadding(Ui.dp(a, 16), Ui.dp(a, 16),
                        Ui.dp(a, 16), Ui.dp(a, 8));
                    listCol.addView(head);
                    // Direct files render through the same
                    // grid/list machinery as every list.
                    List<Item> keepVisible = visible;
                    visible = direct;
                    rendered = 0;
                    gridRow = null;
                    gridCount = 0;
                    lastDayKey = Long.MIN_VALUE;
                    appendRows(afterTransition);
                    visible = keepVisible;
                } else {
                    applyPendingRestore();
                }
            };
            Runnable chunk = new Runnable() {
                @Override public void run() {
                    if (gen != renderGen) return;
                    int end = Math.min(list.size(), idx[0] + 10);
                    for (; idx[0] < end; idx[0]++) {
                        addFolderView(list.get(idx[0]),
                            folderGrid);
                    }
                    if (idx[0] < list.size()) {
                        pendingChunk = this;
                        main.postDelayed(this, 16);
                    } else {
                        pendingChunk = null;
                        padGridRow(2);
                        gridRow = null;
                        gridCount = 0;
                        finish.run();
                    }
                }
            };
            int firstEnd = Math.min(list.size(), 8);
            for (; idx[0] < firstEnd; idx[0]++) {
                addFolderView(list.get(idx[0]), folderGrid);
            }
            if (idx[0] < list.size()) {
                pendingChunk = chunk;
                main.postDelayed(chunk, afterTransition
                    ? Logic.LIST_CHUNK_DELAY_MS : 16);
            } else {
                padGridRow(2);
                gridRow = null;
                gridCount = 0;
                finish.run();
            }
        }

        private void addFolderView(Folder f, boolean grid) {
            if (!grid) {
                listCol.addView(folderRow(f));
                return;
            }
            if (gridRow == null || gridCount >= 2) {
                gridRow = Ui.row(a);
                gridRow.setPadding(Ui.dp(a, 12), 0,
                    Ui.dp(a, 12), Ui.dp(a, 10));
                listCol.addView(gridRow);
                gridCount = 0;
            }
            gridRow.addView(browseFolderCell(f));
            gridCount++;
        }

        /** Grid folder card: yellow folder, name, count+size. */
        private View browseFolderCell(Folder f) {
            LinearLayout cell = Ui.column(a);
            cell.setTag("folderCell");
            LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(Ui.dp(a, 4), 0, Ui.dp(a, 4), 0);
            cell.setLayoutParams(lp);
            cell.setBackground(Ui.cardSurface(a, p, 18));
            cell.setPadding(Ui.dp(a, 14), Ui.dp(a, 14),
                Ui.dp(a, 14), Ui.dp(a, 14));
            LinearLayout top = Ui.row(a);
            top.setGravity(Gravity.CENTER_VERTICAL);
            Ui.CheckCircleView circle =
                new Ui.CheckCircleView(a, p);
            LinearLayout.LayoutParams circleLp = Ui.lp(
                Ui.dp(a, 26), Ui.dp(a, 26));
            circleLp.setMargins(0, 0, Ui.dp(a, 10), 0);
            circle.setLayoutParams(circleLp);
            circle.setVisibility(selectMode
                    || hasSelection()
                ? View.VISIBLE : View.GONE);
            folderCircles.put(f.key, circle);
            top.addView(circle);
            top.addView(Ui.icon(a, "folderYellow", 44,
                0xFFFFC61A));
            cell.addView(top);
            cell.addView(Ui.spacer(a, 10));
            TextView name = Ui.text(a, f.name, 16, p.text,
                true);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            cell.addView(name);
            TextView sub = Ui.text(a, f.count()
                    + (f.count() == 1 ? " item" : " items")
                    + " \u00B7 " + Logic.formatBytes(f.totalBytes),
                13, p.muted, false);
            sub.setSingleLine(true);
            sub.setPadding(0, Ui.dp(a, 4), 0, 0);
            cell.addView(sub);
            cell.setContentDescription("Folder " + f.name
                + ", " + f.count() + " items");
            Ui.ripple(cell, p, 18);
            Ui.pressable(cell);
            cell.setClickable(true);
            cell.setLongClickable(true);
            cell.setOnClickListener(v -> {
                a.hapticTick(v);
                if (selectMode || hasSelection()) {
                    toggleFolderSelect(f);
                } else {
                    openFolder(f);
                }
            });
            cell.setOnLongClickListener(v -> {
                a.hapticTick(v);
                toggleFolderSelect(f);
                beginDragSelect(f.key,
                    selectedFolders.containsKey(f.key));
                return true;
            });
            folderRows.put(f.key, cell);
            registerDragTarget(cell, f.key, null, f);
            paintCircle(circle, selectedFolders.containsKey(f.key));
            return cell;
        }

        /** Step inside a real folder (browse only). */
        private void openFolder(Folder f) {
            folderPath = Logic.normalizeFolderPath(f.path);
            downloadsOnly = false;
            favouritesOnly = false;
            homeMode = false;
            listDirection = -1;
            tab = TAB_FOLDERS;
            paintChrome();
            renderList(true);
        }

        private List<Item> folderItems(Folder f) {
            List<Item> out = new ArrayList<>();
            for (Item item : items) {
                if (!passesBrowseFilters(item, null)) continue;
                if (!browse) {
                    if (f.key.equals(item.folderKey())) {
                        out.add(item);
                    }
                    continue;
                }
                String rel = Logic.normalizeFolderPath(
                    item.relPath).toLowerCase(Locale.US);
                if (rel.equals(f.key)
                        || rel.startsWith(f.key + "/")) {
                    out.add(item);
                }
            }
            return out;
        }

        private void toggleFolderSelect(Folder f) {
            boolean now = !selectedFolders.containsKey(f.key);
            setFolderSelected(f, now);
            repaintAllRows();
            paintFolderCircles();
            paintSelectionBar();
        }

        private void paintFolderCircles() {
            if (!browse) return;
            for (Map.Entry<String, Ui.CheckCircleView> e
                    : folderCircles.entrySet()) {
                Ui.CheckCircleView circle = e.getValue();
                circle.setVisibility(selectMode || hasSelection()
                    ? View.VISIBLE : View.GONE);
                paintCircle(circle,
                    selectedFolders.containsKey(e.getKey()));
                paintRowHighlight(folderRows.get(e.getKey()));
            }
        }

        private String folderDateLabel(long ms) {
            if (ms <= 0) return "";
            String label = new java.text.SimpleDateFormat(
                "d MMM h:mm a", Locale.US)
                .format(new java.util.Date(ms));
            return label.replace(" AM", " am")
                .replace(" PM", " pm");
        }

        /** Folder row: blue selection circle when
         *  selecting, yellow folder, name, date, item count
         *  right, hairline divider. Tap opens the folder;
         *  long-press selects everything inside it. */
        private View browseFolderRow(Folder f) {
            LinearLayout wrap = Ui.column(a);
            wrap.setLayoutParams(Ui.matchWrap());
            LinearLayout row = Ui.row(a);
            row.setTag("folderRow");
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(a, 16), Ui.dp(a, 12),
                Ui.dp(a, 16), Ui.dp(a, 12));
            row.setLayoutParams(Ui.matchWrap());
            Ui.CheckCircleView circle =
                new Ui.CheckCircleView(a, p);
            LinearLayout.LayoutParams circleLp = Ui.lp(
                Ui.dp(a, 26), Ui.dp(a, 26));
            circleLp.setMargins(0, 0, Ui.dp(a, 12), 0);
            circle.setLayoutParams(circleLp);
            circle.setVisibility(selectMode
                    || hasSelection()
                ? View.VISIBLE : View.GONE);
            folderCircles.put(f.key, circle);
            row.addView(circle);
            row.addView(Ui.icon(a, "folderYellow", 46,
                0xFFFFC61A));
            row.addView(Ui.hSpacer(a, 16));
            LinearLayout texts = Ui.column(a);
            texts.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView name = Ui.text(a, f.name, 16.5f, p.text,
                false);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(name);
            TextView date = Ui.text(a,
                viewChoice == 3
                    ? folderDateLabel(f.latestMs) + " \u00B7 "
                        + (f.path == null ? f.name : f.path)
                    : folderDateLabel(f.latestMs),
                13, p.muted, false);
            date.setSingleLine(true);
            date.setPadding(0, Ui.dp(a, 4), 0, 0);
            texts.addView(date);
            row.addView(texts);
            LinearLayout right = Ui.column(a);
            right.setGravity(Gravity.END);
            right.setPadding(Ui.dp(a, 10), Ui.dp(a, 18), 0, 0);
            TextView count = Ui.text(a, f.count()
                    + (f.count() == 1 ? " item" : " items"),
                13.5f, p.muted, false);
            count.setSingleLine(true);
            count.setGravity(Gravity.END);
            right.addView(count);
            TextView size = Ui.text(a,
                Logic.formatBytes(f.totalBytes), 12.5f,
                p.muted, false);
            size.setSingleLine(true);
            size.setGravity(Gravity.END);
            size.setPadding(0, Ui.dp(a, 3), 0, 0);
            if (viewChoice == 3) right.addView(size);
            row.addView(right);
            row.setContentDescription("Folder " + f.name + ", "
                + f.count() + " items");
            Ui.ripple(row, p, 14);
            Ui.pressable(row);
            row.setClickable(true);
            row.setLongClickable(true);
            row.setOnClickListener(v -> {
                a.hapticTick(v);
                if (selectMode || hasSelection()) {
                    toggleFolderSelect(f);
                    return;
                }
                openFolder(f);
            });
            row.setOnLongClickListener(v -> {
                a.hapticTick(v);
                toggleFolderSelect(f);
                beginDragSelect(f.key,
                    selectedFolders.containsKey(f.key));
                return true;
            });
            folderRows.put(f.key, row);
            registerDragTarget(row, f.key, null, f);
            wrap.addView(row);
            View divider = new View(a);
            divider.setBackgroundColor(p.cardBorder);
            LinearLayout.LayoutParams dLp = Ui.lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.max(1, Ui.dp(a, 1)));
            dLp.setMargins(Ui.dp(a, 86), 0, Ui.dp(a, 16), 0);
            divider.setLayoutParams(dLp);
            wrap.addView(divider);
            paintCircle(circle, selectedFolders.containsKey(f.key));
            paintRowHighlight(row);
            return wrap;
        }

        private View folderRow(Folder f) {
            if (browse) return browseFolderRow(f);
            LinearLayout row = Ui.row(a);
            row.setPadding(Ui.dp(a, 4), Ui.dp(a, 10),
                Ui.dp(a, 4), Ui.dp(a, 10));
            Ui.ripple(row, p, 14);
            Ui.pressable(row);
            LinearLayout.LayoutParams lp = Ui.matchWrap();
            row.setLayoutParams(lp);
            // Real cover thumbnail, reference folder list.
            FrameLayout coverBox = new FrameLayout(a);
            coverBox.setLayoutParams(Ui.lp(Ui.dp(a, 62),
                Ui.dp(a, 62)));
            coverBox.setBackground(Ui.tintSurface(a, p,
                Ui.iconColorFor("folder"), 10));
            coverBox.setClipToOutline(true);
            coverBox.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View view,
                        Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(),
                        view.getHeight(), Ui.dp(a, 10));
                }
            });
            Ui.IconView ph = Ui.icon(a, "folder", 28,
                Ui.iconColorFor("folder"));
            coverBox.addView(ph, new FrameLayout.LayoutParams(
                Ui.dp(a, 28), Ui.dp(a, 28), Gravity.CENTER));
            if (f.cover != null) {
                ImageView cover = new ImageView(a);
                cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
                cover.setTag(f.cover.key());
                coverBox.addView(cover, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
                RowHolder h = new RowHolder();
                h.item = f.cover; h.thumb = cover; h.row = coverBox;
                loadThumb(h);
            }
            row.addView(coverBox);
            row.addView(Ui.hSpacer(a, 16));
            LinearLayout texts = Ui.column(a);
            texts.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView name = Ui.text(a, f.name, 16, p.text, false);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(name);
            String subText = String.valueOf(f.count())
                + (f.path == null || f.path.trim().isEmpty()
                    ? "" : "  \u00B7  " + f.path.trim());
            TextView sub = Ui.text(a, subText, 13, p.muted, false);
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            sub.setPadding(0, Ui.dp(a, 3), 0, 0);
            texts.addView(sub);
            row.addView(texts);
            row.addView(Ui.icon(a, "chevron", 20, p.muted));
            row.setContentDescription("Folder " + f.name + ", "
                + f.count() + " files");
            row.setClickable(true);
            row.setOnClickListener(v -> {
                a.hapticTick(v);
                bucketFilter = f.key;
                bucketFilterLabel = f.name;
                listDirection = -1;
                tab = TAB_RECENT;
                paintPickerTabs();
                renderList(true);
            });
            return row;
        }


        /** Pad an incomplete row with invisible equal cells.
         *  Without this a 2-item date section stretched its two
         *  weighted cells across the whole width (huge audio
         *  cells in the user screenshot). Pads are tagged so a
         *  later page can reclaim the row instead of duplicating. */
        private void padGridRow(int cols) {
            if (gridRow == null || gridCount <= 0
                    || gridCount >= cols) return;
            for (int i = gridCount; i < cols; i++) {
                View empty = new View(a);
                empty.setTag("grid-pad");
                LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(0, cellHeight(), 1f);
                lp.setMargins(0, 0, Ui.dp(a, browse
                    ? (i >= cols - 1 ? 0 : 2) : 8), 0);
                empty.setLayoutParams(lp);
                gridRow.addView(empty);
            }
            gridCount = cols;
        }

        /** Browse: date sections + 4 columns. Picker: clean 3 columns.
         *  Lag fix (v1.14.6): building a full 120-cell page of
         *  heavy cells (drawables, ripples, icons, thumbnail
         *  lookups) in one main-thread pass made All <-> Folder
         *  switches feel laggy. Now the first screenful builds
         *  synchronously and the rest of the page follows in
         *  small posted chunks; a new render cancels pending
         *  chunks by generation, so stale cells never land. */
        private void appendRows() {
            appendRows(false);
        }

        private void appendRows(boolean afterTransition) {
            renderItems = visible;
            chunkTarget = Math.min(renderItems.size(),
                Math.max(rendered + PAGE, restoreRendered));
            // Light first screenful: building 36 heavy cells
            // before the first frame made the switch blank/laggy.
            appendChunk(browse ? 16 : 18);
            if (rendered < chunkTarget) {
                final int gen = renderGen;
                Runnable chunk = new Runnable() {
                    @Override public void run() {
                        if (gen != renderGen) return;
                        appendChunk(24);
                        if (rendered < chunkTarget) {
                            pendingChunk = this;
                            main.postDelayed(this, 16);
                        } else {
                            pendingChunk = null;
                        }
                    }
                };
                pendingChunk = chunk;
                // Chunks never interleave with the slide: they
                // join after it ends (show-more passes false and
                // fills immediately).
                main.postDelayed(chunk, afterTransition
                    ? Logic.LIST_CHUNK_DELAY_MS : 16);
            }
        }

        private void appendChunk(int limit) {
            int childCount = listCol.getChildCount();
            if (childCount > 0) {
                View last = listCol.getChildAt(childCount - 1);
                if ("show-more".equals(last.getTag())) {
                    listCol.removeView(last);
                }
            }
            int end = Math.min(chunkTarget, rendered + limit);
            int cols = browse ? 4 : 3;
            if (gridRow != null) {
                for (int i = gridRow.getChildCount() - 1; i >= 0; i--) {
                    if ("grid-pad".equals(
                            gridRow.getChildAt(i).getTag())) {
                        gridRow.removeViewAt(i);
                        gridCount--;
                    }
                }
            }
            for (int i = rendered; i < end; i++) {
                Item item = renderItems.get(i);
                if (browse && sort == 0) {
                    long offset = java.util.TimeZone.getDefault()
                        .getOffset(item.dateMs);
                    long day = Logic.galleryDayKey(item.dateMs, offset);
                    if (day != lastDayKey) {
                        padGridRow(cols);
                        lastDayKey = day;
                        gridRow = null;
                        gridCount = 0;
                        long today = Logic.galleryDayKey(
                            System.currentTimeMillis(),
                            java.util.TimeZone.getDefault()
                                .getOffset(System.currentTimeMillis()));
                        String fmt = new java.text.SimpleDateFormat(
                            "d MMM", Locale.US)
                            .format(new java.util.Date(item.dateMs));
                        LinearLayout headRow = Ui.row(a);
                        headRow.setGravity(Gravity.CENTER_VERTICAL);
                        headRow.setPadding(Ui.dp(a, 16), Ui.dp(a, 16),
                            Ui.dp(a, 16), Ui.dp(a, 8));
                        final long sectionDay = day;
                        Ui.CheckCircleView circle =
                            new Ui.CheckCircleView(a, p);
                        LinearLayout.LayoutParams circleLp = Ui.lp(
                            Ui.dp(a, 24), Ui.dp(a, 24));
                        circleLp.setMargins(0, 0, Ui.dp(a, 10), 0);
                        circle.setLayoutParams(circleLp);
                        circle.setContentDescription(
                            "Select this section");
                        circle.setClickable(true);
                        Ui.ripple(circle, p, 999);
                        circle.setVisibility(selectMode
                                || hasSelection()
                            ? View.VISIBLE : View.GONE);
                        circle.setOnClickListener(v -> {
                            a.hapticTick(v);
                            java.util.List<Item> sec =
                                new ArrayList<>();
                            for (Item it : visible) {
                                long d = Logic.galleryDayKey(
                                    it.dateMs,
                                    java.util.TimeZone.getDefault()
                                        .getOffset(it.dateMs));
                                if (d == sectionDay) sec.add(it);
                            }
                            boolean allSel = !sec.isEmpty();
                            for (Item it : sec) {
                                if (!selected.containsKey(it.key()))
                                    allSel = false;
                            }
                            for (Item it : sec) {
                                if (allSel) selected.remove(it.key());
                                else setItemSelected(it, true);
                            }
                            repaintAllRows();
                            paintSelectionBar();
                        });
                        sectionCircles.put(day, circle);
                        headRow.addView(circle);
                        TextView head = Ui.text(a,
                            Logic.galleryDateLabel(day, today, fmt),
                            17, p.text, true);
                        head.setPadding(0, 0, 0, 0);
                        headRow.addView(head);
                        listCol.addView(headRow);
                        paintSectionCircles();
                    }
                }
                if (browse && Logic.filesViewIsList(viewChoice)) {
                    listCol.addView(fileListRow(item));
                    continue;
                }
                if (gridRow == null || gridCount >= cols) {
                    gridRow = Ui.row(a);
                    gridRow.setPadding(browse ? 0 : Ui.dp(a, 14), 0,
                        browse ? 0 : Ui.dp(a, 6),
                        Ui.dp(a, browse ? 2 : 10));
                    listCol.addView(gridRow);
                    gridCount = 0;
                }
                gridRow.addView(itemCell(item));
                gridCount++;
            }
            // Always pad the current row: consistent columns at
            // every section end and while more pages remain.
            padGridRow(cols);
            rendered = end;
            if (rendered < renderItems.size()
                    && rendered >= chunkTarget) {
                int more = renderItems.size() - rendered;
                TextView button = Ui.tonalButtonFull(a, p,
                    "Show more (" + more + " more)",
                    v -> appendRows());
                button.setTag("show-more");
                LinearLayout.LayoutParams lp = Ui.lp(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Ui.dp(a, 54));
                lp.setMargins(Ui.dp(a, 16), Ui.dp(a, 8),
                    Ui.dp(a, 16), Ui.dp(a, 10));
                button.setLayoutParams(lp);
                listCol.addView(button);
            }
            if (rendered >= chunkTarget) {
                restoreRendered = 0;
                applyPendingRestore();
            }
            paintFastScroller();
        }

        private int cellHeight() {
            int w = a.getResources().getDisplayMetrics().widthPixels;
            if (!browse) {
                int cellW = (w - Ui.dp(a, 20)) / 3;
                return Math.round(cellW * 0.74f) + Ui.dp(a, 42);
            }
            return Math.max(Ui.dp(a, 72), (w - Ui.dp(a, 6)) / 4);
        }


        /** Picker cell: thumbnail, duration, filename below (2 lines),
         *  check overlay when selected. Reference Select Files. */
        private View pickerCell(Item item) {
            RowHolder holder = new RowHolder();
            holder.item = item;
            LinearLayout cell = Ui.column(a);
            holder.row = cell;
            LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(0, cellHeight(), 1f);
            lp.setMargins(0, 0, Ui.dp(a, 8), 0);
            cell.setLayoutParams(lp);
            cell.setClickable(true);
            cell.setLongClickable(true);
            Ui.pressable(cell);
            cell.setOnClickListener(v -> toggleSelect(holder));
            cell.setOnLongClickListener(v -> {
                a.hapticTick(v); showPreview(item); return true;
            });
            int w = a.getResources().getDisplayMetrics().widthPixels;
            int thumbH = Math.round(((w - Ui.dp(a, 20)) / 3) * 0.74f);
            FrameLayout thumbBox = new FrameLayout(a);
            thumbBox.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, thumbH));
            thumbBox.setBackground(Ui.tintSurface(a, p,
                item.audio ? Ui.iconColorFor("music")
                : item.image ? Ui.iconColorFor("image")
                           : Ui.iconColorFor("video"), 10));
            thumbBox.setClipToOutline(true);
            thumbBox.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View view,
                        Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(),
                        view.getHeight(), Ui.dp(a, 10));
                }
            });
            Ui.IconView ph = Ui.icon(a,
                item.audio ? "music"
                : item.image ? "image" : "video", 30,
                item.audio ? Ui.iconColorFor("music")
                : item.image ? Ui.iconColorFor("image")
                           : Ui.iconColorFor("video"));
            thumbBox.addView(ph, new FrameLayout.LayoutParams(
                Ui.dp(a, 30), Ui.dp(a, 30), Gravity.CENTER));
            ImageView thumb = new ImageView(a);
            holder.thumb = thumb;
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setTag(item.key());
            thumbBox.addView(thumb, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            if (item.durationMs > 0) {
                TextView dur = Ui.text(a,
                    (item.audio ? "" : "\u25B6 ")
                        + Logic.formatDuration(item.durationMs),
                    11, Color.WHITE, true);
                dur.setBackground(Ui.solid(a, 0x99000000, 6));
                dur.setPadding(Ui.dp(a, 5), Ui.dp(a, 1),
                    Ui.dp(a, 5), Ui.dp(a, 1));
                FrameLayout.LayoutParams dLp =
                    new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.BOTTOM | Gravity.START);
                dLp.setMargins(Ui.dp(a, 5), 0, 0, Ui.dp(a, 5));
                thumbBox.addView(dur, dLp);
            }
            View overlay = new View(a);
            holder.selOverlay = overlay;
            GradientDrawable od = new GradientDrawable();
            od.setColor(0x22000000);
            od.setCornerRadius(Ui.dp(a, 10));
            od.setStroke(Ui.dp(a, 3), Ui.ACCENT);
            overlay.setBackground(od);
            overlay.setVisibility(View.GONE);
            thumbBox.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            TextView badge = Ui.text(a, "", 11, Color.WHITE, true);
            holder.badge = badge;
            badge.setGravity(Gravity.CENTER);
            FrameLayout.LayoutParams bLp = new FrameLayout.LayoutParams(
                Ui.dp(a, 22), Ui.dp(a, 22), Gravity.TOP | Gravity.END);
            bLp.setMargins(0, Ui.dp(a, 5), Ui.dp(a, 5), 0);
            badge.setLayoutParams(bLp);
            thumbBox.addView(badge);
            cell.addView(thumbBox);
            TextView name = Ui.text(a, item.name, 12.5f, p.text, false);
            name.setMaxLines(2);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setPadding(0, Ui.dp(a, 6), 0, 0);
            name.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 36)));
            cell.addView(name);
            holders.put(item.key(), holder);
            registerDragTarget(cell, item.key(), item, null);
            paintRow(holder);
            loadThumb(holder);
            return cell;
        }

        /** List view file row: thumb, name, date and size. */
        private View fileListRow(Item item) {
            RowHolder holder = new RowHolder();
            holder.item = item;
            LinearLayout wrap = Ui.column(a);
            wrap.setLayoutParams(Ui.matchWrap());
            wrap.setPadding(Ui.dp(a, 8), 0, Ui.dp(a, 8), 0);
            LinearLayout row = Ui.row(a);
            row.setTag("fileRow");
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(a, 8), Ui.dp(a, 10),
                Ui.dp(a, 8), Ui.dp(a, 10));
            Ui.CheckCircleView circle =
                new Ui.CheckCircleView(a, p);
            LinearLayout.LayoutParams circleLp = Ui.lp(
                Ui.dp(a, 26), Ui.dp(a, 26));
            circleLp.setMargins(0, 0, Ui.dp(a, 12), 0);
            circle.setLayoutParams(circleLp);
            holder.check = circle;
            holder.badge = Ui.text(a, "", 11, Color.WHITE, true);
            row.addView(circle);
            FrameLayout thumbBox = new FrameLayout(a);
            thumbBox.setLayoutParams(Ui.lp(Ui.dp(a, 52),
                Ui.dp(a, 52)));
            thumbBox.setBackground(Ui.tintSurface(a, p,
                item.audio ? 0xFF8B5CF6
                    : item.image ? Ui.SELECTION_BLUE : 0xFF2F7CF6, 12));
            thumbBox.setClipToOutline(true);
            thumbBox.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View view,
                        Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(),
                        view.getHeight(), Ui.dp(a, 12));
                }
            });
            thumbBox.addView(Ui.icon(a,
                item.audio ? "music"
                    : item.image ? "imageLine" : "videoLine",
                24, item.audio ? 0xFF8B5CF6
                    : item.image ? Ui.SELECTION_BLUE : 0xFF2F7CF6),
                new FrameLayout.LayoutParams(Ui.dp(a, 24),
                    Ui.dp(a, 24), Gravity.CENTER));
            ImageView thumb = new ImageView(a);
            holder.thumb = thumb;
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setTag(item.key());
            thumbBox.addView(thumb, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            View overlay = new View(a);
            holder.selOverlay = overlay;
            GradientDrawable od = new GradientDrawable();
            od.setColor(0x22000000);
            od.setCornerRadius(Ui.dp(a, 12));
            od.setStroke(Ui.dp(a, 3), Ui.SELECTION_BLUE);
            overlay.setBackground(od);
            overlay.setVisibility(View.GONE);
            thumbBox.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            row.addView(thumbBox);
            row.addView(Ui.hSpacer(a, 14));
            LinearLayout texts = Ui.column(a);
            texts.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView name = Ui.text(a, item.name, 15.5f,
                p.text, false);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(name);
            String sub = viewChoice == 3
                ? folderDateLabel(item.dateMs)
                    + " \u00B7 " + Logic.formatBytes(item.sizeBytes)
                    + (item.durationMs > 0
                        ? " \u00B7 "
                            + Logic.formatDuration(item.durationMs)
                        : "")
                    + (item.width > 0 && item.height > 0
                        ? " \u00B7 " + item.width + "x" + item.height
                        : "")
                    + " \u00B7 " + (item.relPath == null
                        ? "" : item.relPath)
                : folderDateLabel(item.dateMs)
                    + " \u00B7 " + Logic.formatBytes(item.sizeBytes);
            TextView subText = Ui.text(a, sub, 13, p.muted,
                false);
            subText.setSingleLine(true);
            subText.setPadding(0, Ui.dp(a, 4), 0, 0);
            texts.addView(subText);
            row.addView(texts);
            holder.row = row;
            row.setClickable(true);
            row.setLongClickable(true);
            Ui.ripple(row, p, 14);
            Ui.pressable(row);
            row.setOnClickListener(v -> {
                if (!hasSelection() && !selectMode) {
                    a.hapticTick(v);
                    showPreview(item);
                } else {
                    toggleSelect(holder);
                }
            });
            row.setOnLongClickListener(v -> {
                a.hapticTick(v);
                if (!selected.containsKey(item.key())) {
                    toggleSelect(holder);
                }
                beginDragSelect(item.key(),
                    selected.containsKey(item.key()));
                return true;
            });
            wrap.addView(row);
            View divider = new View(a);
            divider.setBackgroundColor(p.cardBorder);
            LinearLayout.LayoutParams dLp = Ui.lp(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.max(1, Ui.dp(a, 1)));
            dLp.setMargins(Ui.dp(a, 96), 0, Ui.dp(a, 8), 0);
            divider.setLayoutParams(dLp);
            wrap.addView(divider);
            holders.put(item.key(), holder);
            registerDragTarget(row, item.key(), item, null);
            paintRow(holder);
            loadThumb(holder);
            return wrap;
        }

        private View itemCell(Item item) {
            if (!browse) return pickerCell(item);
            RowHolder holder = new RowHolder();
            holder.item = item;
            FrameLayout cell = new FrameLayout(a);
            holder.row = cell;
            LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(0, cellHeight(), 1f);
            // Gap only BETWEEN cells: last column touches the
            // right edge, first touches the left (v1.14.30).
            lp.setMargins(0, 0,
                Ui.dp(a, gridCount >= 3 ? 0 : 2), 0);
            cell.setLayoutParams(lp);
            cell.setBackground(Ui.solid(a,
                item.audio ? (p.dark ? 0xFF232842 : 0xFFEEF0F6)
                           : p.chip, 0));
            cell.setClickable(true);
            cell.setLongClickable(true);
            Ui.foregroundRipple(cell, 0);
            cell.setOnClickListener(v -> {
                if (browse && !hasSelection()
                        && !selectMode) {
                    a.hapticTick(v);
                    showPreview(item);
                } else {
                    toggleSelect(holder);
                }
            });
            cell.setOnLongClickListener(v -> {
                a.hapticTick(v);
                if (browse) {
                    if (!selected.containsKey(item.key())) {
                        toggleSelect(holder);
                    }
                    beginDragSelect(item.key(),
                        selected.containsKey(item.key()));
                } else {
                    showPreview(item);
                }
                return true;
            });

            Ui.IconView placeholder = Ui.icon(a,
                item.audio ? "audio"
                : item.image ? "image" : "play", 30, p.muted);
            FrameLayout.LayoutParams phLp = new FrameLayout.LayoutParams(
                Ui.dp(a, 30), Ui.dp(a, 30), Gravity.CENTER);
            if (item.audio) phLp.bottomMargin = Ui.dp(a, 22);
            cell.addView(placeholder, phLp);

            ImageView thumb = new ImageView(a);
            holder.thumb = thumb;
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setTag(item.key());
            cell.addView(thumb, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

            if (item.audio || item.image) {
                // Gallery-clean cell (owner screenshots): the
                // filename never covers the image in two bold
                // lines. One small line on a subtle bottom
                // gradient, readable in both themes.
                TextView name = Ui.text(a, item.name, 10,
                    Color.WHITE, false);
                name.setTag("cellName");
                name.setSingleLine(true);
                name.setEllipsize(TextUtils.TruncateAt.END);
                GradientDrawable scrim = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0x00000000, 0x99000000});
                name.setBackground(scrim);
                name.setPadding(Ui.dp(a, 6), Ui.dp(a, 12),
                    Ui.dp(a, 6), Ui.dp(a, 4));
                FrameLayout.LayoutParams nLp =
                    new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.BOTTOM);
                cell.addView(name, nLp);
            }
            if (item.durationMs > 0) {
                TextView dur = Ui.text(a,
                    (item.audio ? "" : "\u25B6 ")
                        + Logic.formatDuration(item.durationMs),
                    10.5f, Color.WHITE, true);
                dur.setGravity(Gravity.CENTER);
                dur.setBackground(Ui.solid(a, 0x99000000, 6));
                dur.setPadding(Ui.dp(a, 5), Ui.dp(a, 1),
                    Ui.dp(a, 5), Ui.dp(a, 1));
                FrameLayout.LayoutParams durLp =
                    new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.BOTTOM | Gravity.START);
                durLp.setMargins(Ui.dp(a, 5), 0, 0,
                    Ui.dp(a, item.audio ? 26 : 5));
                cell.addView(dur, durLp);
            }
            // Selected overlay: blue inset border + soft dim
            // in browse (Samsung circle-check family).
            View overlay = new View(a);
            holder.selOverlay = overlay;
            GradientDrawable od = new GradientDrawable();
            od.setColor(0x22000000);
            od.setStroke(Ui.dp(a, 3), Ui.SELECTION_BLUE);
            overlay.setBackground(od);
            overlay.setVisibility(View.GONE);
            cell.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

            TextView badge = Ui.text(a, "", 11, Color.WHITE, true);
            holder.badge = badge;
            badge.setGravity(Gravity.CENTER);
            FrameLayout.LayoutParams bLp = new FrameLayout.LayoutParams(
                Ui.dp(a, 22), Ui.dp(a, 22),
                Gravity.TOP | Gravity.START);
            bLp.setMargins(Ui.dp(a, 6), Ui.dp(a, 6), 0, 0);
            badge.setLayoutParams(bLp);
            badge.setVisibility(View.GONE);
            cell.addView(badge);

            holders.put(item.key(), holder);
            registerDragTarget(cell, item.key(), item, null);
            paintRow(holder);
            loadThumb(holder);
            return cell;
        }

        private String metaLine(Item item) {
            // Step 31 picker facts: size, duration,
            // dimensions, real bitrate, then folder.
            StringBuilder sb = new StringBuilder();
            sb.append(item.audio ? "Audio"
                : item.image ? "Image" : "Video");
            String facts = Logic.pickerFactLine(
                item.sizeBytes, item.durationMs,
                item.width, item.height);
            if (!facts.isEmpty()) {
                sb.append(" \u00B7 ").append(facts);
            }
            if (item.bucket != null && !item.bucket.isEmpty()) {
                sb.append(" \u00B7 ").append(item.bucket);
            }
            return sb.toString();
        }

        /** Repaint one cell in place. Never rebuilds the grid. */
        private void paintRow(RowHolder holder) {
            int order = selectionOrder(holder.item.key());
            boolean isSelected = order > 0;
            holder.row.setSelected(isSelected);
            holder.row.setContentDescription(holder.item.name + ", "
                + metaLine(holder.item)
                + (isSelected
                    ? ", selected " + order + " of " + selectionCount()
                    : ", not selected"));
            holder.selOverlay.setVisibility(
                isSelected ? View.VISIBLE : View.GONE);
            if (holder.check != null) {
                holder.check.setVisibility(selectMode || hasSelection()
                    ? View.VISIBLE : View.GONE);
                paintCircle(holder.check, isSelected);
                paintRowHighlight(holder.row);
                return;
            }
            if (isSelected) {
                boolean was = holder.badge.getVisibility()
                    == View.VISIBLE
                    && "\u2713".equals(holder.badge.getText()
                        .toString());
                holder.badge.setVisibility(View.VISIBLE);
                holder.badge.setBackground(Ui.solid(a,
                    browse ? Ui.SELECTION_BLUE : Ui.ACCENT, 999));
                holder.badge.setText("\u2713");
                holder.badge.setTextColor(Color.WHITE);
                // v1.14.42: tick badge appears at full
                // size instantly, no scale ghost.
                holder.badge.animate().cancel();
                holder.badge.setScaleX(1f);
                holder.badge.setScaleY(1f);
            } else if (!browse || selectMode || hasSelection()) {
                holder.badge.setVisibility(View.VISIBLE);
                holder.badge.setText("");
                GradientDrawable ring = new GradientDrawable();
                ring.setColor(0x33000000);
                ring.setCornerRadius(Ui.dp(a, 999));
                ring.setStroke(Math.max(1, Ui.dp(a, 1)), Color.WHITE);
                holder.badge.setBackground(ring);
            } else {
                holder.badge.setVisibility(View.GONE);
                holder.badge.setText("");
            }
        }

        private int selectionOrder(String key) {
            int order = 1;
            for (String k : selected.keySet()) {
                if (k.equals(key)) return order;
                order++;
            }
            return 0;
        }

        private void repaintAllRows() {
            for (RowHolder holder : holders.values()) {
                paintRow(holder);
            }
        }

        private void toggleSelect(RowHolder holder) {
            a.hapticTick(holder.row);
            toggleSelectItem(holder.item);
        }

        private void toggleSelectItem(Item item) {
            if (selected.remove(item.key()) == null) {
                if (!multi) clearSelectionState();
                setItemSelected(item, true);
            }
            // Order numbers can shift for other rows; repaint the
            // rendered rows in place (backgrounds/badges only).
            repaintAllRows();
            paintSelectionBar();
        }

        // -------------------------------------------------- thumbnail

        private void loadThumb(RowHolder holder) {
            Item item = holder.item;
            // Size+date in the key: a cover added later (Cover
            // tool) changes both, so stale artwork never wins
            // over a real new cover.
            String key = "fm|" + item.key() + "|"
                + item.sizeBytes + "|" + item.dateMs;
            Bitmap cached = THUMB_CACHE.get(key);
            if (cached != null && !cached.isRecycled()) {
                holder.thumb.setImageBitmap(cached);
                return;
            }
            // v1.14.37: the app's own premium artwork shows at
            // once (no grey speaker flash); a real cover, when
            // the file has one, replaces it below.
            holder.thumb.setImageBitmap(Artwork.forFile(
                item.name,
                item.audio ? "audio"
                    : item.image ? "image" : "video",
                Ui.dp(a, 168)));
            Runnable work = () -> {
                // Step 31: disk cache first (background),
                // then the real thumbnail; fresh thumbs are
                // written back so the next open is instant.
                Bitmap bmp = MediaRepository.thumbFromDisk(a,
                    key);
                if (bmp == null) {
                    bmp = loadBitmap(item);
                    if (bmp != null) {
                        MediaRepository.thumbToDisk(a, key,
                            bmp);
                    }
                }
                if (bmp == null) {
                    // No cover of its own: the artwork stays,
                    // cached so scrolling never re-reads the
                    // file hunting for a picture it lacks.
                    THUMB_CACHE.put(key, Artwork.forFile(
                        item.name,
                        item.audio ? "audio"
                            : item.image ? "image" : "video",
                        Ui.dp(a, 168)));
                    return;
                }
                THUMB_CACHE.put(key, bmp);
                final Bitmap shown = bmp;
                main.post(() -> {
                    if (item.key().equals(holder.thumb.getTag())
                            && holder.thumb.isAttachedToWindow()) {
                        holder.thumb.setImageBitmap(shown);
                    }
                });
            };
            try {
                a.thumbExecutor.execute(work);
            } catch (Exception ignored) {
                // Placeholder icon stays; never crash for a thumb.
            }
        }

        @SuppressWarnings("deprecation") // pre-29 fallback only
        private Bitmap loadBitmap(Item item) {
            if (Build.VERSION.SDK_INT >= 29) {
                try {
                    return a.getContentResolver().loadThumbnail(
                        item.uri,
                        new Size(Ui.dp(a, 168), Ui.dp(a, 168)),
                        null);
                } catch (Exception ignored) {
                    // v1.14.9: thumbnailer refusal is not proof
                    // the file has no picture. Direct sampled
                    // decode / retriever frame before giving up;
                    // placeholder icon only on real failure.
                    return Store.thumbnail(a, item.uri);
                }
            }
            if (!item.audio) {
                try {
                    return MediaStore.Video.Thumbnails.getThumbnail(
                        a.getContentResolver(), item.id,
                        MediaStore.Video.Thumbnails.MINI_KIND, null);
                } catch (Exception ignored) {
                    return null;
                }
            }
            MediaMetadataRetriever r = new MediaMetadataRetriever();
            try {
                r.setDataSource(a, item.uri);
                byte[] art = r.getEmbeddedPicture();
                if (art == null) return null;
                BitmapFactory.Options bounds =
                    new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(art, 0, art.length,
                    bounds);
                int sample = 1;
                while (Math.max(bounds.outWidth, bounds.outHeight)
                        / (sample * 2) >= 256) {
                    sample *= 2;
                }
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = sample;
                return BitmapFactory.decodeByteArray(
                    art, 0, art.length, opts);
            } catch (Exception ignored) {
                return null;
            } finally {
                try { r.release(); } catch (Exception ignored) {}
            }
        }

        // ----------------------------------------------------- states

        private void showLimitedState() {
            LinearLayout state = stateShell("folder",
                "Limited access",
                "Only the photos and videos you selected are shown. "
                    + "Allow all to see your full library, or use "
                    + "the Device option at the top.");
            state.addView(Ui.primaryButton(a, "Allow all",
                v -> requestPermissions(true)));
            state.addView(Ui.spacer(a, 10));
            LinearLayout row = Ui.row(a);
            TextView picker = Ui.tonalButtonFull(a, p,
                "Use device files", v -> openSystemPicker());
            picker.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(a, 54), 1f));
            row.addView(picker);
            row.addView(Ui.hSpacer(a, 10));
            TextView refresh = Ui.tonalButtonFull(a, p, "Refresh",
                v -> loadData());
            refresh.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(a, 54), 1f));
            row.addView(refresh);
            state.addView(row);
            listCol.addView(state);
        }

        private void showPermissionState() {
            boolean permanent = permanentlyDenied();
            LinearLayout state = stateShell("lock",
                "Allow media access",
                "Zyro needs permission to show your "
                    + (kind == KIND_AUDIO ? "audio files"
                        : kind == KIND_VIDEO ? "videos"
                        : kind == KIND_IMAGE ? "images" : "media")
                    + " here. You can also use the Device option "
                    + "at the top, no permission needed.");
            TextView primary = Ui.primaryButton(a,
                permanent ? "Open Settings" : "Allow access",
                v -> {
                    if (permanent) openAppSettings();
                    else requestPermissions();
                });
            state.addView(primary);
            state.addView(Ui.spacer(a, 10));
            LinearLayout row = Ui.row(a);
            TextView picker = Ui.tonalButtonFull(a, p,
                "Use device files", v -> openSystemPicker());
            picker.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(a, 54), 1f));
            row.addView(picker);
            row.addView(Ui.hSpacer(a, 10));
            TextView refresh = Ui.tonalButtonFull(a, p, "Refresh",
                v -> loadData());
            refresh.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(a, 54), 1f));
            row.addView(refresh);
            state.addView(row);
            listCol.addView(state);
        }

        private LinearLayout stateShell(String icon, String heading,
                                        String body) {
            LinearLayout state = Ui.column(a);
            state.setGravity(Gravity.CENTER_HORIZONTAL);
            state.setPadding(Ui.dp(a, 8), Ui.dp(a, 36),
                Ui.dp(a, 8), Ui.dp(a, 24));
            state.setLayoutParams(Ui.matchWrap());
            FrameLayout tile = Ui.iconTile2(a, p, icon, 64);
            LinearLayout.LayoutParams tileLp = Ui.lp(
                Ui.dp(a, 64), Ui.dp(a, 64));
            tileLp.gravity = Gravity.CENTER_HORIZONTAL;
            tile.setLayoutParams(tileLp);
            state.addView(tile);
            state.addView(Ui.spacer(a, 16));
            TextView titleView = Ui.text(a, heading, 17, p.text, true);
            titleView.setGravity(Gravity.CENTER);
            state.addView(titleView);
            state.addView(Ui.spacer(a, 8));
            TextView bodyView = Ui.text(a, body, 13.5f, p.muted,
                false);
            bodyView.setGravity(Gravity.CENTER);
            state.addView(bodyView);
            state.addView(Ui.spacer(a, 20));
            return state;
        }

        private void showState(String icon, String heading,
                               String body, String actionLabel,
                               Runnable action) {
            holders.clear();
            listCol.removeAllViews();
            listCol.setPadding(Ui.dp(a, 16), Ui.dp(a, 4),
                Ui.dp(a, 16), Ui.dp(a, 18));
            LinearLayout state = stateShell(icon, heading, body);
            if (actionLabel != null && action != null) {
                state.addView(Ui.primaryButton(a, actionLabel,
                    v -> action.run()));
                state.addView(Ui.spacer(a, 10));
                state.addView(Ui.tonalButtonFull(a, p,
                    "Use device files", v -> openSystemPicker()));
            }
            listCol.addView(state);
        }

        // ---------------------------------------------------- preview

        private Dialog previewDialog(Item item, View content) {
            Dialog dialog = new Dialog(a);
            dialog.setCancelable(true);
            dialog.setCanceledOnTouchOutside(true);
            LinearLayout sheet = Ui.column(a);
            previewSheet = sheet;
            sheet.setBackground(Ui.sheetSurface(a, p));
            sheet.setPadding(Ui.dp(a, 18), Ui.dp(a, 18),
                Ui.dp(a, 18), Ui.dp(a, 16));
            TextView name = Ui.text(a, item.name, 16, p.text, true);
            name.setMaxLines(2);
            name.setEllipsize(TextUtils.TruncateAt.END);
            sheet.addView(name);
            TextView meta = Ui.text(a, metaLine(item), 12.5f,
                p.muted, false);
            meta.setPadding(0, Ui.dp(a, 4), 0, Ui.dp(a, 14));
            sheet.addView(meta);
            sheet.addView(content);
            sheet.addView(Ui.spacer(a, 16));

            // Icon-only compact toolbar, no big text buttons.
            LinearLayout buttons = Ui.row(a);
            buttons.setGravity(Gravity.END);
            buttons.addView(Ui.iconAction(a, p, "x", "Close",
                p.muted, v -> dialog.dismiss()));
            buttons.addView(Ui.hSpacer(a, 10));
            buttons.addView(Ui.iconAction(a, p, "select",
                selected.containsKey(item.key())
                    ? "Selected" : "Select",
                Ui.iconColorFor("select"), v -> {
                    boolean wasSelected =
                        selected.containsKey(item.key());
                    toggleSelectItem(item);
                    if (!wasSelected) dialog.dismiss();
                }));
            sheet.addView(buttons);

            dialog.setContentView(sheet);
            Window window = dialog.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));
                int widthPx = a.getResources().getDisplayMetrics()
                    .widthPixels - Ui.dp(a, 40);
                window.setLayout(widthPx,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
                android.view.WindowManager.LayoutParams attrs =
                    window.getAttributes();
                attrs.windowAnimations = 0;
                window.setAttributes(attrs);
            }
            return dialog;
        }

        private void showPreviewDialog(Dialog dialog) {
            dialog.show();
            // Sheets: Material 3 fade-through scale .96.
            Ui.fadeThroughIn(previewSheet, a.motionEnabled());
        }

        private void showPreview(Item item) {
            if (item.audio && browse) {
                // v1.14.32: Manager audio opens the pro audio
                // player with the visible audio queue. The
                // picker keeps its mini sheet below.
                showProAudio(item);
            } else if (item.audio) {
                showAudioPreview(item);
            } else if (browse) {
                // Full Gallery viewer is ONLY for Manager
                // browse and Output Folder (owner scope,
                // v1.14.6). Tools/picker stay mini below.
                showGalleryPreview(item);
            } else {
                showMiniPreview(item);
            }
        }

        /** Pro audio player (v1.14.32) for Manager browse:
         *  queue is the visible audio list, tools are audio
         *  tools only. */
        private void showProAudio(Item item) {
            List<AudioPlayer.Track> tracks = new ArrayList<>();
            int start = 0;
            for (Item it : visible) {
                if (!it.audio) continue;
                if (it.key().equals(item.key())) {
                    start = tracks.size();
                }
                tracks.add(new AudioPlayer.Track(it.uri, it.name,
                    metaLine(it) + dateSuffix(it),
                    it.durationMs, it));
            }
            if (tracks.isEmpty()) {
                tracks.add(new AudioPlayer.Track(item.uri,
                    item.name, metaLine(item) + dateSuffix(item),
                    item.durationMs, item));
                start = 0;
            }
            AudioPlayer.show(a, tracks, start,
                new AudioPlayer.Host() {
                    @Override public List<GalleryViewer.ToolItem>
                            tools(AudioPlayer.Track t) {
                        Item it = (Item) t.ref;
                        return Screens.playerTools(a, "audio",
                            it.uri, it.name, it.sizeBytes,
                            it.durationMs);
                    }
                    @Override public List<GalleryViewer.ToolItem>
                            positionTools(AudioPlayer.Track t,
                                          long positionMs) {
                        Item it = (Item) t.ref;
                        return Screens.audioPositionTools(a,
                            it.uri, it.name, it.sizeBytes,
                            it.durationMs, positionMs);
                    }
                    @Override public void share(
                            AudioPlayer.Track t) {
                        shareOne((Item) t.ref);
                    }
                    @Override public void open(
                            AudioPlayer.Track t) {
                        openOne((Item) t.ref);
                    }
                });
        }

        private String dateSuffix(Item item) {
            if (item.dateMs <= 0) return "";
            return " \u00B7 " + new java.text.SimpleDateFormat(
                "d MMM yyyy", java.util.Locale.US)
                .format(new java.util.Date(item.dateMs));
        }

        /** Mini image viewer / mini video player for the
         *  tool file picker (owner scope v1.14.6): a clean
         *  premium dialog card, never the full-screen
         *  Gallery viewer. Select/Close in the toolbar. */
        private void showMiniPreview(Item item) {
            View content;
            if (item.image) {
                ImageView image = new ImageView(a);
                image.setScaleType(
                    ImageView.ScaleType.FIT_CENTER);
                image.setBackground(Ui.glass(a, p, 18));
                image.setClipToOutline(true);
                image.setOutlineProvider(new ViewOutlineProvider() {
                    @Override public void getOutline(View view,
                            Outline outline) {
                        outline.setRoundRect(0, 0, view.getWidth(),
                            view.getHeight(), Ui.dp(a, 18));
                    }
                });
                image.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Ui.dp(a, 320)));
                image.setContentDescription(item.name);
                content = image;
                try {
                    a.thumbExecutor.execute(() -> {
                        Bitmap bmp = null;
                        try {
                            if (Build.VERSION.SDK_INT >= 29) {
                                bmp = a.getContentResolver()
                                    .loadThumbnail(item.uri,
                                        new Size(Ui.dp(a, 900),
                                            Ui.dp(a, 900)), null);
                            }
                        } catch (Exception ignored) {}
                        if (bmp == null) bmp = loadBitmap(item);
                        if (bmp == null) return;
                        Bitmap shown = bmp;
                        main.post(() -> {
                            if (image.isAttachedToWindow()) {
                                image.setImageBitmap(shown);
                            }
                        });
                    });
                } catch (Exception ignored) {}
            } else {
                // Fresh mini player (not the cached tool
                // player, so tool playback is never stolen).
                content = new Ui.PlayerView(a, p, item.uri, 220);
            }
            showPreviewDialog(previewDialog(item, content));
        }

        /** Gallery-grade full-screen viewer (v1.14.6): ONLY
         *  Manager browse (and Output Folder in Screens).
         *  Image and video open on the black Gallery stage
         *  with filmstrip neighbours from the same visible
         *  list. Picker/tools use the mini preview above;
         *  audio keeps its mini player. */
        private void showGalleryPreview(Item item) {
            List<GalleryViewer.Entry> entries = new ArrayList<>();
            int startIndex = 0;
            for (Item it : visible) {
                if (it.audio) continue;
                if (it.key().equals(item.key())) {
                    startIndex = entries.size();
                }
                entries.add(new GalleryViewer.Entry(it.uri, it.name,
                    metaLine(it) + dateSuffix(it), !it.image,
                    it.durationMs, it));
            }
            if (entries.isEmpty()) {
                entries.add(new GalleryViewer.Entry(item.uri,
                    item.name, metaLine(item) + dateSuffix(item),
                    !item.image, item.durationMs, item));
                startIndex = 0;
            }
            GalleryViewer.show(a, entries, startIndex,
                new GalleryViewer.Host() {
                    @Override public Bitmap loadThumb(
                            GalleryViewer.Entry e) {
                        Bitmap bmp = loadBitmap((Item) e.ref);
                        return bmp != null ? bmp
                            : Artwork.forFile(e.name,
                                e.video ? "video" : "image", 192);
                    }
                    @Override public Bitmap loadFull(
                            GalleryViewer.Entry e) {
                        // v1.14.7 original quality: decode the
                        // real file full resolution, never a
                        // 1440dp thumbnail. Thumbnail only if
                        // the original cannot be decoded.
                        Item it = (Item) e.ref;
                        Bitmap original = GalleryViewer
                            .decodeOriginal(a, it.uri);
                        return original != null ? original
                            : loadBitmap(it);
                    }
                    @Override public void share(
                            GalleryViewer.Entry e) {
                        shareOne((Item) e.ref);
                    }
                    @Override public void open(
                            GalleryViewer.Entry e) {
                        openOne((Item) e.ref);
                    }
                    @Override public String toolLabel(
                            GalleryViewer.Entry e) {
                        return "Use in tool";
                    }
                    @Override public boolean useTool(
                            GalleryViewer.Entry e) {
                        Item it = (Item) e.ref;
                        if (it.image) {
                            a.compressImage(it.uri,
                                () -> a.showMain("Files"));
                        } else {
                            Screens.toolChooser(a, e.kind,
                                it.uri, it.name, it.sizeBytes,
                                it.durationMs);
                        }
                        return true;
                    }
                    @Override public List<GalleryViewer.ToolItem>
                            tools(GalleryViewer.Entry e) {
                        Item it = (Item) e.ref;
                        return Screens.playerTools(a, e.kind,
                            it.uri, it.name, it.sizeBytes,
                            it.durationMs);
                    }
                    @Override public List<GalleryViewer.ToolItem>
                            tools(GalleryViewer.Entry e,
                                  long positionMs) {
                        Item it = (Item) e.ref;
                        return Screens.playerTools(a, e.kind,
                            it.uri, it.name, it.sizeBytes,
                            it.durationMs, positionMs);
                    }
                    @Override public List<GalleryViewer.ToolItem>
                            positionTools(GalleryViewer.Entry e,
                                          long positionMs) {
                        Item it = (Item) e.ref;
                        return Screens.positionTools(a, e.kind,
                            it.uri, it.name, it.sizeBytes,
                            it.durationMs, positionMs);
                    }
                    @Override public boolean
                            supportsMakeSmaller() {
                        return true;
                    }
                    @Override public boolean makeSmaller(
                            GalleryViewer.Entry e,
                            long positionMs) {
                        Item it = (Item) e.ref;
                        Screens.openPlayerTool(a, "video",
                            "compressVideo", it.uri, it.name,
                            it.sizeBytes, it.durationMs,
                            positionMs);
                        return true;
                    }
                    @Override public boolean showDelete(
                            GalleryViewer.Entry e) {
                        return true;
                    }
                    @Override public void delete(
                            GalleryViewer.Entry e,
                            Runnable onDeleted) {
                        Item it = (Item) e.ref;
                        Screens.confirmDialog(a,
                            "Delete this file?",
                            "The file will be deleted from "
                                + "your phone.",
                            "Delete", () -> {
                                runFileWork(() -> {
                                    boolean done =
                                        MediaRepository
                                            .tryDelete(a,
                                                it.uri);
                                    main.post(() -> {
                                        if (done) {
                                            selected.remove(
                                                it.key());
                                            paintSelectionBar();
                                            repaintAllRows();
                                            a.toast("Deleted.");
                                            loadData();
                                            onDeleted.run();
                                            return;
                                        }
                                        List<Uri> uris =
                                            new ArrayList<>();
                                        uris.add(it.uri);
                                        withConsent(uris, true,
                                            grantedCount -> {
                                                selected.remove(
                                                    it.key());
                                                paintSelectionBar();
                                                repaintAllRows();
                                                a.toast("Deleted.");
                                                loadData();
                                                onDeleted.run();
                                            },
                                            () -> a.toast(
                                                "Delete cancelled. File kept."));
                                    });
                                });
                            });
                    }
                }, null);
        }

        private void shareOne(Item item) {
            try {
                Intent intent = new Intent(Intent.ACTION_SEND);
                intent.setType(mimeOf(item));
                intent.putExtra(Intent.EXTRA_STREAM, item.uri);
                intent.setClipData(android.content.ClipData
                    .newRawUri("file", item.uri));
                intent.addFlags(
                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
                a.startActivity(
                    Intent.createChooser(intent, "Share"));
            } catch (Exception e) {
                a.toast("Could not share that file.");
            }
        }

        private void openOne(Item item) {
            try {
                Intent intent = new Intent(Intent.ACTION_VIEW);
                intent.setDataAndType(item.uri, mimeOf(item));
                intent.addFlags(
                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
                a.startActivity(intent);
            } catch (Exception e) {
                a.toast("No player found.");
            }
        }

        private void showAudioPreview(Item item) {
            LinearLayout content = Ui.column(a);
            content.setBackground(Ui.glass(a, p, 18));
            content.setPadding(Ui.dp(a, 16), Ui.dp(a, 18),
                Ui.dp(a, 16), Ui.dp(a, 14));
            FrameLayout tile = Ui.iconTile2(a, p, "audio", 64);
            LinearLayout.LayoutParams tileLp = Ui.lp(
                Ui.dp(a, 64), Ui.dp(a, 64));
            tileLp.gravity = Gravity.CENTER_HORIZONTAL;
            tile.setLayoutParams(tileLp);
            content.addView(tile);
            content.addView(Ui.spacer(a, 14));
            SeekBar seek = new SeekBar(a);
            Ui.styleSeekBar(seek, p);
            seek.setMax(1000);
            seek.setEnabled(false);
            seek.setContentDescription("Seek");
            content.addView(seek);
            TextView time = Ui.text(a, "0:00 / "
                + Logic.formatDuration(item.durationMs),
                12.5f, p.muted, true);
            time.setGravity(Gravity.CENTER);
            time.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 10));
            content.addView(time);
            FrameLayout playBtn = Ui.iconAction(a, p, "play",
                "Play", Ui.iconColorFor("audio"), v -> {});
            LinearLayout.LayoutParams playLp = Ui.lp(
                Ui.dp(a, 56), Ui.dp(a, 56));
            playLp.gravity = Gravity.CENTER_HORIZONTAL;
            playBtn.setLayoutParams(playLp);
            content.addView(playBtn);

            Dialog dialog = previewDialog(item, content);

            // Step 30: picker mini preview runs on the same
            // AudioPlayerEngine as the pro player. It never
            // starts by itself; background pauses it through
            // PlaybackGuard and it never resumes alone.
            AudioPlayerEngine player = new AudioPlayerEngine(a);
            Ui.PlaybackGuard.register(player, () -> {
                player.pause();
                try {
                    ((Ui.IconView) playBtn.getChildAt(0))
                        .setIconName("play");
                    playBtn.setContentDescription("Play");
                } catch (Exception ignored) {}
            });
            boolean[] ready = {false};
            boolean[] seeking = {false};
            Runnable[] ticker = new Runnable[1];
            ticker[0] = () -> {
                if (!dialog.isShowing()) return;
                if (ready[0] && !seeking[0]) {
                    long pos = player.positionMs();
                    long dur = Math.max(1, player.durationMs());
                    seek.setProgress((int) (pos * 1000 / dur));
                    time.setText(Logic.formatDuration(pos)
                        + " / " + Logic.formatDuration(dur));
                }
                main.postDelayed(ticker[0], 400);
            };
            player.setListener(new AudioPlayerEngine.Listener() {
                @Override public void onBuffering(
                        boolean buffering) {
                    if (!buffering && player.durationMs() > 0) {
                        ready[0] = true;
                        seek.setEnabled(true);
                        time.setText("0:00 / "
                            + Logic.formatDuration(
                                player.durationMs()));
                    }
                }
                @Override public void onPlayingChanged(
                        boolean playing) {}
                @Override public void onTrackChanged(
                        int index, boolean auto) {}
                @Override public void onEnded() {
                    ((Ui.IconView) playBtn.getChildAt(0))
                        .setIconName("play");
                    playBtn.setContentDescription("Play");
                    seek.setProgress(0);
                    player.seekTo(0);
                }
                @Override public void onError(
                        String plainText) {
                    a.toast(plainText);
                }
            });
            playBtn.setOnClickListener(v -> {
                a.hapticTick(v);
                if (!ready[0]) return;
                Ui.IconView pi = (Ui.IconView) playBtn.getChildAt(0);
                if (player.isPlaying()) {
                    player.pause();
                    pi.setIconName("play");
                    playBtn.setContentDescription("Play");
                } else {
                    Ui.PlaybackGuard.claim(player);
                    player.play();
                    pi.setIconName("pause");
                    playBtn.setContentDescription("Pause");
                }
            });
            seek.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override public void onProgressChanged(
                            SeekBar bar, int progress,
                            boolean fromUser) {
                        if (fromUser && ready[0]) {
                            long dur = Math.max(1,
                                player.durationMs());
                            time.setText(Logic.formatDuration(
                                (long) progress * dur / 1000)
                                + " / "
                                + Logic.formatDuration(dur));
                        }
                    }
                    @Override public void onStartTrackingTouch(
                            SeekBar bar) { seeking[0] = true; }
                    @Override public void onStopTrackingTouch(
                            SeekBar bar) {
                        seeking[0] = false;
                        if (!ready[0]) return;
                        long dur = Math.max(1,
                            player.durationMs());
                        player.seekTo((long) bar.getProgress()
                            * dur / 1000);
                    }
                });
            java.util.List<android.net.Uri> one =
                new java.util.ArrayList<>();
            one.add(item.uri);
            player.setQueue(one, 0, false);
            dialog.setOnDismissListener(d -> {
                Ui.PlaybackGuard.unregister(player);
                main.removeCallbacks(ticker[0]);
                player.release();
            });
            showPreviewDialog(dialog);
            main.postDelayed(ticker[0], 400);
        }
    }
}
