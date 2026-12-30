package com.zyro.compress;

import android.app.Dialog;
import android.content.ContentUris;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * First-party video library picker. Uses MediaStore only after the
 * app already has video-library permission; the platform document
 * picker remains the permission-free fallback in MainActivity.
 */
final class MediaLibrary {
    private MediaLibrary() {}

    private static final class Item {
        final Uri uri;
        final String name;
        final long size;
        final long duration;
        final long modified;
        Item(Uri uri, String name, long size, long duration, long modified) {
            this.uri = uri; this.name = name; this.size = size;
            this.duration = duration; this.modified = modified;
        }
    }

    static void pickOne(MainActivity a, MainActivity.PickCallback callback) {
        show(a, false, selected -> {
            if (!selected.isEmpty()) callback.onPicked(selected.get(0));
        });
    }

    static void pickMany(MainActivity a, MainActivity.PickManyCallback callback) {
        show(a, true, selected -> {
            if (!selected.isEmpty()) callback.onPicked(selected);
        });
    }

    private interface SelectionCallback { void selected(List<Uri> uris); }

    private static void show(MainActivity a, boolean multi,
                             SelectionCallback callback) {
        if (a.pickerOpen) return;
        a.pickerOpen = true;
        final Dialog dialog = new Dialog(a);
        LinearLayout shell = Ui.column(a);
        shell.setPadding(Ui.dp(a, 18), Ui.dp(a, 16),
            Ui.dp(a, 18), Ui.dp(a, 14));
        shell.setBackground(Ui.sheetSurface(a, a.palette));

        LinearLayout heading = Ui.row(a);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.text(a, "Library", 22, a.palette.text, true);
        title.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        heading.addView(title);
        TextView close = Ui.tonalButton(a, a.palette, "Close", v -> dialog.dismiss());
        heading.addView(close);
        shell.addView(heading);
        shell.addView(Ui.spacer(a, 5));
        shell.addView(Ui.text(a, multi
            ? "Choose videos to process together"
            : "Choose a video for your tool",
            12.5f, a.palette.muted, false));
        shell.addView(Ui.spacer(a, 12));

        EditText search = new EditText(a);
        search.setSingleLine(true);
        search.setTextSize(14);
        search.setTextColor(a.palette.text);
        search.setHintTextColor(a.palette.muted);
        search.setHint("Search video names");
        search.setPadding(Ui.dp(a, 13), 0, Ui.dp(a, 13), 0);
        search.setBackground(Ui.glass(a, a.palette, 14));
        search.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 48)));
        shell.addView(search);
        shell.addView(Ui.spacer(a, 10));

        LinearLayout sortRow = Ui.row(a);
        sortRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView count = Ui.text(a, "Videos", 12.5f,
            a.palette.muted, true);
        count.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sortRow.addView(count);
        final String[] sort = {"Newest"};
        final Runnable[] refreshList = new Runnable[1];
        final TextView[] sortButtonHolder = new TextView[1];
        TextView sortButton = Ui.tonalButton(a, a.palette, "Newest", v -> {
            sort[0] = "Biggest".equals(sort[0]) ? "Name" :
                "Name".equals(sort[0]) ? "Longest" :
                "Longest".equals(sort[0]) ? "Newest" : "Biggest";
            sortButtonText(sortButtonHolder[0], sort[0]);
            if (refreshList[0] != null) refreshList[0].run();
        });
        sortButtonHolder[0] = sortButton;
        sortRow.addView(sortButton);
        shell.addView(sortRow);
        shell.addView(Ui.spacer(a, 8));

        ScrollView scroll = new ScrollView(a);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout list = Ui.column(a);
        scroll.addView(list);
        shell.addView(scroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout footer = Ui.row(a);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        TextView selectedLabel = Ui.text(a, multi ? "0 selected" : "Select one video",
            13, a.palette.text, true);
        selectedLabel.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        footer.addView(selectedLabel);
        TextView next = Ui.primaryButton(a, multi ? "Next" : "Use video", v -> {
            List<Uri> chosen = new ArrayList<>();
            if (multi) chosen.addAll(selected);
            else if (!selected.isEmpty()) chosen.add(selected.iterator().next());
            if (chosen.isEmpty()) {
                a.toast("Select a video first.");
                return;
            }
            dialog.dismiss();
            callback.selected(chosen);
        });
        next.setEnabled(false);
        footer.addView(next);
        shell.addView(Ui.spacer(a, 10));
        shell.addView(footer);

        final List<Item> all = new ArrayList<>();
        final Set<Uri> selected = new LinkedHashSet<>();
        final Runnable[] renderRef = new Runnable[1];
        renderRef[0] = () -> {
            list.removeAllViews();
            List<Item> visible = new ArrayList<>();
            String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            for (Item item : all) if (item.name.toLowerCase(Locale.ROOT).contains(q)) visible.add(item);
            final String mode = sort[0];
            Collections.sort(visible, (x, y) -> {
                if ("Biggest".equals(mode)) return Long.compare(y.size, x.size);
                if ("Longest".equals(mode)) return Long.compare(y.duration, x.duration);
                if ("Name".equals(mode)) return x.name.compareToIgnoreCase(y.name);
                return Long.compare(y.modified, x.modified);
            });
            count.setText(visible.size() + (visible.size() == 1 ? " video" : " videos"));
            if (visible.isEmpty()) {
                TextView empty = Ui.text(a, "No videos found",
                    14, a.palette.muted, false);
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(0, Ui.dp(a, 32), 0, Ui.dp(a, 32));
                list.addView(empty);
            }
            for (Item item : visible) {
                LinearLayout row = Ui.row(a);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Ui.dp(a, 9), Ui.dp(a, 9),
                    Ui.dp(a, 9), Ui.dp(a, 9));
                row.setBackground(Ui.glass(a, a.palette, 15));
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rp.bottomMargin = Ui.dp(a, 7);
                row.setLayoutParams(rp);
                android.widget.ImageView thumb = a.thumbView(item.uri, 58, 58);
                row.addView(thumb, Ui.lp(Ui.dp(a, 58), Ui.dp(a, 58)));
                row.addView(Ui.hSpacer(a, 11));
                LinearLayout copy = Ui.column(a);
                copy.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView name = Ui.text(a, item.name, 13.5f, a.palette.text, true);
                name.setMaxLines(2);
                name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                copy.addView(name);
                copy.addView(Ui.spacer(a, 3));
                copy.addView(Ui.text(a, duration(item.duration) + " · "
                    + Logic.formatBytes(item.size), 11.5f, a.palette.muted, false));
                row.addView(copy);
                boolean checked = selected.contains(item.uri);
                TextView tick = Ui.text(a, checked ? "✓" : "○", 23,
                    checked ? Ui.BLUE : a.palette.muted, true);
                tick.setGravity(Gravity.CENTER);
                row.addView(tick, Ui.lp(Ui.dp(a, 34), Ui.dp(a, 44)));
                row.setOnClickListener(v -> {
                    if (multi) {
                        if (!selected.add(item.uri)) selected.remove(item.uri);
                    } else {
                        selected.clear();
                        selected.add(item.uri);
                    }
                    selectedLabel.setText(multi ? selected.size() + " selected"
                        : selected.isEmpty() ? "Select one video" : "1 selected");
                    next.setEnabled(!selected.isEmpty());
                    renderRef[0].run();
                });
                list.addView(row);
            }
        };

        refreshList[0] = renderRef[0];
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
            @Override public void onTextChanged(CharSequence s, int st, int before, int count) { renderRef[0].run(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        a.thumbExecutor.execute(() -> {
            List<Item> loaded = query(a);
            a.main.post(() -> {
                if (!dialog.isShowing() && dialog.getWindow() == null) return;
                all.addAll(loaded);
                renderRef[0].run();
            });
        });

        dialog.setContentView(shell);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                Math.round(a.getResources().getDisplayMetrics().heightPixels * 0.88f));
            window.setGravity(Gravity.BOTTOM);
        }
        dialog.setOnDismissListener(d -> a.pickerOpen = false);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                Math.round(a.getResources().getDisplayMetrics().heightPixels * 0.88f));
            dialog.getWindow().setGravity(Gravity.BOTTOM);
        }
    }

    private static void sortButtonText(TextView button, String value) {
        button.setText(value);
    }

    private static List<Item> query(MainActivity a) {
        List<Item> out = new ArrayList<>();
        Uri collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
        String[] projection = {
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.DATE_MODIFIED
        };
        try (Cursor c = a.getContentResolver().query(collection, projection,
                null, null, MediaStore.Video.Media.DATE_MODIFIED + " DESC")) {
            if (c == null) return out;
            int id = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID);
            int name = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME);
            int size = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE);
            int duration = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION);
            int modified = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED);
            while (c.moveToNext()) {
                long rowId = c.getLong(id);
                Uri uri = ContentUris.withAppendedId(collection, rowId);
                out.add(new Item(uri, c.getString(name), c.getLong(size),
                    c.getLong(duration), c.getLong(modified)));
            }
        } catch (Exception ignored) {}
        return out;
    }

    private static String duration(long ms) {
        long seconds = Math.max(0, ms / 1000);
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long rest = seconds % 60;
        return hours > 0 ? String.format(Locale.US, "%d:%02d:%02d", hours, minutes, rest)
            : String.format(Locale.US, "%d:%02d", minutes, rest);
    }
}
