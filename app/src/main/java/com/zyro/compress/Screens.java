package com.zyro.compress;

import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.VideoView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** All screens, built programmatically on the locked Liquid Glass system. */
final class Screens {
    private Screens() {}

    // ------------------------------------------------------------ helpers

    static LinearLayout padded(MainActivity a, LinearLayout col) {
        col.setPadding(Ui.dp(a, 20), 0, Ui.dp(a, 20), Ui.dp(a, 26));
        return col;
    }

    static View toolTile(MainActivity a, int icon, String title,
                         String subtitle, Runnable click) {
        LinearLayout card = Ui.card(a, a.palette);
        card.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(Ui.iconTile(a, icon, 42));
        card.addView(Ui.spacer(a, 10));
        TextView t = Ui.text(a, title, 13.5f, a.palette.text, true);
        t.setSingleLine(true);
        card.addView(t);
        TextView s = Ui.text(a, subtitle, 11, a.palette.muted, false);
        s.setSingleLine(true);
        card.addView(s);
        card.setOnClickListener(v -> click.run());
        return card;
    }

    static LinearLayout tileRow(MainActivity a, View... tiles) {
        LinearLayout row = Ui.row(a);
        row.setGravity(Gravity.TOP);
        for (int i = 0; i < tiles.length; i++) {
            if (i > 0) row.addView(Ui.hSpacer(a, 12));
            row.addView(tiles[i]);
        }
        return row;
    }

    static LinearLayout chipFlow(MainActivity a) {
        // Simple wrapping via multiple rows is handled by callers chunking;
        // here a horizontal scroll row keeps chips one line and premium.
        LinearLayout row = Ui.row(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    static View chipScroll(MainActivity a, LinearLayout row) {
        HorizontalScrollView hsv = new HorizontalScrollView(a);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.addView(row);
        return hsv;
    }

    static View videoCard(MainActivity a, Store.VideoInfo info) {
        LinearLayout card = Ui.card(a, a.palette);
        card.setPadding(Ui.dp(a, 12), Ui.dp(a, 12), Ui.dp(a, 12), Ui.dp(a, 12));
        LinearLayout row = Ui.row(a);
        FrameLayout thumbWrap = new FrameLayout(a);
        thumbWrap.addView(a.thumbView(info.uri, 112, 66));
        TextView dur = Ui.text(a, Logic.formatDuration(info.durationMs),
            10, Color.WHITE, true);
        dur.setBackground(Ui.solid(a, 0x99000000, 999));
        dur.setPadding(Ui.dp(a, 7), Ui.dp(a, 2), Ui.dp(a, 7), Ui.dp(a, 2));
        FrameLayout.LayoutParams durLp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        durLp.gravity = Gravity.BOTTOM | Gravity.END;
        durLp.setMargins(0, 0, Ui.dp(a, 5), Ui.dp(a, 5));
        thumbWrap.addView(dur, durLp);
        row.addView(thumbWrap);
        row.addView(Ui.hSpacer(a, 13));
        LinearLayout col = Ui.column(a);
        col.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView name = Ui.text(a, info.name, 13.5f, a.palette.text, true);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(name);
        col.addView(Ui.spacer(a, 3));
        String meta = Logic.formatBytes(info.sizeBytes) + " · "
            + info.resolutionLabel();
        if (info.width > 0) meta += " · " + info.width + "×" + info.height;
        col.addView(Ui.text(a, meta, 12, a.palette.muted, false));
        row.addView(col);
        card.addView(row);
        return card;
    }

    /** Live job progress card; registers itself for updates. */
    static View jobCard(MainActivity a, Runnable onStateSettled) {
        LinearLayout card = Ui.card(a, a.palette);
        LinearLayout top = Ui.row(a);
        ProgressBar spinner = new ProgressBar(a);
        spinner.setLayoutParams(Ui.lp(Ui.dp(a, 22), Ui.dp(a, 22)));
        spinner.getIndeterminateDrawable().setColorFilter(
            Ui.VIOLET, android.graphics.PorterDuff.Mode.SRC_IN);
        top.addView(spinner);
        top.addView(Ui.hSpacer(a, 12));
        LinearLayout col = Ui.column(a);
        col.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView status = Ui.text(a, a.jobStatus, 14, a.palette.text, true);
        TextView title = Ui.text(a, a.jobTitle, 11.5f, a.palette.muted, false);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(status);
        col.addView(title);
        top.addView(col);
        TextView pct = Ui.gradientText(a, a.jobProgress + "%", 18);
        top.addView(pct);
        card.addView(top);
        card.addView(Ui.spacer(a, 12));
        ProgressBar bar = new ProgressBar(
            a, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(a.jobProgress);
        bar.getProgressDrawable().setColorFilter(
            Ui.VIOLET, android.graphics.PorterDuff.Mode.SRC_IN);
        bar.setLayoutParams(Ui.lp(
            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 8)));
        card.addView(bar);
        card.addView(Ui.spacer(a, 12));
        card.addView(Ui.tonalButton(a, a.palette, "Cancel",
            v -> a.cancelJob()));
        a.jobUiListener = () -> {
            status.setText(a.jobStatus);
            title.setText(a.jobTitle);
            pct.setText(a.jobProgress + "%");
            bar.setProgress(a.jobProgress);
            if (!a.jobRunning && onStateSettled != null) onStateSettled.run();
        };
        return card;
    }

    // ------------------------------------------------------------ Home

    static View home(MainActivity a) {
        LinearLayout page = Ui.column(a);
        page.addView(a.header("Video choti, quality safe."));
        LinearLayout col = padded(a, Ui.column(a));

        List<Store.HistoryEntry> history = Store.loadHistory(a);
        long saved = 0;
        int pctSum = 0;
        for (Store.HistoryEntry e : history) {
            saved += Math.max(0, e.inputBytes - e.outputBytes);
            pctSum += Logic.savedPercent(e.inputBytes, e.outputBytes);
        }

        // Stats from real history only
        LinearLayout stats = Ui.card(a, a.palette);
        LinearLayout statsRow = Ui.row(a);
        statsRow.addView(Ui.iconTile(a,
            android.R.drawable.ic_menu_gallery, 44));
        statsRow.addView(Ui.hSpacer(a, 14));
        LinearLayout statsCol = Ui.column(a);
        statsCol.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (history.isEmpty()) {
            statsCol.addView(Ui.text(a, "No videos compressed yet", 16,
                a.palette.text, true));
            statsCol.addView(Ui.text(a,
                "Your real space saved will show here.", 12,
                a.palette.muted, false));
        } else {
            LinearLayout big = Ui.row(a);
            big.setGravity(Gravity.BOTTOM);
            big.addView(Ui.text(a, Logic.formatBytes(saved), 26,
                a.palette.text, true));
            big.addView(Ui.hSpacer(a, 8));
            TextView lbl = Ui.text(a, "space saved", 12.5f,
                a.palette.muted, false);
            lbl.setPadding(0, 0, 0, Ui.dp(a, 4));
            big.addView(lbl);
            statsCol.addView(big);
            int avg = history.isEmpty() ? 0 : pctSum / history.size();
            statsCol.addView(Ui.text(a,
                history.size() + " videos · " + avg + "% avg saved",
                12, a.palette.muted, false));
        }
        statsRow.addView(statsCol);
        if (!history.isEmpty()) {
            statsRow.addView(Ui.tonalButton(a, a.palette, "View",
                v -> a.showMain("History")));
        }
        stats.addView(statsRow);
        col.addView(stats);
        col.addView(Ui.spacer(a, 14));

        // Platform Pass hero
        LinearLayout hero = Ui.column(a);
        hero.setBackground(Ui.gradient(a, 24));
        hero.setPadding(Ui.dp(a, 20), Ui.dp(a, 20), Ui.dp(a, 20), Ui.dp(a, 20));
        hero.setLayoutParams(Ui.matchWrap());
        TextView featured = Ui.text(a, "FEATURED", 10.5f,
            0xD9FFFFFF, true);
        featured.setLetterSpacing(0.2f);
        hero.addView(featured);
        hero.addView(Ui.spacer(a, 5));
        hero.addView(Ui.text(a, "Platform Pass", 25, Color.WHITE, true));
        hero.addView(Ui.text(a,
            "WhatsApp 16 MB, Discord, Email. Limit ke andar, check karke PASS.",
            13, 0xEBFFFFFF, false));
        hero.addView(Ui.spacer(a, 13));
        LinearLayout heroChips = Ui.row(a);
        for (String label : new String[]{"WhatsApp 16 MB", "Discord 20 MB",
                                         "Exact MB"}) {
            TextView chip = Ui.text(a, label, 11.5f, Color.WHITE, true);
            chip.setGravity(Gravity.CENTER);
            android.graphics.drawable.GradientDrawable d =
                new android.graphics.drawable.GradientDrawable();
            d.setColor(0x38FFFFFF);
            d.setCornerRadius(Ui.dp(a, 999));
            d.setStroke(Math.max(1, Ui.dp(a, 1)), 0x59FFFFFF);
            chip.setBackground(d);
            chip.setPadding(Ui.dp(a, 12), Ui.dp(a, 7),
                Ui.dp(a, 12), Ui.dp(a, 7));
            LinearLayout.LayoutParams clp = Ui.lp(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.setMargins(0, 0, Ui.dp(a, 8), 0);
            chip.setLayoutParams(clp);
            heroChips.addView(chip);
        }
        hero.addView(heroChips);
        hero.setOnClickListener(v -> a.pickVideoInfo(info ->
            setup(a, info, "Platform")));
        col.addView(hero);
        col.addView(Ui.spacer(a, 18));

        col.addView(Ui.sectionLabel(a, a.palette, "Compress"));
        col.addView(Ui.spacer(a, 10));
        col.addView(tileRow(a,
            toolTile(a, android.R.drawable.ic_media_ff, "Quick Compress",
                "Ek tap, smart size",
                () -> a.pickVideoInfo(info -> setup(a, info, "Quick"))),
            toolTile(a, android.R.drawable.ic_menu_edit, "Custom Size",
                "Target exact MB",
                () -> a.pickVideoInfo(info -> setup(a, info, "Custom")))));
        col.addView(Ui.spacer(a, 12));
        col.addView(tileRow(a,
            toolTile(a, android.R.drawable.ic_menu_search, "Smart Scan",
                "Bari videos dhoondo", () -> scan(a)),
            toolTile(a, android.R.drawable.ic_menu_gallery, "Batch",
                "Kai videos ek sath", () -> a.pickVideos(uris -> {
                    List<Store.VideoInfo> infos = new ArrayList<>();
                    for (Uri uri : uris) {
                        Store.VideoInfo info = Store.videoInfo(a, uri);
                        if (info != null && info.durationMs > 0) infos.add(info);
                    }
                    if (infos.isEmpty()) {
                        a.toast("No readable videos selected.");
                    } else {
                        batch(a, infos);
                    }
                }))));
        col.addView(Ui.spacer(a, 18));

        col.addView(Ui.sectionLabel(a, a.palette, "Video Tools"));
        col.addView(Ui.spacer(a, 10));
        col.addView(tileRow(a,
            toolTile(a, android.R.drawable.ic_menu_crop, "Trim", "Cut clips",
                () -> a.pickVideoInfo(info -> tool(a, info, "Trim"))),
            toolTile(a, android.R.drawable.ic_menu_zoom, "Resize",
                "Resolution",
                () -> a.pickVideoInfo(info -> tool(a, info, "Resize"))),
            toolTile(a, android.R.drawable.ic_media_ff, "Speed",
                "Slow or fast",
                () -> a.pickVideoInfo(info -> tool(a, info, "Speed")))));
        col.addView(Ui.spacer(a, 12));
        col.addView(tileRow(a,
            toolTile(a, android.R.drawable.ic_lock_silent_mode_off,
                "Extract Audio", "M4A file",
                () -> a.pickVideoInfo(info -> tool(a, info, "Extract Audio"))),
            toolTile(a, android.R.drawable.ic_menu_rotate, "Convert",
                "H.264 / H.265",
                () -> a.pickVideoInfo(info -> tool(a, info, "Convert"))),
            toolTile(a, android.R.drawable.ic_menu_view, "Compare",
                "Before / after", () -> compare(a, null, null))));
        col.addView(Ui.spacer(a, 18));

        if (!history.isEmpty()) {
            LinearLayout recentHead = Ui.row(a);
            TextView lbl = Ui.sectionLabel(a, a.palette, "Recent");
            lbl.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            recentHead.addView(lbl);
            TextView seeAll = Ui.text(a, "See all", 12.5f, Ui.VIOLET, true);
            seeAll.setOnClickListener(v -> a.showMain("History"));
            recentHead.addView(seeAll);
            col.addView(recentHead);
            col.addView(Ui.spacer(a, 10));
            LinearLayout recentRow = Ui.row(a);
            recentRow.setGravity(Gravity.TOP);
            int shown = 0;
            for (Store.HistoryEntry e : history) {
                if (++shown > 10) break;
                LinearLayout card = Ui.card(a, a.palette);
                card.setPadding(Ui.dp(a, 10), Ui.dp(a, 10),
                    Ui.dp(a, 10), Ui.dp(a, 10));
                LinearLayout.LayoutParams clp = Ui.lp(Ui.dp(a, 190),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.setMargins(0, 0, Ui.dp(a, 12), 0);
                card.setLayoutParams(clp);
                card.addView(a.thumbView(Uri.parse(e.outputUri), 170, 86));
                card.addView(Ui.spacer(a, 8));
                TextView name = Ui.text(a, e.title, 12, a.palette.text, true);
                name.setSingleLine(true);
                name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                card.addView(name);
                LinearLayout sizeRow = Ui.row(a);
                TextView sizes = Ui.text(a,
                    Logic.formatBytes(e.inputBytes) + " → "
                        + Logic.formatBytes(e.outputBytes),
                    11, a.palette.muted, false);
                sizes.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                sizeRow.addView(sizes);
                if (Boolean.TRUE.equals(e.pass)) {
                    sizeRow.addView(Ui.passBadge(a, true));
                }
                card.addView(sizeRow);
                recentRow.addView(card);
            }
            col.addView(chipScroll(a, recentRow));
            col.addView(Ui.spacer(a, 18));
        }

        TextView footer = Ui.text(a,
            "Free. Private. No watermark. On-device.", 11.5f,
            a.palette.muted, false);
        footer.setGravity(Gravity.CENTER);
        col.addView(footer);

        page.addView(a.scroll(col));
        return page;
    }

    // ------------------------------------------------------------ Activity

    static View activity(MainActivity a) {
        LinearLayout page = Ui.column(a);
        page.addView(a.header("Current job"));
        LinearLayout col = padded(a, Ui.column(a));
        if (a.jobRunning) {
            col.addView(jobCard(a, () -> a.showMain("Activity")));
            col.addView(Ui.spacer(a, 12));
            col.addView(Ui.text(a,
                "You can leave this screen. The job keeps running "
                    + "while the app stays open.",
                12.5f, a.palette.muted, false));
        } else {
            LinearLayout card = Ui.card(a, a.palette);
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout iconRow = Ui.row(a);
            iconRow.setGravity(Gravity.CENTER);
            iconRow.addView(Ui.iconTile(a,
                android.R.drawable.ic_media_play, 60));
            card.addView(iconRow);
            card.addView(Ui.spacer(a, 14));
            TextView t = Ui.text(a, "No active tasks", 17, a.palette.text, true);
            t.setGravity(Gravity.CENTER);
            card.addView(t);
            card.addView(Ui.spacer(a, 6));
            TextView s = Ui.text(a,
                "When a video is compressing, its live progress "
                    + "and cancel button will show here.",
                12.5f, a.palette.muted, false);
            s.setGravity(Gravity.CENTER);
            card.addView(s);
            card.addView(Ui.spacer(a, 16));
            card.addView(Ui.primaryButton(a, "Compress a video",
                v -> a.showMain("Home")));
            col.addView(card);
        }
        page.addView(col);
        return page;
    }

    // ------------------------------------------------------------ History

    static View history(MainActivity a) {
        return historyFiltered(a, "All");
    }

    static View historyFiltered(MainActivity a, String filter) {
        LinearLayout page = Ui.column(a);
        List<Store.HistoryEntry> entries = Store.loadHistory(a);
        page.addView(a.header(entries.size() + " finished jobs"));
        LinearLayout col = padded(a, Ui.column(a));

        LinearLayout chips = Ui.row(a);
        for (String f : new String[]{"All", "Compressed", "Tools", "PASS"}) {
            chips.addView(Ui.chip(a, a.palette, f, f.equals(filter),
                v -> a.setScreen(wrapMain(a, "History",
                    historyFiltered(a, f)))));
        }
        if (!entries.isEmpty()) {
            chips.addView(Ui.chip(a, a.palette, "Clear all", false, v -> {
                Store.saveHistory(a, new ArrayList<>());
                a.toast("History cleared. Files stay in gallery.");
                a.showMain("History");
            }));
        }
        col.addView(chipScroll(a, chips));
        col.addView(Ui.spacer(a, 6));

        List<Store.HistoryEntry> shown = new ArrayList<>();
        for (Store.HistoryEntry e : entries) {
            boolean keep;
            switch (filter) {
                case "PASS": keep = Boolean.TRUE.equals(e.pass); break;
                case "Compressed":
                    keep = e.tool.contains("Compress") || e.tool.contains("Pass")
                        || e.tool.contains("Custom") || e.tool.equals("Batch");
                    break;
                case "Tools":
                    keep = e.tool.equals("Trim") || e.tool.equals("Resize")
                        || e.tool.equals("Speed")
                        || e.tool.equals("Extract Audio")
                        || e.tool.equals("Convert");
                    break;
                default: keep = true;
            }
            if (keep) shown.add(e);
        }

        if (shown.isEmpty()) {
            LinearLayout empty = Ui.column(a);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setPadding(0, Ui.dp(a, 60), 0, 0);
            LinearLayout iconRow = Ui.row(a);
            iconRow.setGravity(Gravity.CENTER);
            iconRow.addView(Ui.iconTile(a,
                android.R.drawable.ic_menu_recent_history, 60));
            empty.addView(iconRow);
            empty.addView(Ui.spacer(a, 14));
            TextView t = Ui.text(a, "Nothing here yet", 16,
                a.palette.text, true);
            t.setGravity(Gravity.CENTER);
            empty.addView(t);
            TextView s = Ui.text(a,
                "Finished videos will appear here with before and after size.",
                12.5f, a.palette.muted, false);
            s.setGravity(Gravity.CENTER);
            empty.addView(s);
            col.addView(empty);
        } else {
            for (Store.HistoryEntry e : shown) {
                LinearLayout card = Ui.card(a, a.palette);
                card.setPadding(Ui.dp(a, 10), Ui.dp(a, 10),
                    Ui.dp(a, 10), Ui.dp(a, 10));
                LinearLayout row = Ui.row(a);
                row.addView(a.thumbView(Uri.parse(e.outputUri), 80, 50));
                row.addView(Ui.hSpacer(a, 12));
                LinearLayout info = Ui.column(a);
                info.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView name = Ui.text(a, e.title, 12.5f,
                    a.palette.text, true);
                name.setSingleLine(true);
                name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                info.addView(name);
                info.addView(Ui.text(a,
                    e.tool + " · " + Logic.formatBytes(e.inputBytes)
                        + " → " + Logic.formatBytes(e.outputBytes),
                    11.5f, a.palette.muted, false));
                info.addView(Ui.text(a,
                    new SimpleDateFormat("d MMM, h:mm a", Locale.US)
                        .format(new Date(e.timeMs)),
                    11, a.palette.muted, false));
                row.addView(info);
                if (e.pass != null) row.addView(Ui.passBadge(a, e.pass));
                card.addView(row);
                card.addView(Ui.spacer(a, 9));
                LinearLayout actions = Ui.row(a);
                boolean audio = e.title.endsWith(".m4a");
                actions.addView(Ui.tonalButton(a, a.palette, "Share", v -> {
                    try {
                        Intent intent = new Intent(Intent.ACTION_SEND);
                        intent.setType(audio ? "audio/mp4" : "video/mp4");
                        intent.putExtra(Intent.EXTRA_STREAM,
                            Uri.parse(e.outputUri));
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        a.startActivity(Intent.createChooser(intent, "Share"));
                    } catch (Exception ex) {
                        a.toast("File not found.");
                    }
                }));
                actions.addView(Ui.hSpacer(a, 8));
                actions.addView(Ui.tonalButton(a, a.palette, "Open", v -> {
                    try {
                        Intent intent = new Intent(Intent.ACTION_VIEW);
                        intent.setDataAndType(Uri.parse(e.outputUri),
                            audio ? "audio/mp4" : "video/mp4");
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        a.startActivity(intent);
                    } catch (Exception ex) {
                        a.toast("No player found.");
                    }
                }));
                actions.addView(Ui.hSpacer(a, 8));
                actions.addView(Ui.tonalButton(a, a.palette, "Delete", v -> {
                    try {
                        a.getContentResolver().delete(
                            Uri.parse(e.outputUri), null, null);
                    } catch (Exception ignored) {}
                    List<Store.HistoryEntry> left = new ArrayList<>();
                    for (Store.HistoryEntry x : Store.loadHistory(a)) {
                        if (x.id != e.id) left.add(x);
                    }
                    Store.saveHistory(a, left);
                    a.toast("Deleted.");
                    a.setScreen(wrapMain(a, "History",
                        historyFiltered(a, filter)));
                }));
                card.addView(actions);
                col.addView(card);
                col.addView(Ui.spacer(a, 10));
            }
        }
        page.addView(a.scroll(col));
        return page;
    }

    /** Re-wrap a tab screen with the tab bar (for in-tab filter changes). */
    static View wrapMain(MainActivity a, String tab, View screen) {
        a.currentTab = tab;
        LinearLayout shell = Ui.column(a);
        FrameLayout content = new FrameLayout(a);
        content.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        content.addView(screen);
        shell.addView(content);
        shell.addView(a.tabBar(tab));
        return shell;
    }

    // ------------------------------------------------------------ Settings

    static View settings(MainActivity a) {
        LinearLayout page = Ui.column(a);
        page.addView(a.header("Version " + Updater.currentVersionName(a)));
        LinearLayout col = padded(a, Ui.column(a));

        // Premium, compact and honest: no fake buy button.
        LinearLayout premium = Ui.row(a);
        premium.setBackground(Ui.gradient(a, 22));
        premium.setPadding(Ui.dp(a, 18), Ui.dp(a, 15),
            Ui.dp(a, 18), Ui.dp(a, 15));
        premium.setLayoutParams(Ui.matchWrap());
        LinearLayout premCol = Ui.column(a);
        premCol.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        premCol.addView(Ui.text(a, "Zyro Premium", 16, Color.WHITE, true));
        premCol.addView(Ui.text(a,
            "Coming soon. Everything in this version is free, "
                + "no ads, no watermark.",
            12, 0xEBFFFFFF, false));
        premium.addView(premCol);
        TextView soon = Ui.text(a, "SOON", 11, Color.WHITE, true);
        soon.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable soonBg =
            new android.graphics.drawable.GradientDrawable();
        soonBg.setColor(0x38FFFFFF);
        soonBg.setCornerRadius(Ui.dp(a, 999));
        soonBg.setStroke(Math.max(1, Ui.dp(a, 1)), 0x59FFFFFF);
        soon.setBackground(soonBg);
        soon.setPadding(Ui.dp(a, 12), Ui.dp(a, 7), Ui.dp(a, 12), Ui.dp(a, 7));
        premium.addView(soon);
        col.addView(premium);
        col.addView(Ui.spacer(a, 18));

        col.addView(Ui.sectionLabel(a, a.palette, "Appearance"));
        col.addView(Ui.spacer(a, 8));
        LinearLayout appearance = Ui.card(a, a.palette);
        appearance.addView(settingRow(a, "Theme",
            "Auto follows your phone", themeChips(a)));
        appearance.addView(settingRow(a, "Haptic feedback",
            "Vibrate on main actions", toggle(a, a.prefs.haptics(), on -> {
                a.prefs.haptics(on);
            })));
        col.addView(appearance);
        col.addView(Ui.spacer(a, 18));

        col.addView(Ui.sectionLabel(a, a.palette, "Output"));
        col.addView(Ui.spacer(a, 8));
        LinearLayout output = Ui.card(a, a.palette);
        output.addView(Ui.text(a, "Save location", 14.5f,
            a.palette.text, true));
        output.addView(Ui.spacer(a, 8));
        LinearLayout folders = Ui.row(a);
        for (String f : new String[]{"Movies", "DCIM", "Download"}) {
            folders.addView(Ui.chip(a, a.palette, f + "/ZyroCompress",
                f.equals(a.prefs.saveFolder()), v -> {
                    a.prefs.saveFolder(f);
                    a.showMain("Settings");
                }));
        }
        output.addView(chipScroll(a, folders));
        output.addView(Ui.spacer(a, 6));
        output.addView(Ui.text(a, "File name style", 14.5f,
            a.palette.text, true));
        output.addView(Ui.spacer(a, 8));
        LinearLayout patterns = Ui.row(a);
        String[][] patternOptions = {
            {"name_compressed", "name_compressed"},
            {"zyro_name", "Zyro_name"},
            {"name_platform", "name_WhatsApp"},
            {"name_date", "name_date"},
        };
        for (String[] opt : patternOptions) {
            patterns.addView(Ui.chip(a, a.palette, opt[1],
                opt[0].equals(a.prefs.namePattern()), v -> {
                    a.prefs.namePattern(opt[0]);
                    a.showMain("Settings");
                }));
        }
        output.addView(chipScroll(a, patterns));
        output.addView(Ui.text(a,
            "Preview: " + Logic.outputName(a.prefs.namePattern(),
                "Family trip.mp4", "WhatsApp", a.dateStamp(), "mp4"),
            12, a.palette.muted, false));
        col.addView(output);
        col.addView(Ui.spacer(a, 18));

        col.addView(Ui.sectionLabel(a, a.palette, "Video defaults"));
        col.addView(Ui.spacer(a, 8));
        LinearLayout video = Ui.card(a, a.palette);
        video.addView(Ui.text(a, "Codec", 14.5f, a.palette.text, true));
        video.addView(Ui.spacer(a, 8));
        LinearLayout codecs = Ui.row(a);
        codecs.addView(Ui.chip(a, a.palette, "H.265 Efficient",
            a.prefs.h265(), v -> { a.prefs.h265(true); a.showMain("Settings"); }));
        codecs.addView(Ui.chip(a, a.palette, "H.264 Compatible",
            !a.prefs.h265(), v -> { a.prefs.h265(false); a.showMain("Settings"); }));
        video.addView(chipScroll(a, codecs));
        video.addView(Ui.spacer(a, 6));
        video.addView(Ui.text(a, "Resolution", 14.5f, a.palette.text, true));
        video.addView(Ui.spacer(a, 8));
        LinearLayout resolutions = Ui.row(a);
        for (int h : new int[]{0, 2160, 1440, 1080, 720, 480}) {
            resolutions.addView(Ui.chip(a, a.palette,
                h == 0 ? "Original" : h + "p", a.prefs.height() == h,
                v -> { a.prefs.height(h); a.showMain("Settings"); }));
        }
        video.addView(chipScroll(a, resolutions));
        video.addView(Ui.spacer(a, 6));
        video.addView(Ui.text(a, "Frame rate", 14.5f, a.palette.text, true));
        video.addView(Ui.spacer(a, 8));
        LinearLayout fpsRow = Ui.row(a);
        for (int f : new int[]{0, 60, 30, 24}) {
            fpsRow.addView(Ui.chip(a, a.palette,
                f == 0 ? "Original" : f + "fps", a.prefs.fps() == f,
                v -> { a.prefs.fps(f); a.showMain("Settings"); }));
        }
        video.addView(chipScroll(a, fpsRow));
        col.addView(video);
        col.addView(Ui.spacer(a, 18));

        col.addView(Ui.sectionLabel(a, a.palette, "Audio defaults"));
        col.addView(Ui.spacer(a, 8));
        LinearLayout audio = Ui.card(a, a.palette);
        LinearLayout audioRow = Ui.row(a);
        for (int kb : new int[]{320, 256, 192, 128, 96}) {
            audioRow.addView(Ui.chip(a, a.palette, kb + "k",
                a.prefs.audioKbps() == kb,
                v -> { a.prefs.audioKbps(kb); a.showMain("Settings"); }));
        }
        audio.addView(chipScroll(a, audioRow));
        audio.addView(settingRow(a, "Mute by default",
            "New jobs start without audio", toggle(a, a.prefs.mute(), on -> {
                a.prefs.mute(on);
            })));
        col.addView(audio);
        col.addView(Ui.spacer(a, 18));


        col.addView(Ui.sectionLabel(a, a.palette, "Updates"));
        col.addView(Ui.spacer(a, 8));
        LinearLayout updates = Ui.card(a, a.palette);
        LinearLayout updHead = Ui.row(a);
        LinearLayout updCol = Ui.column(a);
        updCol.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        updCol.addView(Ui.text(a, "App updates", 14.5f, a.palette.text, true));
        long lastCheck = Updater.lastCheckMs(a);
        String lastText = lastCheck > 0
            ? "Last checked " + new java.text.SimpleDateFormat(
                "d MMM, h:mm a", java.util.Locale.US)
                .format(new java.util.Date(lastCheck))
            : "Not checked yet";
        updCol.addView(Ui.text(a,
            "Version " + Updater.currentVersionName(a) + "  \u2022  " + lastText,
            12, a.palette.muted, false));
        updHead.addView(updCol);
        a.updateActionBtn = Ui.tonalButton(a, a.palette,
            "Check for updates", v -> a.onUpdateActionClicked());
        updHead.addView(a.updateActionBtn);
        updates.addView(updHead);
        updates.addView(Ui.spacer(a, 8));
        String updStatus = Updater.stateMessage();
        a.updateStatusView = Ui.text(a,
            updStatus == null || updStatus.isEmpty()
                ? "Updates come direct from GitHub. Tools work offline; "
                    + "internet is used only for updates."
                : updStatus,
            12, a.palette.muted, false);
        updates.addView(a.updateStatusView);
        a.updateProgressBar = new android.widget.ProgressBar(a, null,
            android.R.attr.progressBarStyleHorizontal);
        a.updateProgressBar.setMax(100);
        a.updateProgressBar.setProgress(Math.max(0, Updater.statePercent()));
        a.updateProgressBar.setProgressTintList(
            android.content.res.ColorStateList.valueOf(0xFF7C5CFF));
        a.updateProgressBar.setVisibility(
            Updater.state() == Updater.State.DOWNLOADING
                ? View.VISIBLE : View.GONE);
        LinearLayout.LayoutParams barLp = Ui.matchWrap();
        barLp.setMargins(0, Ui.dp(a, 10), 0, 0);
        a.updateProgressBar.setLayoutParams(barLp);
        updates.addView(a.updateProgressBar);
        updates.addView(settingRow(a, "Auto check",
            "Check in background, ask before downloading",
            toggle(a, Updater.autoCheck(a), on -> Updater.setAutoCheck(a, on))));
        col.addView(updates);
        col.addView(Ui.spacer(a, 18));
        a.refreshUpdateButton();

        col.addView(Ui.sectionLabel(a, a.palette, "About"));
        col.addView(Ui.spacer(a, 8));
        LinearLayout about = Ui.card(a, a.palette);
        about.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout logoRow = Ui.row(a);
        logoRow.setGravity(Gravity.CENTER);
        logoRow.addView(Ui.logo(a, 58));
        about.addView(logoRow);
        about.addView(Ui.spacer(a, 10));
        LinearLayout nameRow = Ui.row(a);
        nameRow.setGravity(Gravity.CENTER);
        nameRow.addView(Ui.text(a, "ZYRO ", 17, a.palette.text, true));
        nameRow.addView(Ui.gradientText(a, "Compress", 17));
        about.addView(nameRow);
        TextView ver = Ui.text(a, "Version " + Updater.currentVersionName(a), 12, a.palette.muted, false);
        ver.setGravity(Gravity.CENTER);
        about.addView(ver);
        about.addView(Ui.spacer(a, 8));
        LinearLayout devRow = Ui.row(a);
        devRow.setGravity(Gravity.CENTER);
        devRow.addView(Ui.text(a, "Developer: ", 13, a.palette.muted, false));
        devRow.addView(Ui.gradientText(a, "Z.A.K.", 15));
        about.addView(devRow);
        about.addView(Ui.spacer(a, 8));
        TextView privacy = Ui.text(a,
            "Videos are processed on this phone only. "
                + "Nothing is uploaded, no account, no watermark. "
                + "Internet is used only for app updates from GitHub.",
            12, a.palette.muted, false);
        privacy.setGravity(Gravity.CENTER);
        about.addView(privacy);
        about.addView(Ui.spacer(a, 14));
        LinearLayout aboutActions = Ui.row(a);
        aboutActions.setGravity(Gravity.CENTER);
        aboutActions.addView(Ui.tonalButton(a, a.palette, "Share app", v -> {
            try {
                Intent intent = new Intent(Intent.ACTION_SEND);
                intent.setType("text/plain");
                intent.putExtra(Intent.EXTRA_TEXT,
                    "Zyro Compress: video ko WhatsApp 16 MB limit ke andar, "
                        + "PASS check ke sath. Bhejne ke qabil, check karke.");
                a.startActivity(Intent.createChooser(intent, "Share app"));
            } catch (Exception ignored) {}
        }));
        aboutActions.addView(Ui.hSpacer(a, 10));
        aboutActions.addView(Ui.tonalButton(a, a.palette, "Reset settings",
            v -> {
                a.prefs.reset();
                a.applyTheme();
                a.toast("Settings reset.");
                a.showMain("Settings");
            }));
        about.addView(aboutActions);
        col.addView(about);

        page.addView(a.scroll(col));
        return page;
    }

    static View themeChips(MainActivity a) {
        LinearLayout row = Ui.row(a);
        for (String t : new String[]{"Auto", "Light", "Dark"}) {
            row.addView(Ui.chip(a, a.palette, t, t.equals(a.prefs.theme()),
                v -> {
                    a.prefs.theme(t);
                    a.applyTheme();
                    a.showMain("Settings");
                }));
        }
        return chipScroll(a, row);
    }

    interface ToggleCallback { void onToggle(boolean on); }

    static View toggle(MainActivity a, boolean initial, ToggleCallback cb) {
        final boolean[] state = {initial};
        FrameLayout pill = new FrameLayout(a);
        pill.setLayoutParams(Ui.lp(Ui.dp(a, 50), Ui.dp(a, 30)));
        View knob = new View(a);
        knob.setBackground(Ui.solid(a, Color.WHITE, 999));
        FrameLayout.LayoutParams knobLp = new FrameLayout.LayoutParams(
            Ui.dp(a, 24), Ui.dp(a, 24));
        knobLp.gravity = Gravity.CENTER_VERTICAL;
        knobLp.setMargins(Ui.dp(a, 3), 0, Ui.dp(a, 3), 0);
        pill.addView(knob, knobLp);
        Runnable paint = () -> {
            pill.setBackground(state[0] ? Ui.gradient(a, 999)
                : Ui.solid(a, 0xFF3A3A55, 999));
            FrameLayout.LayoutParams lp =
                (FrameLayout.LayoutParams) knob.getLayoutParams();
            lp.gravity = Gravity.CENTER_VERTICAL
                | (state[0] ? Gravity.END : Gravity.START);
            knob.setLayoutParams(lp);
        };
        paint.run();
        pill.setOnClickListener(v -> {
            state[0] = !state[0];
            paint.run();
            cb.onToggle(state[0]);
        });
        return pill;
    }

    static View settingRow(MainActivity a, String title, String subtitle,
                           View trailing) {
        LinearLayout row = Ui.row(a);
        row.setPadding(0, Ui.dp(a, 9), 0, Ui.dp(a, 9));
        LinearLayout col = Ui.column(a);
        col.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(Ui.text(a, title, 14.5f, a.palette.text, true));
        if (subtitle != null) {
            col.addView(Ui.spacer(a, 2));
            col.addView(Ui.text(a, subtitle, 12, a.palette.muted, false));
        }
        row.addView(col);
        row.addView(trailing);
        return row;
    }

    // ------------------------------------------------------------ Setup

    static final class EncodeOptions {
        boolean h265;
        int height, fps, audioKbps;
        boolean mute;
        EncodeOptions(MainActivity a) {
            h265 = a.prefs.h265();
            height = a.prefs.height();
            fps = a.prefs.fps();
            audioKbps = a.prefs.audioKbps();
            mute = a.prefs.mute();
        }
    }

    static View optionsBlock(MainActivity a, EncodeOptions opts,
                             Store.VideoInfo info, Runnable onChange) {
        LinearLayout col = Ui.column(a);
        col.addView(Ui.sectionLabel(a, a.palette, "Codec"));
        col.addView(Ui.spacer(a, 8));
        LinearLayout codecs = Ui.row(a);
        codecs.addView(Ui.chip(a, a.palette, "H.265 Efficient", opts.h265,
            v -> { opts.h265 = true; onChange.run(); }));
        codecs.addView(Ui.chip(a, a.palette, "H.264 Compatible", !opts.h265,
            v -> { opts.h265 = false; onChange.run(); }));
        col.addView(chipScroll(a, codecs));
        col.addView(Ui.spacer(a, 6));

        col.addView(Ui.sectionLabel(a, a.palette, "Resolution"));
        col.addView(Ui.spacer(a, 8));
        LinearLayout resolutions = Ui.row(a);
        for (int h : new int[]{0, 2160, 1440, 1080, 720, 480, 360}) {
            if (h != 0 && info.height > 0 && h >= info.height) continue;
            resolutions.addView(Ui.chip(a, a.palette,
                h == 0 ? "Original" : h + "p", opts.height == h,
                v -> { opts.height = h; onChange.run(); }));
        }
        col.addView(chipScroll(a, resolutions));
        col.addView(Ui.spacer(a, 6));

        col.addView(Ui.sectionLabel(a, a.palette, "Frame rate"));
        col.addView(Ui.spacer(a, 8));
        LinearLayout fpsRow = Ui.row(a);
        for (int f : new int[]{0, 60, 30, 24}) {
            fpsRow.addView(Ui.chip(a, a.palette,
                f == 0 ? "Original" : f + "fps", opts.fps == f,
                v -> { opts.fps = f; onChange.run(); }));
        }
        col.addView(chipScroll(a, fpsRow));
        col.addView(Ui.spacer(a, 6));

        col.addView(Ui.sectionLabel(a, a.palette, "Audio"));
        col.addView(Ui.spacer(a, 8));
        LinearLayout audioRow = Ui.row(a);
        for (int kb : new int[]{320, 256, 192, 128, 96}) {
            audioRow.addView(Ui.chip(a, a.palette, kb + "k",
                !opts.mute && opts.audioKbps == kb,
                v -> { opts.audioKbps = kb; opts.mute = false; onChange.run(); }));
        }
        audioRow.addView(Ui.chip(a, a.palette, "Mute", opts.mute,
            v -> { opts.mute = !opts.mute; onChange.run(); }));
        col.addView(chipScroll(a, audioRow));
        return col;
    }

    static void setup(MainActivity a, Store.VideoInfo info, String mode) {
        SetupState state = new SetupState();
        state.platform = Logic.PLATFORMS[0];
        state.exactMode = "Custom".equals(mode);
        state.exactMb = "10";
        state.quality = "Balanced";
        state.opts = new EncodeOptions(a);
        renderSetup(a, info, mode, state);
    }

    static final class SetupState {
        Logic.Platform platform;
        boolean exactMode;
        String exactMb;
        String quality;
        EncodeOptions opts;
    }

    static void renderSetup(MainActivity a, Store.VideoInfo info,
                            String mode, SetupState state) {
        LinearLayout page = Ui.column(a);
        String title = "Platform".equals(mode) ? "Platform Pass"
            : "Quick".equals(mode) ? "Quick Compress" : "Custom Size";
        page.addView(a.backHeader(title, () -> a.showMain("Home")));
        LinearLayout col = padded(a, Ui.column(a));
        col.addView(videoCard(a, info));
        col.addView(Ui.spacer(a, 18));

        Runnable rebuild = () -> renderSetup(a, info, mode, state);

        if ("Quick".equals(mode)) {
            col.addView(Ui.sectionLabel(a, a.palette, "Quality"));
            col.addView(Ui.spacer(a, 8));
            LinearLayout qRow = Ui.row(a);
            for (String q : new String[]{"High", "Balanced", "Smallest"}) {
                qRow.addView(Ui.chip(a, a.palette, q, q.equals(state.quality),
                    v -> { state.quality = q; rebuild.run(); }));
            }
            col.addView(chipScroll(a, qRow));
            col.addView(Ui.text(a,
                "High".equals(state.quality)
                    ? "Original resolution, gentle squeeze."
                    : "Smallest".equals(state.quality)
                        ? "720p cap, smallest file."
                        : "1080p cap, best balance.",
                12, a.palette.muted, false));
        } else {
            col.addView(Ui.sectionLabel(a, a.palette, "Kahan bhejna hai?"));
            col.addView(Ui.spacer(a, 8));
            LinearLayout pRow = Ui.row(a);
            for (Logic.Platform pl : Logic.PLATFORMS) {
                pRow.addView(Ui.chip(a, a.palette, pl.label(),
                    !state.exactMode && state.platform == pl,
                    v -> {
                        state.platform = pl;
                        state.exactMode = false;
                        rebuild.run();
                    }));
            }
            pRow.addView(Ui.chip(a, a.palette, "Exact MB", state.exactMode,
                v -> { state.exactMode = true; rebuild.run(); }));
            col.addView(chipScroll(a, pRow));
            if (state.exactMode) {
                col.addView(Ui.spacer(a, 4));
                EditText input = new EditText(a);
                input.setText(state.exactMb);
                input.setHint("Target size (MB)");
                input.setTextColor(a.palette.text);
                input.setHintTextColor(a.palette.muted);
                input.setInputType(InputType.TYPE_CLASS_NUMBER
                    | InputType.TYPE_NUMBER_FLAG_DECIMAL);
                input.setSingleLine(true);
                input.setBackground(Ui.glass(a, a.palette, 14));
                input.setPadding(Ui.dp(a, 16), Ui.dp(a, 13),
                    Ui.dp(a, 16), Ui.dp(a, 13));
                input.setLayoutParams(Ui.matchWrap());
                input.addTextChangedListener(
                    new android.text.TextWatcher() {
                        @Override public void beforeTextChanged(
                            CharSequence s, int st, int c, int af) {}
                        @Override public void onTextChanged(
                            CharSequence s, int st, int b, int c) {
                            state.exactMb = s.toString();
                        }
                        @Override public void afterTextChanged(
                            android.text.Editable s) {}
                    });
                col.addView(input);
                col.addView(Ui.spacer(a, 10));
                col.addView(Ui.tonalButton(a, a.palette, "Apply size",
                    v -> rebuild.run()));
            }
        }

        // Numbers
        Long targetBytes = null;
        if (!"Quick".equals(mode)) {
            if (state.exactMode) {
                try {
                    double mb = Double.parseDouble(state.exactMb);
                    if (mb > 0) targetBytes = (long) (mb * 1024 * 1024);
                } catch (Exception ignored) {}
            } else {
                targetBytes = state.platform.limitBytes();
            }
        }
        int audioBps = state.opts.mute ? 0 : state.opts.audioKbps * 1000;
        int cap = "Quick".equals(mode)
            ? Logic.qualityHeightCap(state.quality) : 0;
        int chosenHeight = state.opts.height;
        if (cap > 0 && chosenHeight == 0) chosenHeight = cap;
        int effHeight = Logic.effectiveHeight(chosenHeight,
            info.height > 0 ? info.height : 1080);
        int videoBitrate = targetBytes != null
            ? Logic.targetVideoBitrate(targetBytes, info.durationMs, audioBps)
            : Logic.suggestedBitrate(effHeight,
                state.opts.fps > 0 ? state.opts.fps : 30,
                state.opts.h265, state.quality);
        long estimate = Logic.estimateBytes(
            videoBitrate, audioBps, info.durationMs);
        boolean alreadyUnder = targetBytes != null
            && info.sizeBytes > 0 && info.sizeBytes <= targetBytes;
        boolean lowBitrateWarn = targetBytes != null && videoBitrate < 250_000;

        col.addView(Ui.spacer(a, 14));
        LinearLayout estimateCard = Ui.card(a, a.palette);
        LinearLayout estHead = Ui.row(a);
        TextView estTitle = Ui.text(a, "Estimated result", 14,
            a.palette.text, true);
        estTitle.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        estHead.addView(estTitle);
        if (targetBytes != null) {
            estHead.addView(Ui.passBadge(a, estimate <= targetBytes));
        }
        estimateCard.addView(estHead);
        estimateCard.addView(Ui.spacer(a, 8));
        LinearLayout estRow = Ui.row(a);
        estRow.setGravity(Gravity.BOTTOM);
        estRow.addView(Ui.text(a, Logic.formatBytes(info.sizeBytes), 15,
            a.palette.muted, false));
        estRow.addView(Ui.text(a, "  →  ", 15, a.palette.muted, false));
        estRow.addView(Ui.gradientText(a, Logic.formatBytes(estimate), 26));
        estRow.addView(Ui.hSpacer(a, 8));
        TextView estMeta = Ui.text(a,
            effHeight + "p · " + (state.opts.h265 ? "H.265" : "H.264"),
            12, a.palette.muted, false);
        estMeta.setPadding(0, 0, 0, Ui.dp(a, 4));
        estRow.addView(estMeta);
        estimateCard.addView(estRow);
        estimateCard.addView(Ui.spacer(a, 8));
        String note;
        if (alreadyUnder) {
            note = "Already inside the limit. No compression needed, "
                + "a copy can be saved as it is.";
        } else if (lowBitrateWarn) {
            note = "This target is very small for this length, "
                + "quality will drop a lot.";
        } else if (targetBytes != null) {
            note = "Final file will be measured and checked against the "
                + Logic.formatBytes(targetBytes) + " limit.";
        } else {
            note = "Estimate from chosen quality. "
                + "Final size is measured after.";
        }
        estimateCard.addView(Ui.text(a, note, 12, a.palette.muted, false));
        col.addView(estimateCard);
        col.addView(Ui.spacer(a, 18));
        col.addView(optionsBlock(a, state.opts, info, rebuild));
        col.addView(Ui.spacer(a, 22));

        LinearLayout actionArea = Ui.column(a);
        col.addView(actionArea);
        final Long finalTarget = targetBytes;
        Runnable renderAction = () -> {
            actionArea.removeAllViews();
            if (a.jobError != null && !a.jobRunning) {
                actionArea.addView(Ui.text(a, a.jobError, 13, Ui.PINK, true));
                actionArea.addView(Ui.spacer(a, 12));
            }
            if (a.jobRunning) {
                actionArea.addView(jobCard(a, rebuild));
            } else {
                String label = alreadyUnder ? "Save copy · already PASS"
                    : "Platform".equals(mode) ? "Compress karo · PASS check"
                    : "Custom".equals(mode) ? "Compress to exact size"
                    : "Compress video";
                TextView button = Ui.primaryButton(a, label, v -> {
                    a.haptic(v);
                    String outName = Logic.outputName(
                        a.prefs.namePattern(), info.name,
                        state.exactMode ? null : state.platform.name,
                        a.dateStamp(), "mp4");
                    if (alreadyUnder && finalTarget != null) {
                        a.jobRunning = true;
                        a.jobTitle = info.name;
                        a.jobStatus = "Saving copy";
                        a.jobProgress = 0;
                        a.notifyJobUi();
                        a.executor.execute(() -> {
                            Uri uri = Store.copyOriginalToGallery(
                                a, info.uri, outName, a.prefs.saveFolder());
                            a.jobRunning = false;
                            if (uri == null) {
                                a.jobError = "Could not save the copy.";
                                a.notifyJobUi();
                                return;
                            }
                            Store.HistoryEntry entry =
                                new Store.HistoryEntry();
                            entry.id = System.currentTimeMillis();
                            entry.timeMs = System.currentTimeMillis();
                            entry.title = outName;
                            entry.tool = "Platform Pass";
                            entry.inputBytes = info.sizeBytes;
                            entry.outputBytes = info.sizeBytes;
                            entry.outputUri = uri.toString();
                            entry.pass = Boolean.TRUE;
                            entry.note = "Already inside the limit, "
                                + "saved unchanged.";
                            List<Store.HistoryEntry> history =
                                Store.loadHistory(a);
                            history.add(0, entry);
                            Store.saveHistory(a, history);
                            MainActivity.ResultData data =
                                new MainActivity.ResultData();
                            data.title = outName;
                            data.tool = "Platform Pass";
                            data.inputBytes = info.sizeBytes;
                            data.outputBytes = info.sizeBytes;
                            data.outputUri = uri;
                            data.pass = Boolean.TRUE;
                            data.note = entry.note;
                            data.inputUri = info.uri;
                            a.main.post(() -> result(a, data));
                        });
                        rebuild.run();
                    } else {
                        Engine.JobSpec spec = new Engine.JobSpec();
                        spec.input = info.uri;
                        spec.videoBitrate = videoBitrate;
                        spec.audioBitrate = state.opts.mute
                            ? 128_000 : audioBps;
                        spec.h265 = state.opts.h265;
                        spec.targetHeight = effHeight < info.height
                            ? effHeight : 0;
                        spec.frameRate = state.opts.fps;
                        spec.mute = state.opts.mute;
                        String toolLabel = "Platform".equals(mode)
                            ? "Platform Pass"
                            : "Quick".equals(mode) ? "Quick Compress"
                            : "Custom Size";
                        a.executeJob(spec, info, toolLabel, outName,
                            finalTarget, false,
                            new MainActivity.JobCallback() {
                                @Override public void onDone(
                                        MainActivity.ResultData data) {
                                    result(a, data);
                                }
                                @Override public void onError(String msg) {
                                    rebuild.run();
                                }
                            });
                        rebuild.run();
                    }
                });
                if (finalTarget == null && !"Quick".equals(mode)) {
                    button.setAlpha(0.45f);
                    button.setOnClickListener(v ->
                        a.toast("Enter a target size in MB first."));
                }
                actionArea.addView(button);
                actionArea.addView(Ui.spacer(a, 10));
                TextView foot = Ui.text(a,
                    "Phone ke andar · No upload · "
                        + "Original file will not be changed",
                    11.5f, a.palette.muted, false);
                foot.setGravity(Gravity.CENTER);
                actionArea.addView(foot);
            }
        };
        renderAction.run();

        page.addView(a.scroll(col));
        a.setScreen(page);
    }

    // ------------------------------------------------------------ Tools

    static final class ToolState {
        float trimStartSec = 0f;
        float trimEndSec = -1f;
        int resizeHeight = 720;
        float speed = 1.5f;
        boolean convertH265;
        int audioKbps = 192;
    }

    static void tool(MainActivity a, Store.VideoInfo info, String toolName) {
        ToolState state = new ToolState();
        state.trimEndSec = Math.max(1f, info.durationMs / 1000f);
        for (int h : new int[]{1080, 720, 480, 360}) {
            if (h < info.height) { state.resizeHeight = h; break; }
        }
        state.convertH265 = !a.prefs.h265();
        renderTool(a, info, toolName, state);
    }

    static void renderTool(MainActivity a, Store.VideoInfo info,
                           String toolName, ToolState state) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader(toolName, () -> a.showMain("Home")));
        LinearLayout col = padded(a, Ui.column(a));
        col.addView(videoCard(a, info));
        col.addView(Ui.spacer(a, 20));
        Runnable rebuild = () -> renderTool(a, info, toolName, state);
        float durSec = Math.max(1f, info.durationMs / 1000f);

        switch (toolName) {
            case "Trim": {
                col.addView(Ui.sectionLabel(a, a.palette,
                    "Start · " + Logic.formatDuration(
                        (long) (state.trimStartSec * 1000))));
                col.addView(slider(a, state.trimStartSec, durSec, Ui.VIOLET,
                    value -> {
                        state.trimStartSec =
                            Math.min(value, state.trimEndSec - 1f);
                        rebuild.run();
                    }));
                col.addView(Ui.sectionLabel(a, a.palette,
                    "End · " + Logic.formatDuration(
                        (long) (state.trimEndSec * 1000))));
                col.addView(slider(a, state.trimEndSec, durSec, Ui.PINK,
                    value -> {
                        state.trimEndSec =
                            Math.max(value, state.trimStartSec + 1f);
                        rebuild.run();
                    }));
                col.addView(Ui.text(a,
                    "Clip length " + Logic.formatDuration((long) (
                        (state.trimEndSec - state.trimStartSec) * 1000))
                        + " of " + Logic.formatDuration(info.durationMs),
                    12.5f, a.palette.muted, false));
                break;
            }
            case "Resize": {
                col.addView(Ui.sectionLabel(a, a.palette, "New resolution"));
                col.addView(Ui.spacer(a, 8));
                LinearLayout row = Ui.row(a);
                for (int h : new int[]{2160, 1440, 1080, 720, 480, 360}) {
                    if (info.height > 0 && h >= info.height) continue;
                    row.addView(Ui.chip(a, a.palette, h + "p",
                        state.resizeHeight == h,
                        v -> { state.resizeHeight = h; rebuild.run(); }));
                }
                col.addView(chipScroll(a, row));
                col.addView(Ui.text(a,
                    "Aspect ratio stays the same. No upscale.",
                    12.5f, a.palette.muted, false));
                break;
            }
            case "Speed": {
                col.addView(Ui.sectionLabel(a, a.palette, "Speed"));
                col.addView(Ui.spacer(a, 8));
                LinearLayout row = Ui.row(a);
                for (float s : new float[]{0.5f, 0.75f, 1.25f, 1.5f, 2f}) {
                    row.addView(Ui.chip(a, a.palette, s + "×",
                        state.speed == s,
                        v -> { state.speed = s; rebuild.run(); }));
                }
                col.addView(chipScroll(a, row));
                col.addView(Ui.text(a,
                    "New length about " + Logic.formatDuration(
                        (long) (info.durationMs / state.speed))
                        + ". Audio pitch stays natural.",
                    12.5f, a.palette.muted, false));
                break;
            }
            case "Extract Audio": {
                col.addView(Ui.sectionLabel(a, a.palette, "Audio quality"));
                col.addView(Ui.spacer(a, 8));
                LinearLayout row = Ui.row(a);
                for (int kb : new int[]{320, 256, 192, 128}) {
                    row.addView(Ui.chip(a, a.palette, kb + "k",
                        state.audioKbps == kb,
                        v -> { state.audioKbps = kb; rebuild.run(); }));
                }
                col.addView(chipScroll(a, row));
                col.addView(Ui.text(a,
                    "Saved as an M4A audio file in Music/ZyroCompress.",
                    12.5f, a.palette.muted, false));
                break;
            }
            case "Convert": {
                col.addView(Ui.sectionLabel(a, a.palette, "Convert to"));
                col.addView(Ui.spacer(a, 8));
                LinearLayout row = Ui.row(a);
                row.addView(Ui.chip(a, a.palette, "H.265 MP4",
                    state.convertH265,
                    v -> { state.convertH265 = true; rebuild.run(); }));
                row.addView(Ui.chip(a, a.palette, "H.264 MP4",
                    !state.convertH265,
                    v -> { state.convertH265 = false; rebuild.run(); }));
                col.addView(chipScroll(a, row));
                col.addView(Ui.text(a,
                    "H.265 is smaller, H.264 plays everywhere. "
                        + "Resolution and length stay the same.",
                    12.5f, a.palette.muted, false));
                break;
            }
            default: break;
        }

        col.addView(Ui.spacer(a, 24));
        LinearLayout actionArea = Ui.column(a);
        col.addView(actionArea);
        Runnable renderAction = () -> {
            actionArea.removeAllViews();
            if (a.jobError != null && !a.jobRunning) {
                actionArea.addView(Ui.text(a, a.jobError, 13, Ui.PINK, true));
                actionArea.addView(Ui.spacer(a, 12));
            }
            if (a.jobRunning) {
                actionArea.addView(jobCard(a, rebuild));
            } else {
                String label;
                switch (toolName) {
                    case "Trim": label = "Save trimmed clip"; break;
                    case "Resize": label = "Resize video"; break;
                    case "Speed": label = "Save at " + state.speed + "× speed"; break;
                    case "Extract Audio": label = "Extract audio"; break;
                    default: label = "Convert video";
                }
                actionArea.addView(Ui.primaryButton(a, label, v -> {
                    a.haptic(v);
                    boolean audio = "Extract Audio".equals(toolName);
                    String outName = Logic.outputName(
                        a.prefs.namePattern(), info.name,
                        toolName.replace(' ', '_'), a.dateStamp(),
                        audio ? "m4a" : "mp4");
                    int baseBitrate = Logic.suggestedBitrate(
                        info.height > 0 ? info.height : 1080, 30,
                        a.prefs.h265(), "Balanced");
                    Engine.JobSpec spec = new Engine.JobSpec();
                    spec.input = info.uri;
                    spec.audioBitrate = a.prefs.audioKbps() * 1000;
                    spec.h265 = a.prefs.h265();
                    switch (toolName) {
                        case "Trim":
                            spec.videoBitrate = baseBitrate;
                            spec.trimStartMs =
                                (long) (state.trimStartSec * 1000);
                            spec.trimEndMs =
                                (long) (state.trimEndSec * 1000);
                            break;
                        case "Resize":
                            spec.videoBitrate = Logic.suggestedBitrate(
                                state.resizeHeight, 30, a.prefs.h265(),
                                "Balanced");
                            spec.targetHeight = state.resizeHeight;
                            break;
                        case "Speed":
                            spec.videoBitrate = baseBitrate;
                            spec.speed = state.speed;
                            break;
                        case "Extract Audio":
                            spec.removeVideo = true;
                            spec.audioBitrate = state.audioKbps * 1000;
                            break;
                        case "Convert":
                            spec.h265 = state.convertH265;
                            spec.videoBitrate = Logic.suggestedBitrate(
                                info.height > 0 ? info.height : 1080, 30,
                                state.convertH265, "High");
                            break;
                        default: break;
                    }
                    a.executeJob(spec, info, toolName, outName, null, audio,
                        new MainActivity.JobCallback() {
                            @Override public void onDone(
                                    MainActivity.ResultData data) {
                                result(a, data);
                            }
                            @Override public void onError(String msg) {
                                rebuild.run();
                            }
                        });
                    rebuild.run();
                }));
            }
        };
        renderAction.run();

        page.addView(a.scroll(col));
        a.setScreen(page);
    }

    interface SliderCallback { void onValue(float value); }

    static SeekBar slider(MainActivity a, float value, float max,
                          int color, SliderCallback cb) {
        SeekBar bar = new SeekBar(a);
        bar.setMax(1000);
        bar.setProgress((int) (value / max * 1000));
        bar.getProgressDrawable().setColorFilter(
            color, android.graphics.PorterDuff.Mode.SRC_IN);
        bar.getThumb().setColorFilter(
            color, android.graphics.PorterDuff.Mode.SRC_IN);
        bar.setLayoutParams(Ui.lp(
            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 44)));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(
                    SeekBar seekBar, int progress, boolean fromUser) {}
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                cb.onValue(seekBar.getProgress() / 1000f * max);
            }
        });
        return bar;
    }

    // ------------------------------------------------------------ Smart Scan

    static void scan(MainActivity a) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader("Smart Scan", () -> a.showMain("Home")));
        LinearLayout col = padded(a, Ui.column(a));
        page.addView(a.scroll(col));
        a.setScreen(page);

        if (!a.hasScanPermission()) {
            LinearLayout empty = Ui.column(a);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setPadding(0, Ui.dp(a, 70), 0, 0);
            LinearLayout iconRow = Ui.row(a);
            iconRow.setGravity(Gravity.CENTER);
            iconRow.addView(Ui.iconTile(a,
                android.R.drawable.ic_menu_search, 64));
            empty.addView(iconRow);
            empty.addView(Ui.spacer(a, 18));
            TextView t = Ui.text(a, "Find your largest videos", 18,
                a.palette.text, true);
            t.setGravity(Gravity.CENTER);
            empty.addView(t);
            empty.addView(Ui.spacer(a, 8));
            TextView s = Ui.text(a,
                "Zyro Compress needs permission to list videos on this "
                    + "phone so it can show the biggest ones first. "
                    + "Nothing is uploaded.",
                13, a.palette.muted, false);
            s.setGravity(Gravity.CENTER);
            empty.addView(s);
            empty.addView(Ui.spacer(a, 20));
            empty.addView(Ui.primaryButton(a, "Allow video access",
                v -> a.requestScanPermission(() -> scan(a))));
            col.addView(empty);
            return;
        }

        ProgressBar spinner = new ProgressBar(a);
        spinner.getIndeterminateDrawable().setColorFilter(
            Ui.VIOLET, android.graphics.PorterDuff.Mode.SRC_IN);
        LinearLayout spinRow = Ui.row(a);
        spinRow.setGravity(Gravity.CENTER);
        spinRow.setPadding(0, Ui.dp(a, 70), 0, 0);
        spinRow.addView(spinner);
        col.addView(spinRow);

        a.executor.execute(() -> {
            List<Store.VideoInfo> videos = Store.scanLargeVideos(a, 100);
            a.main.post(() -> {
                col.removeAllViews();
                if (videos.isEmpty()) {
                    TextView t = Ui.text(a, "No videos found on this phone",
                        16, a.palette.text, true);
                    t.setGravity(Gravity.CENTER);
                    t.setPadding(0, Ui.dp(a, 70), 0, 0);
                    col.addView(t);
                    TextView s = Ui.text(a,
                        "Record or download a video, then scan again.",
                        13, a.palette.muted, false);
                    s.setGravity(Gravity.CENTER);
                    col.addView(s);
                    return;
                }
                col.addView(Ui.text(a,
                    "Largest first · tap a video to compress it",
                    12.5f, a.palette.muted, false));
                col.addView(Ui.spacer(a, 10));
                for (Store.VideoInfo info : videos) {
                    LinearLayout card = Ui.card(a, a.palette);
                    card.setPadding(Ui.dp(a, 10), Ui.dp(a, 10),
                        Ui.dp(a, 10), Ui.dp(a, 10));
                    LinearLayout row = Ui.row(a);
                    row.addView(a.thumbView(info.uri, 86, 52));
                    row.addView(Ui.hSpacer(a, 12));
                    LinearLayout infoCol = Ui.column(a);
                    infoCol.setLayoutParams(new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    TextView name = Ui.text(a, info.name, 13,
                        a.palette.text, true);
                    name.setSingleLine(true);
                    name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    infoCol.addView(name);
                    infoCol.addView(Ui.text(a,
                        info.resolutionLabel() + " · "
                            + Logic.formatDuration(info.durationMs),
                        11.5f, a.palette.muted, false));
                    row.addView(infoCol);
                    row.addView(Ui.gradientText(a,
                        Logic.formatBytes(info.sizeBytes), 15));
                    card.addView(row);
                    card.setOnClickListener(v -> setup(a, info, "Platform"));
                    col.addView(card);
                    col.addView(Ui.spacer(a, 10));
                }
            });
        });
    }

    // ------------------------------------------------------------ Batch

    static final class BatchState {
        Logic.Platform platform = Logic.PLATFORMS[0];
        boolean usePlatform = true;
        String quality = "Balanced";
        String[] states;
        boolean started = false;
        boolean finishedAll = false;
    }

    static void batch(MainActivity a, List<Store.VideoInfo> infos) {
        BatchState state = new BatchState();
        state.states = new String[infos.size()];
        java.util.Arrays.fill(state.states, "Waiting");
        renderBatch(a, infos, state);
    }

    static void renderBatch(MainActivity a, List<Store.VideoInfo> infos,
                            BatchState state) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader("Batch · " + infos.size() + " videos",
            () -> a.showMain("Home")));
        LinearLayout col = padded(a, Ui.column(a));
        Runnable rebuild = () -> renderBatch(a, infos, state);

        col.addView(Ui.sectionLabel(a, a.palette, "Same setting for all"));
        col.addView(Ui.spacer(a, 8));
        LinearLayout pRow = Ui.row(a);
        for (int i = 0; i < Math.min(6, Logic.PLATFORMS.length); i++) {
            Logic.Platform pl = Logic.PLATFORMS[i];
            pRow.addView(Ui.chip(a, a.palette, pl.label(),
                state.usePlatform && state.platform == pl,
                v -> {
                    state.platform = pl;
                    state.usePlatform = true;
                    rebuild.run();
                }));
        }
        pRow.addView(Ui.chip(a, a.palette, "Quality only",
            !state.usePlatform,
            v -> { state.usePlatform = false; rebuild.run(); }));
        col.addView(chipScroll(a, pRow));
        if (!state.usePlatform) {
            LinearLayout qRow = Ui.row(a);
            for (String q : new String[]{"High", "Balanced", "Smallest"}) {
                qRow.addView(Ui.chip(a, a.palette, q,
                    q.equals(state.quality),
                    v -> { state.quality = q; rebuild.run(); }));
            }
            col.addView(chipScroll(a, qRow));
        }
        col.addView(Ui.spacer(a, 8));

        for (int i = 0; i < infos.size(); i++) {
            Store.VideoInfo info = infos.get(i);
            LinearLayout card = Ui.card(a, a.palette);
            card.setPadding(Ui.dp(a, 10), Ui.dp(a, 10),
                Ui.dp(a, 10), Ui.dp(a, 10));
            LinearLayout row = Ui.row(a);
            row.addView(a.thumbView(info.uri, 72, 44));
            row.addView(Ui.hSpacer(a, 11));
            LinearLayout infoCol = Ui.column(a);
            infoCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView name = Ui.text(a, info.name, 12.5f,
                a.palette.text, true);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            infoCol.addView(name);
            infoCol.addView(Ui.text(a,
                Logic.formatBytes(info.sizeBytes) + " · " + state.states[i],
                11.5f, a.palette.muted, false));
            row.addView(infoCol);
            if ("PASS ✓".equals(state.states[i])) {
                row.addView(Ui.passBadge(a, true));
            }
            card.addView(row);
            col.addView(card);
            col.addView(Ui.spacer(a, 9));
        }
        col.addView(Ui.spacer(a, 8));

        if (a.jobRunning) {
            col.addView(jobCard(a, rebuild));
        } else if (!state.finishedAll) {
            col.addView(Ui.primaryButton(a,
                "Compress all " + infos.size() + " videos", v -> {
                    a.haptic(v);
                    state.started = true;
                    runBatch(a, infos, state, 0, rebuild);
                    rebuild.run();
                }));
        } else {
            LinearLayout card = Ui.card(a, a.palette);
            card.addView(Ui.text(a, "Batch finished", 16,
                a.palette.text, true));
            card.addView(Ui.text(a,
                "Results are in History and your gallery folder.",
                12.5f, a.palette.muted, false));
            card.addView(Ui.spacer(a, 12));
            card.addView(Ui.tonalButton(a, a.palette, "Back to Home",
                v -> a.showMain("Home")));
            col.addView(card);
        }
        if (a.jobError != null && !a.jobRunning
                && state.started && !state.finishedAll) {
            col.addView(Ui.spacer(a, 10));
            col.addView(Ui.text(a, a.jobError, 12.5f, Ui.PINK, false));
        }

        page.addView(a.scroll(col));
        a.setScreen(page);
    }

    static void runBatch(MainActivity a, List<Store.VideoInfo> infos,
                         BatchState state, int index, Runnable rebuild) {
        if (index >= infos.size()) {
            state.finishedAll = true;
            a.main.post(rebuild);
            return;
        }
        if (a.cancelRequested) {
            for (int i = index; i < infos.size(); i++) {
                state.states[i] = "Cancelled";
            }
            state.finishedAll = true;
            a.main.post(rebuild);
            return;
        }
        Store.VideoInfo info = infos.get(index);
        state.states[index] = "Working";
        int audioBps = a.prefs.audioKbps() * 1000;
        Long limit = state.usePlatform ? state.platform.limitBytes() : null;
        int effH = Logic.effectiveHeight(
            Logic.qualityHeightCap(state.quality),
            info.height > 0 ? info.height : 1080);
        int bitrate = limit != null
            ? Logic.targetVideoBitrate(limit, info.durationMs, audioBps)
            : Logic.suggestedBitrate(effH, 30, a.prefs.h265(), state.quality);
        String outName = Logic.outputName(a.prefs.namePattern(), info.name,
            state.usePlatform ? state.platform.name : null,
            a.dateStamp(), "mp4");
        Engine.JobSpec spec = new Engine.JobSpec();
        spec.input = info.uri;
        spec.videoBitrate = bitrate;
        spec.audioBitrate = audioBps;
        spec.h265 = a.prefs.h265();
        spec.targetHeight = !state.usePlatform && effH < info.height
            ? effH : 0;
        a.executeJob(spec, info, "Batch", outName, limit, false,
            new MainActivity.JobCallback() {
                @Override public void onDone(MainActivity.ResultData data) {
                    state.states[index] = Boolean.TRUE.equals(data.pass)
                        ? "PASS ✓"
                        : Boolean.FALSE.equals(data.pass) ? "Over limit"
                        : "Done · " + Logic.formatBytes(data.outputBytes);
                    rebuild.run();
                    runBatch(a, infos, state, index + 1, rebuild);
                }
                @Override public void onError(String msg) {
                    state.states[index] = a.cancelRequested
                        ? "Cancelled" : "Failed";
                    rebuild.run();
                    if (!a.cancelRequested) {
                        runBatch(a, infos, state, index + 1, rebuild);
                    } else {
                        runBatch(a, infos, state, infos.size(), rebuild);
                    }
                }
            });
    }

    // ------------------------------------------------------------ Result

    static void result(MainActivity a, MainActivity.ResultData data) {
        LinearLayout page = Ui.column(a);
        LinearLayout col = padded(a, Ui.column(a));
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.addView(Ui.spacer(a, 26));
        LinearLayout logoRow = Ui.row(a);
        logoRow.setGravity(Gravity.CENTER);
        logoRow.addView(Ui.logo(a, 76));
        col.addView(logoRow);
        col.addView(Ui.spacer(a, 18));
        TextView headline = Ui.text(a,
            Boolean.TRUE.equals(data.pass) ? "PASS, bhejne ke qabil"
                : Boolean.FALSE.equals(data.pass)
                    ? "Finished, but over limit" : "Done",
            23, a.palette.text, true);
        headline.setGravity(Gravity.CENTER);
        col.addView(headline);
        col.addView(Ui.spacer(a, 6));
        TextView title = Ui.text(a, data.title, 13, a.palette.muted, false);
        title.setGravity(Gravity.CENTER);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(title);
        col.addView(Ui.spacer(a, 20));

        LinearLayout card = Ui.card(a, a.palette);
        LinearLayout head = Ui.row(a);
        TextView tool = Ui.text(a, data.tool, 12, a.palette.muted, true);
        tool.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(tool);
        if (data.pass != null) head.addView(Ui.passBadge(a, data.pass));
        card.addView(head);
        card.addView(Ui.spacer(a, 12));
        LinearLayout sizes = Ui.row(a);
        sizes.setGravity(Gravity.CENTER);
        sizes.addView(sizeColumn(a, Logic.formatBytes(data.inputBytes),
            "Before", false));
        TextView arrow = Ui.text(a, "  →  ", 20, a.palette.muted, false);
        sizes.addView(arrow);
        sizes.addView(sizeColumn(a, Logic.formatBytes(data.outputBytes),
            "After, measured", true));
        sizes.addView(Ui.hSpacer(a, 18));
        int pct = Logic.savedPercent(data.inputBytes, data.outputBytes);
        sizes.addView(sizeColumn(a,
            pct >= 0 ? pct + "%" : "+" + (-pct) + "%",
            pct >= 0 ? "saved" : "bigger", false));
        card.addView(sizes);
        if (data.note != null && !data.note.isEmpty()) {
            card.addView(Ui.spacer(a, 12));
            card.addView(Ui.text(a, data.note, 12.5f, a.palette.muted, false));
        }
        col.addView(card);
        col.addView(Ui.spacer(a, 20));

        col.addView(Ui.primaryButton(a,
            data.audio ? "Share audio" : "Share video", v -> {
                if (data.outputUri == null) {
                    a.toast("File not found.");
                    return;
                }
                Intent intent = new Intent(Intent.ACTION_SEND);
                intent.setType(data.audio ? "audio/mp4" : "video/mp4");
                intent.putExtra(Intent.EXTRA_STREAM, data.outputUri);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                a.startActivity(Intent.createChooser(intent, "Share"));
            }));
        col.addView(Ui.spacer(a, 12));
        LinearLayout actions = Ui.row(a);
        TextView open = Ui.tonalButton(a, a.palette, "Open", v -> {
            if (data.outputUri == null) {
                a.toast("File not found.");
                return;
            }
            try {
                Intent intent = new Intent(Intent.ACTION_VIEW);
                intent.setDataAndType(data.outputUri,
                    data.audio ? "audio/mp4" : "video/mp4");
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                a.startActivity(intent);
            } catch (Exception e) {
                a.toast("No player found for this file.");
            }
        });
        open.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, 44), 1f));
        actions.addView(open);
        if (!data.audio) {
            actions.addView(Ui.hSpacer(a, 12));
            TextView compareBtn = Ui.tonalButton(a, a.palette, "Compare",
                v -> compare(a, data.inputUri, data.outputUri));
            compareBtn.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(a, 44), 1f));
            actions.addView(compareBtn);
        }
        actions.addView(Ui.hSpacer(a, 12));
        TextView homeBtn = Ui.tonalButton(a, a.palette, "Home",
            v -> a.showMain("Home"));
        homeBtn.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, 44), 1f));
        actions.addView(homeBtn);
        col.addView(actions);

        page.addView(a.scroll(col));
        a.setScreen(page);
    }

    static View sizeColumn(MainActivity a, String value, String label,
                           boolean gradient) {
        LinearLayout col = Ui.column(a);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView v = gradient ? Ui.gradientText(a, value, 24)
            : Ui.text(a, value, 20, a.palette.text, true);
        v.setGravity(Gravity.CENTER);
        col.addView(v);
        TextView l = Ui.text(a, label, 11, a.palette.muted, false);
        l.setGravity(Gravity.CENTER);
        col.addView(l);
        return col;
    }

    // ------------------------------------------------------------ Compare

    static final class CompareState {
        Uri original, compressed;
        VideoView origView, compView;
        boolean playing = false;
    }

    static void compare(MainActivity a, Uri original, Uri compressed) {
        CompareState state = new CompareState();
        state.original = original;
        state.compressed = compressed;
        renderCompare(a, state);
    }

    static void renderCompare(MainActivity a, CompareState state) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader("Compare", () -> a.showMain("Home")));
        LinearLayout col = padded(a, Ui.column(a));
        Runnable rebuild = () -> renderCompare(a, state);

        col.addView(Ui.sectionLabel(a, a.palette, "Original"));
        col.addView(Ui.spacer(a, 8));
        col.addView(compareSlot(a, state.original, "Pick original",
            view -> state.origView = view,
            () -> a.pickVideo(uri -> {
                state.original = uri;
                state.playing = false;
                rebuild.run();
            })));
        col.addView(Ui.spacer(a, 16));
        col.addView(Ui.sectionLabel(a, a.palette, "Compressed"));
        col.addView(Ui.spacer(a, 8));
        col.addView(compareSlot(a, state.compressed, "Pick compressed",
            view -> state.compView = view,
            () -> a.pickVideo(uri -> {
                state.compressed = uri;
                state.playing = false;
                rebuild.run();
            })));
        col.addView(Ui.spacer(a, 18));

        if (state.original != null && state.compressed != null) {
            LinearLayout actions = Ui.row(a);
            TextView playBtn = Ui.primaryButton(a,
                state.playing ? "Pause both" : "Play both in sync", v -> {
                    if (state.playing) {
                        if (state.origView != null) state.origView.pause();
                        if (state.compView != null) state.compView.pause();
                        state.playing = false;
                    } else {
                        if (state.origView != null) state.origView.start();
                        if (state.compView != null) state.compView.start();
                        state.playing = true;
                    }
                    rebuild.run();
                });
            playBtn.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(a, 54), 1f));
            actions.addView(playBtn);
            actions.addView(Ui.hSpacer(a, 12));
            actions.addView(Ui.tonalButton(a, a.palette, "Restart", v -> {
                if (state.origView != null) {
                    state.origView.seekTo(0);
                    state.origView.start();
                }
                if (state.compView != null) {
                    state.compView.seekTo(0);
                    state.compView.start();
                }
                state.playing = true;
                rebuild.run();
            }));
            col.addView(actions);
            col.addView(Ui.spacer(a, 10));
            col.addView(Ui.text(a,
                "Videos play in the boxes above. Watch quality, size is "
                    + "already measured on the result screen.",
                12, a.palette.muted, false));
        } else {
            col.addView(Ui.text(a,
                "Pick both videos, then play them together to check quality.",
                12.5f, a.palette.muted, false));
        }

        page.addView(a.scroll(col));
        a.setScreen(page);
    }

    interface ViewCallback { void onView(VideoView view); }

    static View compareSlot(MainActivity a, Uri uri, String pickLabel,
                            ViewCallback onView, Runnable onPick) {
        FrameLayout box = new FrameLayout(a);
        box.setBackground(Ui.solid(a, 0xFF0D0D24, 22));
        box.setLayoutParams(Ui.lp(
            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 190)));
        if (uri == null) {
            LinearLayout empty = Ui.column(a);
            empty.setGravity(Gravity.CENTER);
            TextView play = Ui.text(a, "▶", 34, a.palette.muted, false);
            play.setGravity(Gravity.CENTER);
            empty.addView(play);
            empty.addView(Ui.spacer(a, 10));
            LinearLayout btnRow = Ui.row(a);
            btnRow.setGravity(Gravity.CENTER);
            btnRow.addView(Ui.tonalButton(a, a.palette, pickLabel,
                v -> onPick.run()));
            empty.addView(btnRow);
            box.addView(empty, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            VideoView video = new VideoView(a);
            video.setVideoURI(uri);
            video.setOnPreparedListener(mp -> mp.setLooping(true));
            onView.onView(video);
            box.addView(video, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            TextView change = Ui.tonalButton(a, a.palette, "Change",
                v -> onPick.run());
            FrameLayout.LayoutParams changeLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(a, 44));
            changeLp.gravity = Gravity.BOTTOM | Gravity.END;
            changeLp.setMargins(0, 0, Ui.dp(a, 10), Ui.dp(a, 10));
            box.addView(change, changeLp);
        }
        return box;
    }
}
