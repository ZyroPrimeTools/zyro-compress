package com.zyro.compress;

import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.VideoView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** All screens, built programmatically on the locked Liquid Glass system. */
final class Screens {
    private Screens() {}

    // ------------------------------------------------------------ helpers

    static LinearLayout padded(MainActivity a, LinearLayout col) {
        col.setPadding(Ui.dp(a, 20), 0, Ui.dp(a, 20), Ui.dp(a, 48));
        col.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        return col;
    }

    /**
     * One line, whole label, never ellipsised: the text auto-sizes
     * down to a tested floor on narrow screens instead of clipping
     * into "0 finished..." the way the old Files header did.
     */
    static void fitSingleLine(TextView t, float minSp, float maxSp) {
        t.setSingleLine(true);
        t.setEllipsize(null);
        t.setAutoSizeTextTypeUniformWithConfiguration(
            Math.round(minSp), Math.round(maxSp), 1,
            android.util.TypedValue.COMPLEX_UNIT_SP);
    }

    static View toolTile(MainActivity a, String icon, String title,
                         String subtitle, Runnable click) {
        LinearLayout card = Ui.card(a, a.palette);
        card.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, 108), 1f));
        card.setPadding(Ui.dp(a, 16), Ui.dp(a, 15),
            Ui.dp(a, 16), Ui.dp(a, 13));
        card.addView(Ui.icon(a, icon, 27));
        card.addView(Ui.spacer(a, 12));
        TextView t = Ui.text(a, title, 14.5f, a.palette.text, true);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(t);
        if (subtitle != null) {
            TextView sub = Ui.text(a, subtitle, 11, a.palette.muted, false);
            sub.setSingleLine(true);
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            card.addView(sub);
        }
        card.setContentDescription(title);
        card.setOnClickListener(v -> { a.hapticTick(v); click.run(); });
        Ui.ripple(card, a.palette, 22);
        return card;
    }

    static View sectionHead(MainActivity a, String title, String action,
                            Runnable click) {
        LinearLayout row = Ui.row(a);
        TextView t = Ui.text(a, title, 16, a.palette.text, true);
        t.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(t);
        if (action != null) {
            TextView act = Ui.text(a, action, 12.5f, Ui.VIOLET, true);
            act.setPadding(Ui.dp(a, 10), Ui.dp(a, 8),
                Ui.dp(a, 2), Ui.dp(a, 8));
            Ui.pressable(act);
            act.setOnClickListener(v -> { a.hapticTick(v); click.run(); });
            row.addView(act);
        }
        return row;
    }

    static void pickBatch(MainActivity a) {
        a.pickVideos(uris -> {
            List<Store.VideoInfo> infos = new ArrayList<>();
            for (Uri uri : uris) {
                Store.VideoInfo info = Store.videoInfo(a, uri);
                if (info != null && info.durationMs > 0) infos.add(info);
            }
            if (infos.isEmpty()) a.toast("No readable videos selected.");
            else batch(a, infos);
        });
    }

    static View emptyState(MainActivity a, String icon, String title,
                           String body, String button, Runnable click) {
        LinearLayout card = Ui.card(a, a.palette);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(Ui.dp(a, 22), Ui.dp(a, 26),
            Ui.dp(a, 22), Ui.dp(a, 22));
        LinearLayout iconRow = Ui.row(a);
        iconRow.setGravity(Gravity.CENTER);
        iconRow.addView(Ui.iconTile2(a, a.palette, icon, 62));
        card.addView(iconRow);
        card.addView(Ui.spacer(a, 15));
        TextView t = Ui.text(a, title, 17, a.palette.text, true);
        t.setGravity(Gravity.CENTER);
        card.addView(t);
        card.addView(Ui.spacer(a, 6));
        TextView bodyView = Ui.text(a, body, 12.5f, a.palette.muted, false);
        bodyView.setGravity(Gravity.CENTER);
        card.addView(bodyView);
        if (button != null) {
            card.addView(Ui.spacer(a, 17));
            card.addView(Ui.primaryButton(a, button, v -> click.run()));
        }
        return card;
    }


    /** Premium in-app sheet dialog, same glass system as every screen. */
    static Dialog sheetDialog(MainActivity a, String title, View body,
                            String positiveLabel, Runnable onPositive) {
        // One sheet at a time: a double tap must never stack two
        // dialogs into a double screen.
        if (a.sheetOpen) return null;
        a.sheetOpen = true;
        Dialog dialog = new Dialog(a);
        dialog.setOnDismissListener(d -> a.sheetOpen = false);
        LinearLayout card = Ui.card(a, a.palette);
        // Opaque sheet, always. Background chips must never show
        // through and fight the text (user screenshot 2026-12-29).
        card.setBackground(Ui.sheetSurface(a, a.palette));
        card.setElevation(Ui.dp(a, 18));
        card.setPadding(Ui.dp(a, 20), Ui.dp(a, 20),
            Ui.dp(a, 20), Ui.dp(a, 18));
        card.addView(Ui.text(a, title, 17, a.palette.text, true));
        card.addView(Ui.spacer(a, 12));
        if (body != null) card.addView(body);
        card.addView(Ui.spacer(a, 16));
        card.addView(Ui.primaryButton(a, positiveLabel, v -> {
            dialog.dismiss();
            if (onPositive != null) onPositive.run();
        }));
        card.addView(Ui.spacer(a, 10));
        // Same size as the confirming button above, full width.
        // A small Cancel beside a big confirm looked poor.
        card.addView(Ui.tonalButtonFull(a, a.palette, "Cancel",
            v -> dialog.dismiss()));
        dialog.setContentView(card);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(
                (int) (a.getResources().getDisplayMetrics().widthPixels * 0.92),
                ViewGroup.LayoutParams.WRAP_CONTENT);
            android.view.WindowManager.LayoutParams attrs =
                dialog.getWindow().getAttributes();
            attrs.dimAmount = Logic.SHEET_DIM;
            dialog.getWindow().setAttributes(attrs);
            dialog.getWindow().addFlags(
                android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        dialog.show();
        // Travel only, full opacity. Fading an opaque sheet in made
        // the screen behind show through: the transparent ghost.
        card.setAlpha(Logic.CONTENT_ALPHA);
        if (a.motionEnabled()) {
            card.setTranslationY(Ui.dp(a, 14));
            card.animate().translationY(0f)
                .setDuration(200)
                .setInterpolator(new android.view.animation.DecelerateInterpolator())
                .withEndAction(() -> Ui.resetView(card))
                .start();
        }
        return dialog;
    }

    /** Destructive actions always ask first, premium style. */
    static void confirmDialog(MainActivity a, String title, String body,
                              String positiveLabel, Runnable onPositive) {
        TextView text = Ui.text(a, body, 13, a.palette.muted, false);
        sheetDialog(a, title, text, positiveLabel, onPositive);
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

    /**
     * Move chips into a wrapping flow so no chip ever clips at the
     * right edge. Replaces horizontal chip scrollers everywhere.
     */
    static View flowOf(MainActivity a, LinearLayout row) {
        Ui.FlowLayout flow = Ui.flow(a);
        while (row.getChildCount() > 0) {
            View child = row.getChildAt(0);
            row.removeViewAt(0);
            LinearLayout.LayoutParams lp =
                (LinearLayout.LayoutParams) child.getLayoutParams();
            if (lp != null) lp.setMargins(0, 0, 0, 0);
            flow.addView(child);
        }
        return flow;
    }

    /** Make every button in an action row share the width equally. */
    static void equalizeChildren(MainActivity a, LinearLayout row) {
        for (int i = 0; i < row.getChildCount(); i++) {
            View child = row.getChildAt(i);
            if (child instanceof android.widget.TextView) {
                LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(0, Ui.dp(a, 42), 1f);
                if (i > 0) lp.setMargins(Ui.dp(a, 8), 0, 0, 0);
                child.setLayoutParams(lp);
            }
        }
    }

    /** Equal width chips filling the row, premium segmented style. */
    static View equalRow(MainActivity a, LinearLayout row) {
        for (int i = 0; i < row.getChildCount(); i++) {
            View child = row.getChildAt(i);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, Ui.dp(a, 38), 1f);
            if (i > 0) lp.setMargins(Ui.dp(a, 8), 0, 0, 0);
            child.setLayoutParams(lp);
        }
        row.setLayoutParams(Ui.matchWrap());
        return row;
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
        String meta = Logic.formatBytesUnit(info.sizeBytes, a.prefs.units())
            + " · " + info.resolutionLabel();
        if (info.width > 0) meta += " · " + info.width + "×" + info.height;
        if (a.prefs.showBitrate() && info.bitrate > 0) {
            meta += " · " + (info.bitrate / 1000) + " kbps";
        }
        col.addView(Ui.text(a, meta, 12, a.palette.muted, false));
        row.addView(col);
        card.addView(row);
        return card;
    }

    /** Live job progress card; registers itself for updates. */
    static View jobCard(MainActivity a, Runnable onStateSettled) {
        LinearLayout card = Ui.card(a, a.palette);
        LinearLayout top = Ui.row(a);
        top.addView(Ui.iconTile2(a, a.palette, "compress", 44));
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
        FrameLayout track = new FrameLayout(a);
        track.setBackground(Ui.solid(a,
            a.palette.dark ? 0x26FFFFFF : 0x1A14142E, 999));
        track.setLayoutParams(Ui.lp(
            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 7)));
        View fill = new View(a);
        fill.setBackground(Ui.gradient(a, 999));
        fill.setLayoutParams(new FrameLayout.LayoutParams(0,
            ViewGroup.LayoutParams.MATCH_PARENT));
        track.addView(fill);
        card.addView(track);
        Runnable paintBar = () -> track.post(() -> {
            int target = track.getWidth() * a.jobProgress / 100;
            FrameLayout.LayoutParams flp =
                (FrameLayout.LayoutParams) fill.getLayoutParams();
            if (!a.motionEnabled() || flp.width == target) {
                flp.width = target;
                fill.setLayoutParams(flp);
                return;
            }
            Object previous = fill.getTag();
            if (previous instanceof android.animation.ValueAnimator) {
                ((android.animation.ValueAnimator) previous).cancel();
            }
            android.animation.ValueAnimator anim =
                android.animation.ValueAnimator.ofInt(flp.width, target);
            fill.setTag(anim);
            anim.setDuration(280);
            anim.setInterpolator(
                new android.view.animation.DecelerateInterpolator());
            anim.addUpdateListener(an -> {
                flp.width = (int) an.getAnimatedValue();
                fill.setLayoutParams(flp);
            });
            anim.start();
        });
        paintBar.run();
        card.addView(Ui.spacer(a, 12));
        card.addView(Ui.tonalButtonFull(a, a.palette, "Cancel",
            v -> a.cancelJob()));
        a.pendingJobUiListener = () -> {
            status.setText(a.jobStatus);
            title.setText(a.jobTitle);
            pct.setText(a.jobProgress + "%");
            paintBar.run();
            if (!a.jobRunning && onStateSettled != null) onStateSettled.run();
        };
        return card;
    }

    // ------------------------------------------------------------ Home

    static View home(MainActivity a) {
        LinearLayout page = Ui.column(a);
        page.addView(a.header(""));
        LinearLayout col = padded(a, Ui.column(a));

        List<Store.HistoryEntry> history = Store.loadHistory(a);
        long saved = 0;
        int pctSum = 0;
        for (Store.HistoryEntry e : history) {
            saved += Math.max(0, e.inputBytes - e.outputBytes);
            pctSum += Logic.savedPercent(e.inputBytes, e.outputBytes);
        }

        if (a.prefs.showSavedHome()) {
            LinearLayout stats = Ui.card(a, a.palette);
            stats.setPadding(Ui.dp(a, 16), Ui.dp(a, 14),
                Ui.dp(a, 16), Ui.dp(a, 14));
            LinearLayout statsRow = Ui.row(a);
            statsRow.addView(Ui.iconTile2(a, a.palette, "gauge", 46));
            statsRow.addView(Ui.hSpacer(a, 14));
            LinearLayout statsCol = Ui.column(a);
            statsCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            statsCol.addView(Ui.text(a,
                history.isEmpty() ? "0 MB"
                    : Logic.formatBytesUnit(saved, a.prefs.units()),
                21, a.palette.text, true));
            statsCol.addView(Ui.text(a,
                history.isEmpty() ? "Space saved"
                    : "Space saved · " + history.size() + " videos · "
                        + (pctSum / history.size()) + "% avg",
                12, Ui.VIOLET, false));
            statsRow.addView(statsCol);
            TextView view = Ui.text(a, "View  ›", 12.5f, a.palette.text, true);
            view.setBackground(Ui.glass(a, a.palette, 999));
            view.setPadding(Ui.dp(a, 15), Ui.dp(a, 9),
                Ui.dp(a, 15), Ui.dp(a, 9));
            view.setContentDescription("View saved space");
            Ui.ripple(view, a.palette, 999);
            Ui.pressable(view);
            view.setOnClickListener(v -> {
                a.hapticTick(v);
                a.showMain("Files");
            });
            statsRow.addView(view);
            stats.addView(statsRow);
            col.addView(stats);
            col.addView(Ui.spacer(a, 14));
        }

        col.addView(heroCard(a, false));
        col.addView(Ui.spacer(a, 20));

        col.addView(sectionHead(a, "Tools", "See all",
            () -> a.showMain("Compress")));
        col.addView(Ui.spacer(a, 11));
        col.addView(tileRow(a,
            toolTile(a, "compress", "Compress", null,
                () -> a.pickVideoInfo(info -> setup(a, info, "Quick"))),
            toolTile(a, "trim", "Trim", null,
                () -> a.pickVideoInfo(info -> tool(a, info, "Trim")))));
        col.addView(Ui.spacer(a, 12));
        col.addView(tileRow(a,
            toolTile(a, "convert", "Convert", null,
                () -> a.pickVideoInfo(info -> tool(a, info, "Convert"))),
            toolTile(a, "history", "History", null,
                () -> a.showMain("Files"))));
        col.addView(Ui.spacer(a, 20));

        col.addView(sectionHead(a, "Compress", null, null));
        col.addView(Ui.spacer(a, 11));
        col.addView(tileRow(a,
            toolTile(a, "spark", "Quick Compress", "One tap, smart size",
                () -> a.pickVideoInfo(info -> setup(a, info, "Quick"))),
            toolTile(a, "custom", "Custom Size", "Target exact MB",
                () -> a.pickVideoInfo(info -> setup(a, info, "Custom")))));
        col.addView(Ui.spacer(a, 12));
        col.addView(tileRow(a,
            toolTile(a, "scan", "Smart Scan", "Find large videos",
                () -> scan(a)),
            toolTile(a, "batch", "Batch", "Many videos at once",
                () -> pickBatch(a))));
        col.addView(Ui.spacer(a, 20));

        col.addView(sectionHead(a, "Video Tools", null, null));
        col.addView(Ui.spacer(a, 11));
        col.addView(tileRow(a,
            toolTile(a, "resize", "Resize", "Resolution",
                () -> a.pickVideoInfo(info -> tool(a, info, "Resize"))),
            toolTile(a, "speed", "Speed", "Slow or fast",
                () -> a.pickVideoInfo(info -> tool(a, info, "Speed")))));
        col.addView(Ui.spacer(a, 12));
        col.addView(tileRow(a,
            toolTile(a, "audio", "Extract Audio", "M4A file",
                () -> a.pickVideoInfo(info -> tool(a, info, "Extract Audio"))),
            toolTile(a, "gif", "To GIF", "Animated GIF",
                () -> a.pickVideoInfo(info -> tool(a, info, "To GIF")))));
        col.addView(Ui.spacer(a, 12));
        col.addView(tileRow(a,
            toolTile(a, "compare", "Compare", "Before / after",
                () -> compare(a, null, null)),
            toolTile(a, "check", "Platform Pass", "Measured limit check",
                () -> a.pickVideoInfo(info -> setup(a, info, "Platform")))));
        col.addView(Ui.spacer(a, 20));

        if (!history.isEmpty()) {
            col.addView(sectionHead(a, "Recent", "See all",
                () -> a.showMain("Files")));
            col.addView(Ui.spacer(a, 11));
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
                if (e.outputUri != null && !e.outputUri.isEmpty()) {
                    ImageView thumb = a.thumbView(Uri.parse(e.outputUri), 170, 86);
                    thumb.setClipToOutline(true);
                    card.addView(thumb);
                }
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
                    sizeRow.addView(Ui.passBadge(a, a.palette, true));
                }
                card.addView(sizeRow);
                Ui.ripple(card, a.palette, 22);
                card.setOnClickListener(v -> {
                    a.hapticTick(v);
                    a.showMain("Files");
                });
                recentRow.addView(card);
            }
            android.widget.HorizontalScrollView recentScroll =
                new android.widget.HorizontalScrollView(a);
            recentScroll.setHorizontalScrollBarEnabled(false);
            recentScroll.setClipToPadding(false);
            recentScroll.addView(recentRow);
            col.addView(recentScroll);
            col.addView(Ui.spacer(a, 18));
        }

        page.addView(a.scroll(col));
        return page;
    }

    /**
     * FEATURED Platform Pass hero. Every social platform gets its own
     * small premium icon in the card; tapping an icon goes straight
     * to that platform target. Home and Compress use mirrored
     * variants, never the same single-platform card twice.
     */
    static View heroCard(MainActivity a, boolean flip) {
        Ui.HeroView hero = new Ui.HeroView(a, flip);
        hero.setLayoutParams(Ui.lp(
            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 154)));
        LinearLayout inner = Ui.column(a);
        inner.setPadding(Ui.dp(a, 20), Ui.dp(a, 16),
            Ui.dp(a, 20), Ui.dp(a, 16));
        inner.addView(Ui.spacedLabel(a, "FEATURED", 10.5f,
            0xD9FFFFFF, 0.22f));
        inner.addView(Ui.spacer(a, 5));
        inner.addView(Ui.text(a, "Platform Pass", 26, Color.WHITE, true));
        inner.addView(Ui.spacer(a, 2));
        inner.addView(Ui.text(a,
            flip ? "Measured PASS check for every limit"
                 : "Pick where the video will be sent",
            13, 0xEBFFFFFF, false));
        inner.addView(Ui.spacer(a, 13));
        LinearLayout icons = Ui.row(a);
        Logic.Platform[] social = Logic.socialPlatforms();
        int screenDp = Math.round(a.getResources().getDisplayMetrics()
            .widthPixels / a.getResources().getDisplayMetrics().density);
        int iconCircle = Math.max(36,
            Math.min(44, (screenDp - 64 - 24) / Math.max(1, social.length)));
        for (int i = 0; i < social.length; i++) {
            Logic.Platform platform = social[i];
            FrameLayout circle = new FrameLayout(a);
            circle.setBackground(Ui.solid(a, 0x33FFFFFF, 999));
            circle.setLayoutParams(Ui.lp(Ui.dp(a, iconCircle), Ui.dp(a, iconCircle)));
            circle.setContentDescription(
                "Compress for " + platform.label());
            Ui.PlatformIconView icon = Ui.platformIcon(a,
                Logic.platformIconKey(platform.name), 24, true);
            FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(
                Ui.dp(a, 24), Ui.dp(a, 24));
            ilp.gravity = Gravity.CENTER;
            circle.addView(icon, ilp);
            Ui.foregroundRipple(circle, 999);
            Ui.pressable(circle);
            circle.setOnClickListener(v -> {
                a.hapticTick(v);
                a.pickVideoInfo(info -> setupPlatform(a, info, platform));
            });
            icons.addView(circle);
            if (i < social.length - 1) {
                View gap = new View(a);
                gap.setLayoutParams(new LinearLayout.LayoutParams(
                    0, 1, 1f));
                icons.addView(gap);
            }
        }
        inner.addView(icons);
        hero.addView(inner, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        Ui.foregroundRipple(hero, 26);
        hero.setContentDescription("Platform Pass");
        hero.setOnClickListener(v -> {
            a.hapticTick(v);
            a.pickVideoInfo(info -> setup(a, info, "Platform"));
        });
        return hero;
    }

    // ------------------------------------------------------------ Compress hub

    static View compressHub(MainActivity a) {
        LinearLayout page = Ui.column(a);
        page.addView(a.header(""));
        LinearLayout col = padded(a, Ui.column(a));
        col.addView(heroCard(a, true));
        col.addView(Ui.spacer(a, 20));
        col.addView(sectionHead(a, "Compress", null, null));
        col.addView(Ui.spacer(a, 11));
        col.addView(tileRow(a,
            toolTile(a, "spark", "Quick Compress", "One tap, smart size",
                () -> a.pickVideoInfo(info -> setup(a, info, "Quick"))),
            toolTile(a, "check", "For Platform", "Auto-fit size limits",
                () -> a.pickVideoInfo(info -> setup(a, info, "Platform")))));
        col.addView(Ui.spacer(a, 12));
        col.addView(tileRow(a,
            toolTile(a, "scan", "Smart Scan", "Find large files",
                () -> scan(a)),
            toolTile(a, "batch", "Batch", "Multiple videos",
                () -> pickBatch(a))));
        col.addView(Ui.spacer(a, 12));
        col.addView(tileRow(a,
            toolTile(a, "custom", "Custom Size", "Target exact MB",
                () -> a.pickVideoInfo(info -> setup(a, info, "Custom"))),
            toolTile(a, "gauge", "Target Presets", "Saved size targets",
                () -> a.setScreen(wrapMain(a, "Settings",
                    settingsPresets(a))))));
        col.addView(Ui.spacer(a, 20));
        col.addView(sectionHead(a, "Video Tools", null, null));
        col.addView(Ui.spacer(a, 11));
        col.addView(tileRow(a,
            toolTile(a, "trim", "Trim", "Cut and save clips",
                () -> a.pickVideoInfo(info -> tool(a, info, "Trim"))),
            toolTile(a, "resize", "Resize", "Change resolution",
                () -> a.pickVideoInfo(info -> tool(a, info, "Resize")))));
        col.addView(Ui.spacer(a, 12));
        col.addView(tileRow(a,
            toolTile(a, "convert", "Convert", "Change format",
                () -> a.pickVideoInfo(info -> tool(a, info, "Convert"))),
            toolTile(a, "audio", "Extract Audio", "M4A file",
                () -> a.pickVideoInfo(info -> tool(a, info, "Extract Audio")))));
        col.addView(Ui.spacer(a, 12));
        col.addView(tileRow(a,
            toolTile(a, "gif", "To GIF", "Animated GIF",
                () -> a.pickVideoInfo(info -> tool(a, info, "To GIF"))),
            toolTile(a, "speed", "Speed", "Slow-mo and fast",
                () -> a.pickVideoInfo(info -> tool(a, info, "Speed")))));
        col.addView(Ui.spacer(a, 12));
        col.addView(tileRow(a,
            toolTile(a, "compare", "Compare", "Before vs after",
                () -> compare(a, null, null)),
            toolTile(a, "history", "History", "Finished jobs",
                () -> a.showMain("Files"))));
        page.addView(a.scroll(col));
        return page;
    }

    // ------------------------------------------------------------ Activity

    static View activity(MainActivity a) {
        LinearLayout page = Ui.column(a);
        page.addView(a.header(""));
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
            iconRow.addView(Ui.iconTile2(a, a.palette, "play", 62));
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
        page.addView(a.scroll(col));
        return page;
    }

    // ------------------------------------------------------------ History

    static String historyQuery = "";

    static View history(MainActivity a) {
        return historyFiltered(a, "All");
    }

    static View historyFiltered(MainActivity a, String filter) {
        LinearLayout page = Ui.column(a);
        List<Store.HistoryEntry> entries = Store.loadHistory(a);
        page.addView(a.header(""));
        LinearLayout col = padded(a, Ui.column(a));

        // v1.3.4 Files header, redesigned after the user screenshot
        // showed ellipsised summary text, PASS orphaned on a third
        // chip row and an oversized empty card. Now: one full-width
        // slim summary strip (text measured to fit whole, never
        // ellipsised), then an equal 3x2 filter grid with no orphan
        // chip. Clear all lives in the strip, not in the grid.
        long totalSaved = 0;
        for (Store.HistoryEntry e : entries) {
            totalSaved += Math.max(0, e.inputBytes - e.outputBytes);
        }
        LinearLayout summary = Ui.card(a, a.palette);
        summary.setPadding(Ui.dp(a, 14), Ui.dp(a, 10),
            Ui.dp(a, 14), Ui.dp(a, 10));
        summary.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, Logic.FILES_SUMMARY_STRIP_HEIGHT_DP)));
        LinearLayout summaryTop = Ui.row(a);
        summaryTop.addView(Ui.iconTile2(a, a.palette, "history",
            Logic.FILES_SUMMARY_ICON_DP));
        summaryTop.addView(Ui.hSpacer(a, 11));
        TextView count = Ui.text(a,
            entries.size() + (entries.size() == 1
                ? " finished job" : " finished jobs"),
            14.5f, a.palette.text, true);
        fitSingleLine(count, 10, 14.5f);
        count.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        summaryTop.addView(count);
        if (!entries.isEmpty()) {
            summaryTop.addView(Ui.hSpacer(a, 8));
            TextView clear = Ui.tonalButton(a, a.palette, "Clear all",
                v -> confirmDialog(a, "Clear history?",
                    "This removes the list only. Your finished files "
                        + "stay in the gallery.",
                    "Clear history", () -> {
                        Store.saveHistory(a, new ArrayList<>());
                        a.toast("History cleared. Files stay in gallery.");
                        a.refreshScreen(wrapMain(a, "Files",
                            historyFiltered(a, "All")));
                    }));
            clear.setTextColor(Ui.PINK);
            clear.setPadding(Ui.dp(a, 11), 0, Ui.dp(a, 11), 0);
            fitSingleLine(clear, 11, 12.5f);
            clear.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(a, 48)));
            summaryTop.addView(clear);
        }
        summary.addView(summaryTop);
        summary.addView(Ui.spacer(a, 5));
        LinearLayout summaryBottom = Ui.row(a);
        summaryBottom.addView(Ui.hSpacer(a,
            Logic.FILES_SUMMARY_ICON_DP + 11));
        TextView saved = Ui.text(a,
            Logic.formatBytesUnit(totalSaved, a.prefs.units())
                + " saved \u00b7 Newest first",
            11.5f, a.palette.muted, false);
        fitSingleLine(saved, 10.5f, 11.5f);
        saved.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        summaryBottom.addView(saved);
        summary.addView(summaryBottom);
        col.addView(summary);
        col.addView(Ui.spacer(a, 12));

        String[] filters = {"All", "Today", "This Week",
            "Compressed", "Tools", "PASS"};
        for (int r = 0; r < Logic.filesFilterRows(); r++) {
            if (r > 0) col.addView(Ui.spacer(a, Logic.FILES_GRID_GAP_DP));
            LinearLayout gridRow = Ui.row(a);
            gridRow.setLayoutParams(Ui.matchWrap());
            for (int c = 0; c < Logic.FILES_FILTER_COLUMNS; c++) {
                String f = filters[r * Logic.FILES_FILTER_COLUMNS + c];
                if (c > 0) gridRow.addView(Ui.hSpacer(a,
                    Logic.FILES_GRID_GAP_DP));
                TextView chip = Ui.chip(a, a.palette, f,
                    f.equals(filter),
                    v -> a.refreshScreen(wrapMain(a, "Files",
                        historyFiltered(a, f))));
                chip.setPadding(Ui.dp(a, 6), 0, Ui.dp(a, 6), 0);
                fitSingleLine(chip, Logic.FILES_CHIP_MIN_SP,
                    Logic.FILES_CHIP_MAX_SP);
                chip.setLayoutParams(new LinearLayout.LayoutParams(
                    0, Ui.dp(a, Logic.FILES_GRID_CHIP_HEIGHT_DP), 1f));
                gridRow.addView(chip);
            }
            col.addView(gridRow);
        }
        col.addView(Ui.spacer(a, Logic.FILES_EMPTY_TOP_DP));
        if (!entries.isEmpty()) {
            EditText search = smallInput(a, historyQuery,
                "Search finished jobs");
            search.setSingleLine(true);
            search.setContentDescription("Search finished jobs");
            search.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 48)));
            search.addTextChangedListener(
                new android.text.TextWatcher() {
                    @Override public void beforeTextChanged(
                        CharSequence s, int st, int c, int af) {}
                    @Override public void onTextChanged(
                        CharSequence s, int st, int b, int c) {}
                    @Override public void afterTextChanged(
                        android.text.Editable s) {
                        String q = s.toString();
                        if (q.equals(historyQuery)) return;
                        historyQuery = q;
                        a.markRefresh();
                        a.refreshScreen(wrapMain(a, "Files",
                            historyFiltered(a, filter)));
                    }
                });
            col.addView(search);
            col.addView(Ui.spacer(a, 12));
            if (historyQuery.length() > 0) {
                search.requestFocus();
                search.setSelection(search.getText().length());
            }
        }

        List<Store.HistoryEntry> shown = new ArrayList<>();
        for (Store.HistoryEntry e : entries) {
            boolean keep;
            switch (filter) {
                case "PASS": keep = Boolean.TRUE.equals(e.pass); break;
                case "Today": keep = isToday(e.timeMs); break;
                case "This Week":
                    keep = System.currentTimeMillis() - e.timeMs
                        < 7L * 24 * 3600 * 1000;
                    break;
                case "Compressed":
                    keep = e.tool.contains("Compress") || e.tool.contains("Pass")
                        || e.tool.contains("Custom") || e.tool.equals("Batch");
                    break;
                case "Tools":
                    keep = e.tool.equals("Trim") || e.tool.equals("Resize")
                        || e.tool.equals("Speed")
                        || e.tool.equals("Extract Audio")
                        || e.tool.equals("Convert")
                        || e.tool.equals("To GIF");
                    break;
                default: keep = true;
            }
            if (keep && Logic.matchesQuery(e.title, e.tool,
                    historyQuery)) shown.add(e);
        }

        if (shown.isEmpty()) {
            // Compact horizontal empty card directly under the
            // header: icon and words side by side, one action.
            // No oversized centred card, no half screen of nothing.
            LinearLayout empty = Ui.card(a, a.palette);
            empty.setPadding(Ui.dp(a, 16), Ui.dp(a, 14),
                Ui.dp(a, 16), Ui.dp(a, 14));
            LinearLayout emptyRow = Ui.row(a);
            emptyRow.addView(Ui.iconTile2(a, a.palette, "history", 44));
            emptyRow.addView(Ui.hSpacer(a, 13));
            LinearLayout emptyText = Ui.column(a);
            emptyText.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView t = Ui.text(a, "Nothing here yet", 15,
                a.palette.text, true);
            fitSingleLine(t, 13, 15);
            emptyText.addView(t);
            emptyText.addView(Ui.spacer(a, 3));
            TextView sub = Ui.text(a, entries.isEmpty()
                ? "Finished videos will appear here with before "
                    + "and after size."
                : historyQuery.isEmpty()
                    ? "No jobs match this filter yet."
                    : "No jobs match \"" + historyQuery
                        + "\". Clear the search to see all.",
                12, a.palette.muted, false);
            emptyText.addView(sub);
            emptyRow.addView(emptyText);
            empty.addView(emptyRow);
            empty.addView(Ui.spacer(a, 12));
            TextView action = Ui.tonalButton(a, a.palette,
                "Compress a video", v -> a.showMain("Home"));
            action.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 48)));
            empty.addView(action);
            col.addView(empty);
        } else {
            String lastGroup = "";
            for (Store.HistoryEntry e : shown) {
                String group = new SimpleDateFormat("MMMM d", Locale.US)
                    .format(new Date(e.timeMs));
                if (!group.equals(lastGroup)) {
                    lastGroup = group;
                    col.addView(Ui.spacer(a, 6));
                    col.addView(sectionHead(a,
                        isToday(e.timeMs) ? "Today" : group, null, null));
                    col.addView(Ui.spacer(a, 10));
                }
                LinearLayout card = Ui.card(a, a.palette);
                card.setPadding(Ui.dp(a, 10), Ui.dp(a, 10),
                    Ui.dp(a, 10), Ui.dp(a, 10));
                LinearLayout row = Ui.row(a);
                if (e.outputUri != null && !e.outputUri.isEmpty()) {
                    row.addView(a.thumbView(Uri.parse(e.outputUri), 80, 50));
                } else {
                    row.addView(Ui.iconTile2(a, a.palette, "history", 50));
                }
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
                if (e.pass != null) row.addView(Ui.passBadge(a, a.palette, e.pass));
                card.addView(row);
                card.addView(Ui.spacer(a, 9));
                LinearLayout actions = Ui.row(a);
                boolean audio = e.title.endsWith(".m4a");
                boolean gif = e.title.endsWith(".gif");
                String mime = gif ? "image/gif"
                    : audio ? "audio/mp4" : "video/mp4";
                actions.addView(Ui.tonalButton(a, a.palette, "Share", v -> {
                    if (e.outputUri == null || e.outputUri.isEmpty()) {
                        a.toast("File not found.");
                        return;
                    }
                    try {
                        Intent intent = new Intent(Intent.ACTION_SEND);
                        intent.setType(mime);
                        intent.putExtra(Intent.EXTRA_STREAM,
                            Uri.parse(e.outputUri));
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        a.startActivity(Intent.createChooser(intent, "Share"));
                    } catch (Exception ex) {
                        a.toast("File not found.");
                    }
                }));
                actions.addView(Ui.tonalButton(a, a.palette, "Open", v -> {
                    if (e.outputUri == null || e.outputUri.isEmpty()) {
                        a.toast("File not found.");
                        return;
                    }
                    try {
                        Intent intent = new Intent(Intent.ACTION_VIEW);
                        intent.setDataAndType(Uri.parse(e.outputUri), mime);
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        a.startActivity(intent);
                    } catch (Exception ex) {
                        a.toast("No player found.");
                    }
                }));
                TextView deleteBtn = Ui.tonalButton(a, a.palette, "Delete",
                    v -> confirmDialog(a, "Delete this file?",
                        "The finished file will be deleted from your "
                            + "gallery. The original video is not touched.",
                        "Delete file", () -> {
                            try {
                                if (e.outputUri != null
                                        && !e.outputUri.isEmpty()) {
                                    a.getContentResolver().delete(
                                        Uri.parse(e.outputUri), null, null);
                                }
                            } catch (Exception ignored) {}
                            List<Store.HistoryEntry> left = new ArrayList<>();
                            for (Store.HistoryEntry x : Store.loadHistory(a)) {
                                if (x.id != e.id) left.add(x);
                            }
                            Store.saveHistory(a, left);
                            a.toast("Deleted.");
                            a.refreshScreen(wrapMain(a, "Files",
                                historyFiltered(a, filter)));
                        }));
                deleteBtn.setTextColor(Ui.PINK);
                actions.addView(deleteBtn);
                equalizeChildren(a, actions);
                card.addView(actions);
                col.addView(card);
                col.addView(Ui.spacer(a, 10));
            }
        }
        page.addView(a.scroll(col));
        return page;
    }

    static boolean isToday(long timeMs) {
        Calendar now = Calendar.getInstance();
        Calendar then = Calendar.getInstance();
        then.setTimeInMillis(timeMs);
        return now.get(Calendar.YEAR) == then.get(Calendar.YEAR)
            && now.get(Calendar.DAY_OF_YEAR)
                == then.get(Calendar.DAY_OF_YEAR);
    }

    /** Re-wrap a tab screen with the tab bar (for in-tab filter changes). */
    static View wrapMain(MainActivity a, String tab, View screen) {
        a.currentTab = tab;
        if ("Settings".equals(tab)) {
            a.setBackRoute("SettingsSub", () -> a.showMain("Settings"));
        } else {
            a.setBackRoute(tab, () -> a.showMain("Home"));
        }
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
        return settingsFiltered(a, "");
    }

    static View settingsFiltered(MainActivity a, String query) {
        LinearLayout page = Ui.column(a);
        page.addView(a.header(""));
        LinearLayout col = padded(a, Ui.column(a));

        LinearLayout searchWrap = Ui.row(a);
        searchWrap.setBackground(Ui.glass(a, a.palette, 16));
        searchWrap.setPadding(Ui.dp(a, 14), 0, Ui.dp(a, 8), 0);
        searchWrap.addView(Ui.icon(a, "search", 19, a.palette.muted));
        EditText search = new EditText(a);
        search.setText(query);
        search.setHint("Search settings");
        search.setTextColor(a.palette.text);
        search.setHintTextColor(a.palette.muted);
        search.setSingleLine(true);
        search.setBackground(null);
        search.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, 50), 1f));
        searchWrap.addView(search);
        col.addView(searchWrap);
        col.addView(Ui.spacer(a, 14));

        LinearLayout appCard = Ui.card(a, a.palette);
        LinearLayout appRow = Ui.row(a);
        Ui.LogoView appLogo = Ui.logo(a, 48);
        appLogo.setElevation(Ui.dp(a, 8));
        appRow.addView(appLogo);
        appRow.addView(Ui.hSpacer(a, 14));
        LinearLayout appCol = Ui.column(a);
        appCol.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        appCol.addView(Ui.text(a, "Zyro Compress", 16, a.palette.text, true));
        appCol.addView(Ui.text(a,
            "Version " + Updater.currentVersionName(a), 12,
            a.palette.muted, false));
        appRow.addView(appCol);
        appCard.addView(appRow);
        col.addView(appCard);
        col.addView(Ui.spacer(a, 14));

        // Filtering happens in place: the screen, scroll position,
        // keyboard and cursor never reset while typing.
        LinearLayout listHolder = Ui.column(a);
        listHolder.addView(settingsList(a, query));
        col.addView(listHolder);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(
                CharSequence s, int st, int c, int af) {}
            @Override public void onTextChanged(
                CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                listHolder.removeAllViews();
                listHolder.addView(settingsList(a, s.toString()));
            }
        });
        page.addView(a.scroll(col));
        return page;
    }

    static View settingsList(MainActivity a, String query) {
        String[][] sections = {
            {"sliders", "General",
                "Auto-save, save location, filename builder, display",
                "general auto save location filename units display bitrate"},
            {"gauge", "Presets",
                "Quality and target size presets",
                "presets quality target size high medium low discord"},
            {"play", "Video",
                "Codec, resolution, framerate, target ratio defaults",
                "video codec h265 h264 resolution framerate ratio"},
            {"audio", "Audio",
                "Bitrate, mute and volume defaults",
                "audio bitrate mute volume"},
            {"spark", "Appearance",
                "Theme, motion and haptic feedback",
                "appearance theme dark light auto haptic motion animation"},
            {"history", "Updates",
                "GitHub updates, auto check",
                "updates github version check download"},
            {"star", "Premium",
                "Coming soon, everything free now",
                "premium pro paid ads"},
            {"info", "About",
                "Version, privacy, developer",
                "about privacy developer version share reset data"},
        };
        LinearLayout list = Ui.card(a, a.palette);
        list.setPadding(Ui.dp(a, 8), Ui.dp(a, 6), Ui.dp(a, 8), Ui.dp(a, 6));
        boolean any = false;
        for (String[] sec : sections) {
            if (!Logic.matchesSearch(query, sec[1] + " " + sec[2] + " " + sec[3])) {
                continue;
            }
            any = true;
            LinearLayout row = Ui.row(a);
            row.setPadding(Ui.dp(a, 8), Ui.dp(a, 11),
                Ui.dp(a, 8), Ui.dp(a, 11));
            row.addView(Ui.iconTile2(a, a.palette, sec[0], 42));
            row.addView(Ui.hSpacer(a, 13));
            LinearLayout textCol = Ui.column(a);
            textCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            textCol.addView(Ui.text(a, sec[1], 15, a.palette.text, true));
            textCol.addView(Ui.text(a, sec[2], 11.5f, a.palette.muted, false));
            row.addView(textCol);
            row.addView(Ui.icon(a, "chevron", 18, a.palette.muted));
            final String name = sec[1];
            row.setContentDescription(sec[1]);
            row.setOnClickListener(v -> {
                a.hapticTick(v);
                View screen;
                switch (name) {
                    case "General": screen = settingsGeneral(a); break;
                    case "Presets": screen = settingsPresets(a); break;
                    case "Video": screen = settingsVideo(a); break;
                    case "Audio": screen = settingsAudio(a); break;
                    case "Appearance": screen = settingsAppearance(a); break;
                    case "Updates": screen = settingsUpdates(a); break;
                    case "Premium": screen = settingsPremium(a); break;
                    default: screen = settingsAbout(a); break;
                }
                a.setScreen(wrapMain(a, "Settings", screen));
            });
            Ui.ripple(row, a.palette, 16);
            list.addView(row);
        }
        if (!any) {
            TextView none = Ui.text(a, "No setting matches that search.",
                13, a.palette.muted, false);
            none.setPadding(Ui.dp(a, 10), Ui.dp(a, 14),
                Ui.dp(a, 10), Ui.dp(a, 14));
            list.addView(none);
        }
        return list;
    }

    static LinearLayout settingsPage(MainActivity a, String title) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader(title, () -> a.showMain("Settings")));
        return page;
    }

    static View resetButton(MainActivity a, String label, Runnable click) {
        return Ui.tonalButton(a, a.palette, label, v ->
            confirmDialog(a, label + "?",
                "Only this section goes back to the start. "
                    + "Your videos and history stay.",
                label, () -> {
                    click.run();
                    a.toast("Reset done.");
                }));
    }

    // ------------------------------------------------------------ General

    static View settingsGeneral(MainActivity a) {
        LinearLayout page = settingsPage(a, "General");
        LinearLayout col = padded(a, Ui.column(a));

        LinearLayout card = Ui.card(a, a.palette);
        card.addView(settingRow(a, "Auto-save",
            "Save to gallery right after compressing",
            toggle(a, a.prefs.autoSave(), on -> a.prefs.autoSave(on))));
        card.addView(settingRow(a, "Show bitrate",
            "Bitrate on video and estimate sizes",
            toggle(a, a.prefs.showBitrate(), on -> a.prefs.showBitrate(on))));
        card.addView(settingRow(a, "Space saved on Home",
            "Show the storage saved card",
            toggle(a, a.prefs.showSavedHome(), on -> a.prefs.showSavedHome(on))));
        card.addView(settingRow(a, "Preset tabs in setup",
            "Target and quality preset tabs while setting up",
            toggle(a, a.prefs.showPresetTabs(), on -> a.prefs.showPresetTabs(on))));
        col.addView(card);
        col.addView(Ui.spacer(a, 16));

        col.addView(sectionHead(a, "Save location", null, null));
        col.addView(Ui.spacer(a, 10));
        LinearLayout locCard = Ui.card(a, a.palette);
        LinearLayout folders = Ui.row(a);
        for (String f : new String[]{"Movies", "DCIM", "Download"}) {
            folders.addView(Ui.chip(a, a.palette, f + "/ZyroCompress",
                f.equals(a.prefs.saveFolder()), v -> {
                    a.prefs.saveFolder(f);
                    a.refreshScreen(wrapMain(a, "Settings", settingsGeneral(a)));
                }));
        }
        locCard.addView(flowOf(a, folders));
        locCard.addView(Ui.spacer(a, 8));
        locCard.addView(Ui.text(a, "Size units", 14.5f, a.palette.text, true));
        locCard.addView(Ui.spacer(a, 8));
        LinearLayout units = Ui.row(a);
        for (String u : new String[]{"Auto", "MB", "MiB"}) {
            units.addView(Ui.chip(a, a.palette, u,
                u.equals(a.prefs.units()), v -> {
                    a.prefs.units(u);
                    a.refreshScreen(wrapMain(a, "Settings", settingsGeneral(a)));
                }));
        }
        locCard.addView(equalRow(a, units));
        col.addView(locCard);
        col.addView(Ui.spacer(a, 16));

        col.addView(sectionHead(a, "Filename builder", null, null));
        col.addView(Ui.spacer(a, 6));
        col.addView(Ui.text(a,
            "Tap a chip below to add it, tap a chosen chip to remove it. "
                + "Order is the order you tap.",
            12, a.palette.muted, false));
        col.addView(Ui.spacer(a, 10));
        LinearLayout nameCard = Ui.card(a, a.palette);
        String[] chosen = Logic.parseTokens(a.prefs.nameTokens());
        LinearLayout chosenRow = Ui.row(a);
        for (String token : chosen) {
            chosenRow.addView(Ui.chip(a, a.palette,
                Logic.tokenLabel(token) + "  ×", true, v -> {
                    List<String> next = new ArrayList<>();
                    boolean removed = false;
                    for (String t : chosen) {
                        if (!removed && t.equals(token)) {
                            removed = true;
                        } else {
                            next.add(t);
                        }
                    }
                    if (next.isEmpty()) next.add("name");
                    a.prefs.nameTokens(Logic.joinTokens(
                        next.toArray(new String[0])));
                    a.refreshScreen(wrapMain(a, "Settings", settingsGeneral(a)));
                }));
        }
        nameCard.addView(flowOf(a, chosenRow));
        nameCard.addView(Ui.spacer(a, 6));
        nameCard.addView(Ui.text(a, "Available", 12.5f, a.palette.muted, true));
        nameCard.addView(Ui.spacer(a, 8));
        LinearLayout availRow = Ui.row(a);
        for (String token : Logic.NAME_TOKENS) {
            availRow.addView(Ui.chip(a, a.palette, Logic.tokenLabel(token),
                false, v -> {
                    for (String t : chosen) {
                        if (t.equals(token)) {
                            a.toast(Logic.tokenLabel(token)
                                + " is already in the name.");
                            return;
                        }
                    }
                    List<String> next = new ArrayList<>();
                    for (String t : chosen) next.add(t);
                    next.add(token);
                    a.prefs.nameTokens(Logic.joinTokens(
                        next.toArray(new String[0])));
                    a.refreshScreen(wrapMain(a, "Settings", settingsGeneral(a)));
                }));
        }
        nameCard.addView(flowOf(a, availRow));
        nameCard.addView(Ui.spacer(a, 10));
        LinearLayout prefixRow = Ui.row(a);
        EditText prefix = smallInput(a, a.prefs.namePrefix(), "Prefix");
        prefix.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, 48), 1f));
        prefixRow.addView(prefix);
        prefixRow.addView(Ui.hSpacer(a, 10));
        EditText suffix = smallInput(a, a.prefs.nameSuffix(), "Suffix");
        suffix.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, 48), 1f));
        prefixRow.addView(suffix);
        nameCard.addView(prefixRow);
        nameCard.addView(Ui.spacer(a, 12));
        nameCard.addView(Ui.text(a, "Preview", 12.5f, a.palette.muted, true));
        nameCard.addView(Ui.spacer(a, 4));
        TextView preview = Ui.gradientText(a, "", 14);
        nameCard.addView(preview);
        Runnable paintPreview = () -> {
            Logic.NameContext ctx = new Logic.NameContext();
            ctx.originalName = "Family trip.mp4";
            ctx.prefix = prefix.getText().toString();
            ctx.suffix = suffix.getText().toString();
            ctx.date = a.dateStamp();
            preview.setText(Logic.buildFileName(chosen, ctx, "mp4"));
        };
        paintPreview.run();
        prefix.addTextChangedListener(simpleWatcher(t -> {
            a.prefs.namePrefix(t);
            paintPreview.run();
        }));
        suffix.addTextChangedListener(simpleWatcher(t -> {
            a.prefs.nameSuffix(t);
            paintPreview.run();
        }));
        col.addView(nameCard);
        col.addView(Ui.spacer(a, 16));
        col.addView(resetButton(a, "Reset General", () -> {
            a.prefs.resetSection("general");
            a.refreshScreen(wrapMain(a, "Settings", settingsGeneral(a)));
        }));
        page.addView(a.scroll(col));
        return page;
    }

    static EditText smallInput(MainActivity a, String value, String hint) {
        EditText input = new EditText(a);
        input.setText(value);
        input.setHint(hint);
        input.setTextColor(a.palette.text);
        input.setHintTextColor(a.palette.muted);
        input.setSingleLine(true);
        input.setBackground(Ui.glass(a, a.palette, 14));
        input.setPadding(Ui.dp(a, 14), Ui.dp(a, 10),
            Ui.dp(a, 14), Ui.dp(a, 10));
        return input;
    }

    interface TextCallback { void onText(String s); }

    static TextWatcher simpleWatcher(TextCallback cb) {
        return new TextWatcher() {
            @Override public void beforeTextChanged(
                CharSequence s, int st, int c, int af) {}
            @Override public void onTextChanged(
                CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                cb.onText(s.toString());
            }
        };
    }

    // ------------------------------------------------------------ Presets

    static View settingsPresets(MainActivity a) {
        LinearLayout page = settingsPage(a, "Presets");
        LinearLayout col = padded(a, Ui.column(a));

        col.addView(sectionHead(a, "Quality presets", null, null));
        col.addView(Ui.spacer(a, 10));
        List<Logic.QualityPreset> quality = a.prefs.qualityPresets();
        for (int i = 0; i < quality.size(); i++) {
            Logic.QualityPreset q = quality.get(i);
            LinearLayout card = Ui.card(a, a.palette);
            card.setPadding(Ui.dp(a, 16), Ui.dp(a, 13),
                Ui.dp(a, 16), Ui.dp(a, 13));
            LinearLayout row = Ui.row(a);
            LinearLayout textCol = Ui.column(a);
            textCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            textCol.addView(Ui.text(a, q.name, 15, a.palette.text, true));
            textCol.addView(Ui.text(a, q.summary(), 12,
                a.palette.muted, false));
            row.addView(textCol);
            final int index = i;
            row.addView(Ui.tonalButton(a, a.palette, "Edit",
                v -> editQualityPreset(a, index)));
            card.addView(row);
            col.addView(card);
            col.addView(Ui.spacer(a, 10));
        }
        col.addView(resetButton(a, "Reset quality presets", () -> {
            List<Logic.QualityPreset> fresh = new ArrayList<>();
            for (Logic.QualityPreset q : Logic.defaultQualityPresets()) {
                fresh.add(q);
            }
            a.prefs.qualityPresets(fresh);
            a.refreshScreen(wrapMain(a, "Settings", settingsPresets(a)));
        }));
        col.addView(Ui.spacer(a, 20));

        col.addView(sectionHead(a, "Target size presets", "Add preset",
            () -> editTargetPreset(a, -1)));
        col.addView(Ui.spacer(a, 10));
        List<Logic.TargetPreset> targets = a.prefs.targetPresets();
        for (int i = 0; i < targets.size(); i++) {
            Logic.TargetPreset t = targets.get(i);
            LinearLayout card = Ui.card(a, a.palette);
            card.setPadding(Ui.dp(a, 16), Ui.dp(a, 13),
                Ui.dp(a, 16), Ui.dp(a, 13));
            LinearLayout row = Ui.row(a);
            row.addView(Ui.platformIcon(a,
                Logic.platformIconKey(t.name), 27, false));
            row.addView(Ui.hSpacer(a, 11));
            LinearLayout textCol = Ui.column(a);
            textCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView presetName = Ui.text(a, t.name, 14.5f,
                a.palette.text, true);
            presetName.setSingleLine(true);
            presetName.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
            textCol.addView(presetName);
            textCol.addView(Ui.text(a, t.sizeLabel(), 12,
                a.palette.muted, false));
            row.addView(textCol);
            final int index = i;
            row.addView(Ui.tonalButton(a, a.palette, "Edit",
                v -> editTargetPreset(a, index)));
            row.addView(Ui.hSpacer(a, 8));
            TextView deletePreset = Ui.tonalButton(a, a.palette, "Delete",
                v -> confirmDialog(a, "Delete preset?",
                    "\"" + t.name + "\" will be removed from your "
                        + "target presets.",
                    "Delete preset", () -> {
                        List<Logic.TargetPreset> next = a.prefs.targetPresets();
                        if (index < next.size()) next.remove(index);
                        a.prefs.targetPresets(next);
                        a.refreshScreen(wrapMain(a, "Settings",
                            settingsPresets(a)));
                    }));
            deletePreset.setTextColor(Ui.PINK);
            row.addView(deletePreset);
            card.addView(row);
            col.addView(card);
            col.addView(Ui.spacer(a, 10));
        }
        col.addView(resetButton(a, "Reset target presets", () -> {
            List<Logic.TargetPreset> fresh = new ArrayList<>();
            for (Logic.TargetPreset t : Logic.defaultTargetPresets()) {
                fresh.add(t);
            }
            a.prefs.targetPresets(fresh);
            a.refreshScreen(wrapMain(a, "Settings", settingsPresets(a)));
        }));
        page.addView(a.scroll(col));
        return page;
    }

    static EditText dialogField(MainActivity a, LinearLayout parent,
                                String label, String value, boolean number) {
        parent.addView(Ui.text(a, label, 12.5f, a.palette.muted, true));
        parent.addView(Ui.spacer(a, 4));
        EditText input = smallInput(a, value, label);
        if (number) {
            input.setInputType(InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        }
        input.setLayoutParams(Ui.matchWrap());
        parent.addView(input);
        parent.addView(Ui.spacer(a, 10));
        return input;
    }

    static void editQualityPreset(MainActivity a, int index) {
        List<Logic.QualityPreset> list = a.prefs.qualityPresets();
        Logic.QualityPreset q = list.get(index);
        LinearLayout form = Ui.column(a);
        form.setPadding(0, 0, 0, 0);
        EditText name = dialogField(a, form, "Name", q.name, false);
        EditText height = dialogField(a, form,
            "Height (0 = original)", String.valueOf(q.height), true);
        EditText fps = dialogField(a, form,
            "Framerate (0 = original)", String.valueOf(q.fps), true);
        EditText percent = dialogField(a, form,
            "Size percent", String.valueOf(q.sizePercent), true);
        EditText audio = dialogField(a, form,
            "Audio kbps", String.valueOf(q.audioKbps), true);
        sheetDialog(a, "Edit " + q.name, form, "Save preset", () -> {
                try {
                    q.name = name.getText().toString().trim();
                    if (q.name.isEmpty()) q.name = "Preset";
                    q.height = clampInt(height, 0, 4320);
                    q.fps = clampInt(fps, 0, 240);
                    q.sizePercent = clampInt(percent, 5, 100);
                    q.audioKbps = clampInt(audio, 32, 512);
                    list.set(index, q);
                    a.prefs.qualityPresets(list);
                    a.toast("Preset saved.");
                } catch (Exception e) {
                    a.toast("Check the numbers. Preset was not saved.");
                }
                a.refreshScreen(wrapMain(a, "Settings", settingsPresets(a)));
            });
    }

    static int clampInt(EditText input, int min, int max) {
        int v = Integer.parseInt(input.getText().toString().trim());
        return Math.max(min, Math.min(max, v));
    }

    static void editTargetPreset(MainActivity a, int index) {
        List<Logic.TargetPreset> list = a.prefs.targetPresets();
        Logic.TargetPreset t = index >= 0
            ? list.get(index) : new Logic.TargetPreset("", 25);
        LinearLayout form = Ui.column(a);
        form.setPadding(0, 0, 0, 0);
        EditText name = dialogField(a, form, "Name", t.name, false);
        EditText size = dialogField(a, form, "Size (MB)",
            String.valueOf(t.sizeMb), true);
        sheetDialog(a, index >= 0 ? "Edit preset" : "Add preset",
            form, "Save preset", () -> {
                try {
                    String n = name.getText().toString().trim();
                    double mb = Double.parseDouble(
                        size.getText().toString().trim());
                    if (n.isEmpty() || mb <= 0 || mb > 8192) throw new Exception();
                    Logic.TargetPreset next = new Logic.TargetPreset(n, mb);
                    if (index >= 0) list.set(index, next);
                    else list.add(next);
                    a.prefs.targetPresets(list);
                    a.toast("Preset saved.");
                } catch (Exception e) {
                    a.toast("Check the name and size (up to 8192 MB).");
                }
                a.refreshScreen(wrapMain(a, "Settings", settingsPresets(a)));
            });
    }

    // ------------------------------------------------------------ Video / Audio

    static View settingsVideo(MainActivity a) {
        LinearLayout page = settingsPage(a, "Video");
        LinearLayout col = padded(a, Ui.column(a));
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(Ui.text(a, "Codec", 14.5f, a.palette.text, true));
        card.addView(Ui.spacer(a, 8));
        LinearLayout codecs = Ui.row(a);
        codecs.addView(Ui.chip(a, a.palette, "H.265 Efficient",
            a.prefs.h265(), v -> {
                a.prefs.h265(true);
                a.refreshScreen(wrapMain(a, "Settings", settingsVideo(a)));
            }));
        codecs.addView(Ui.chip(a, a.palette, "H.264 Compatible",
            !a.prefs.h265(), v -> {
                a.prefs.h265(false);
                a.refreshScreen(wrapMain(a, "Settings", settingsVideo(a)));
            }));
        card.addView(equalRow(a, codecs));
        card.addView(Ui.spacer(a, 8));
        card.addView(Ui.text(a, "Resolution", 14.5f, a.palette.text, true));
        card.addView(Ui.spacer(a, 8));
        LinearLayout resolutions = Ui.row(a);
        for (int h : new int[]{0, 2160, 1440, 1080, 720, 480}) {
            resolutions.addView(Ui.chip(a, a.palette,
                h == 0 ? "Original" : h + "p", a.prefs.height() == h,
                v -> {
                    a.prefs.height(h);
                    a.refreshScreen(wrapMain(a, "Settings", settingsVideo(a)));
                }));
        }
        card.addView(flowOf(a, resolutions));
        card.addView(Ui.spacer(a, 8));
        card.addView(Ui.text(a, "Framerate", 14.5f, a.palette.text, true));
        card.addView(Ui.spacer(a, 8));
        LinearLayout fpsRow = Ui.row(a);
        for (int f : new int[]{0, 60, 30, 24}) {
            fpsRow.addView(Ui.chip(a, a.palette,
                f == 0 ? "Original" : f + "fps", a.prefs.fps() == f,
                v -> {
                    a.prefs.fps(f);
                    a.refreshScreen(wrapMain(a, "Settings", settingsVideo(a)));
                }));
        }
        card.addView(flowOf(a, fpsRow));
        card.addView(Ui.spacer(a, 10));
        TextView ratioLabel = Ui.text(a,
            "Default target size ratio · " + a.prefs.targetRatio() + "%",
            14.5f, a.palette.text, true);
        card.addView(ratioLabel);
        card.addView(slider(a, a.prefs.targetRatio(), 100, Ui.VIOLET,
            value -> {
                a.prefs.targetRatio(Math.max(5, Math.round(value)));
                a.refreshScreen(wrapMain(a, "Settings", settingsVideo(a)));
            },
            value -> ratioLabel.setText(
                "Default target size ratio · "
                    + Math.max(5, Math.round(value)) + "%")));
        card.addView(Ui.text(a,
            "Quick Compress aims near this share of the original size.",
            12, a.palette.muted, false));
        col.addView(card);
        col.addView(Ui.spacer(a, 16));
        col.addView(resetButton(a, "Reset Video defaults", () -> {
            a.prefs.resetSection("video");
            a.refreshScreen(wrapMain(a, "Settings", settingsVideo(a)));
        }));
        page.addView(a.scroll(col));
        return page;
    }

    static View settingsAudio(MainActivity a) {
        LinearLayout page = settingsPage(a, "Audio");
        LinearLayout col = padded(a, Ui.column(a));
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(Ui.text(a, "Bitrate", 14.5f, a.palette.text, true));
        card.addView(Ui.spacer(a, 8));
        LinearLayout audioRow = Ui.row(a);
        for (int kb : new int[]{320, 256, 192, 128, 96}) {
            audioRow.addView(Ui.chip(a, a.palette, kb + "k",
                a.prefs.audioKbps() == kb, v -> {
                    a.prefs.audioKbps(kb);
                    a.refreshScreen(wrapMain(a, "Settings", settingsAudio(a)));
                }));
        }
        card.addView(flowOf(a, audioRow));
        card.addView(settingRow(a, "Mute by default",
            "Strip audio tracks on new jobs",
            toggle(a, a.prefs.mute(), on -> a.prefs.mute(on))));
        card.addView(Ui.spacer(a, 6));
        TextView volumeLabel = Ui.text(a,
            "Default audio volume · " + a.prefs.volumePercent() + "%",
            14.5f, a.palette.text, true);
        card.addView(volumeLabel);
        card.addView(slider(a, a.prefs.volumePercent(), 200, Ui.PINK,
            value -> {
                a.prefs.volumePercent(Math.round(value));
                a.refreshScreen(wrapMain(a, "Settings", settingsAudio(a)));
            },
            value -> volumeLabel.setText(
                "Default audio volume · " + Math.round(value) + "%")));
        card.addView(Ui.text(a,
            "100% is original volume. Higher can distort loud parts.",
            12, a.palette.muted, false));
        col.addView(card);
        col.addView(Ui.spacer(a, 16));
        col.addView(resetButton(a, "Reset Audio defaults", () -> {
            a.prefs.resetSection("audio");
            a.refreshScreen(wrapMain(a, "Settings", settingsAudio(a)));
        }));
        page.addView(a.scroll(col));
        return page;
    }

    static View settingsAppearance(MainActivity a) {
        LinearLayout page = settingsPage(a, "Appearance");
        LinearLayout col = padded(a, Ui.column(a));
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(Ui.text(a, "Theme", 14.5f, a.palette.text, true));
        card.addView(Ui.spacer(a, 8));
        LinearLayout themes = Ui.row(a);
        for (String t : new String[]{"Auto", "Light", "Dark"}) {
            themes.addView(Ui.chip(a, a.palette, t,
                t.equals(a.prefs.theme()), v -> {
                    a.prefs.theme(t);
                    a.applyTheme();
                    a.refreshScreen(wrapMain(a, "Settings",
                        settingsAppearance(a)));
                }));
        }
        card.addView(equalRow(a, themes));
        card.addView(settingRow(a, "Haptic feedback",
            "One light answer on main actions",
            toggle(a, a.prefs.haptics(), on -> a.prefs.haptics(on))));
        card.addView(settingRow(a, "Reduce motion",
            "Calm transitions, no travelling animation",
            toggle(a, a.prefs.reduceMotion(),
                on -> a.prefs.reduceMotion(on))));
        col.addView(card);
        col.addView(Ui.spacer(a, 16));

        // Live preview that actually shows the system: logo, chips,
        // PASS badge and tab pill in the chosen theme.
        LinearLayout preview = Ui.card(a, a.palette);
        preview.addView(Ui.sectionLabel(a, a.palette, "Preview"));
        preview.addView(Ui.spacer(a, 12));
        LinearLayout previewRow = Ui.row(a);
        Ui.LogoView previewLogo = Ui.logo(a, 46);
        previewLogo.setElevation(Ui.dp(a, 10));
        previewRow.addView(previewLogo);
        previewRow.addView(Ui.hSpacer(a, 12));
        LinearLayout previewCol = Ui.column(a);
        previewCol.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        previewCol.addView(Ui.text(a, "ZYRO Compress", 15,
            a.palette.text, true));
        previewCol.addView(Ui.text(a,
            a.prefs.theme() + " theme · Liquid Glass", 12,
            a.palette.muted, false));
        previewRow.addView(previewCol);
        previewRow.addView(Ui.passBadge(a, a.palette, true));
        preview.addView(previewRow);
        preview.addView(Ui.spacer(a, 14));
        LinearLayout sampleChips = Ui.row(a);
        TextView sampleA = Ui.chip(a, a.palette, "WhatsApp 16 MB",
            true, v -> {});
        sampleA.setClickable(false);
        sampleChips.addView(sampleA);
        TextView sampleB = Ui.chip(a, a.palette, "Discord 20 MB",
            false, v -> {});
        sampleB.setClickable(false);
        sampleChips.addView(sampleB);
        preview.addView(flowOf(a, sampleChips));
        preview.addView(Ui.spacer(a, 6));
        LinearLayout sampleBar = Ui.row(a);
        sampleBar.setBackground(Ui.glass(a, a.palette, 20));
        sampleBar.setPadding(Ui.dp(a, 6), Ui.dp(a, 6),
            Ui.dp(a, 6), Ui.dp(a, 6));
        String[] sampleTabs = {"Home", "Compress", "Files", "Settings"};
        String[] sampleIcons = {"home", "compress", "files", "settings"};
        for (int i = 0; i < sampleTabs.length; i++) {
            LinearLayout item = Ui.column(a);
            item.setGravity(Gravity.CENTER);
            item.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6));
            item.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (i == 0) {
                android.graphics.drawable.GradientDrawable selBg =
                    new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable
                            .Orientation.TL_BR,
                        new int[]{0x592F7BFF, 0x597C5CFF, 0x59E84FA3});
                selBg.setCornerRadius(Ui.dp(a, 15));
                item.setBackground(selBg);
            }
            item.addView(i == 0 ? Ui.icon(a, sampleIcons[i], 20)
                : Ui.icon(a, sampleIcons[i], 20, a.palette.muted));
            TextView sampleLabel = Ui.text(a, sampleTabs[i], 9.5f,
                i == 0 ? a.palette.text : a.palette.muted, true);
            sampleLabel.setGravity(Gravity.CENTER);
            sampleLabel.setSingleLine(true);
            sampleLabel.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
            item.addView(sampleLabel);
            sampleBar.addView(item);
        }
        preview.addView(sampleBar);
        col.addView(preview);
        col.addView(Ui.spacer(a, 16));
        LinearLayout designCard = Ui.card(a, a.palette);
        designCard.addView(Ui.sectionLabel(a, a.palette, "Design system"));
        designCard.addView(Ui.spacer(a, 10));
        designCard.addView(settingRow(a, "Liquid Glass",
            "Blue, violet and pink. No green, ever.",
            Ui.passBadge(a, a.palette, true, "LOCKED")));
        designCard.addView(settingRow(a, "Sheets",
            "Opaque with a dimmed backdrop, always readable.",
            Ui.passBadge(a, a.palette, true, "OPAQUE")));
        designCard.addView(settingRow(a, "Motion",
            a.prefs.reduceMotion()
                ? "Reduce motion is on. Calm switches."
                : "Subtle and instant. One screen at a time.",
            Ui.passBadge(a, a.palette, true, "CALM")));
        col.addView(designCard);
        page.addView(a.scroll(col));
        return page;
    }

    static View settingsUpdates(MainActivity a) {
        LinearLayout page = settingsPage(a, "Updates");
        LinearLayout col = padded(a, Ui.column(a));
        LinearLayout updates = Ui.card(a, a.palette);
        LinearLayout updHead = Ui.row(a);
        LinearLayout updCol = Ui.column(a);
        updCol.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        updCol.addView(Ui.text(a, "App updates", 15, a.palette.text, true));
        long lastCheck = Updater.lastCheckMs(a);
        String lastText = lastCheck > 0
            ? "Last checked " + new SimpleDateFormat(
                "d MMM, h:mm a", Locale.US).format(new Date(lastCheck))
            : "Not checked yet";
        updCol.addView(Ui.text(a,
            "Version " + Updater.currentVersionName(a) + "  ·  " + lastText,
            12, a.palette.muted, false));
        UpdateLogic.Release pending = Updater.pendingRelease(a);
        if (pending.usable()
                && pending.versionCode > Updater.currentVersionCode(a)) {
            String size = pending.apkSize > 0
                    ? "  \u2022  " + UpdateLogic.formatBytes(pending.apkSize)
                    : "";
            updCol.addView(Ui.text(a,
                "Available: version " + pending.versionName + size,
                12, a.palette.text, true));
        }
        updHead.addView(updCol);
        updates.addView(updHead);
        updates.addView(Ui.spacer(a, 10));
        a.updateActionBtn = Ui.tonalButton(a, a.palette,
            "Check for updates", v -> a.onUpdateActionClicked());
        a.updateActionBtn.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 44)));
        updates.addView(a.updateActionBtn);
        updates.addView(Ui.spacer(a, 8));
        String updStatus = Updater.stateMessage();
        a.updateStatusView = Ui.text(a,
            updStatus == null || updStatus.isEmpty()
                ? "Updates come direct from GitHub. Tools work offline; "
                    + "internet is used only for updates."
                : updStatus,
            12, a.palette.muted, false);
        updates.addView(a.updateStatusView);
        a.updateProgressBar = new ProgressBar(a, null,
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
            toggle(a, Updater.autoCheck(a),
                on -> Updater.setAutoCheck(a, on))));
        col.addView(updates);
        col.addView(Ui.spacer(a, 16));
        LinearLayout how = Ui.card(a, a.palette);
        how.addView(Ui.sectionLabel(a, a.palette, "How updates work"));
        how.addView(Ui.spacer(a, 10));
        String[] steps = {
            "1. The app checks the small update feed on GitHub.",
            "2. A banner shows the version and size first. Nothing "
                + "downloads without your tap, and Later is remembered.",
            "3. The file downloads once in the background, with progress "
                + "in the app and notification. Cancel keeps the part "
                + "already downloaded, so Retry resumes.",
            "4. Package and signature are verified before install, "
                + "so only a genuine Zyro update can replace the app.",
            "5. Your settings, history and videos stay exactly as they are.",
        };
        for (String step : steps) {
            how.addView(Ui.text(a, step, 12.5f, a.palette.muted, false));
            how.addView(Ui.spacer(a, 7));
        }
        col.addView(how);
        a.refreshUpdateButton();
        page.addView(a.scroll(col));
        return page;
    }

    static View settingsPremium(MainActivity a) {
        LinearLayout page = settingsPage(a, "Premium");
        LinearLayout col = padded(a, Ui.column(a));
        Ui.HeroView hero = new Ui.HeroView(a, true);
        hero.setLayoutParams(Ui.lp(
            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 118)));
        LinearLayout inner = Ui.column(a);
        inner.setPadding(Ui.dp(a, 20), Ui.dp(a, 18),
            Ui.dp(a, 20), Ui.dp(a, 18));
        inner.addView(Ui.spacedLabel(a, "ZYRO PREMIUM", 10.5f,
            0xD9FFFFFF, 0.22f));
        inner.addView(Ui.spacer(a, 6));
        inner.addView(Ui.text(a, "Coming soon", 24, Color.WHITE, true));
        inner.addView(Ui.text(a,
            "Everything in this version is free.", 13,
            0xEBFFFFFF, false));
        hero.addView(inner, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        col.addView(hero);
        col.addView(Ui.spacer(a, 16));
        LinearLayout card = Ui.card(a, a.palette);
        card.addView(Ui.sectionLabel(a, a.palette, "Free today"));
        card.addView(Ui.spacer(a, 10));
        String[] free = {
            "Platform Pass with measured PASS check",
            "Quick Compress, Custom Size, Batch and Smart Scan",
            "Trim, Resize, Convert, Speed, Extract Audio, To GIF",
            "No ads, no watermark, no locked tools",
        };
        for (String line : free) {
            LinearLayout row = Ui.row(a);
            row.addView(Ui.icon(a, "check", 17));
            row.addView(Ui.hSpacer(a, 10));
            row.addView(Ui.text(a, line, 13, a.palette.text, false));
            card.addView(row);
            card.addView(Ui.spacer(a, 9));
        }
        card.addView(Ui.text(a,
            "When Premium arrives it will be honest and optional, "
                + "and free tools will stay free. There is no purchase "
                + "button because there is nothing to buy yet.",
            12.5f, a.palette.muted, false));
        col.addView(card);
        page.addView(a.scroll(col));
        return page;
    }

    static View settingsAbout(MainActivity a) {
        LinearLayout page = settingsPage(a, "About");
        LinearLayout col = padded(a, Ui.column(a));
        LinearLayout about = Ui.card(a, a.palette);
        about.setPadding(Ui.dp(a, 16), Ui.dp(a, 16),
            Ui.dp(a, 16), Ui.dp(a, 14));
        about.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout logoRow = Ui.row(a);
        logoRow.setGravity(Gravity.CENTER);
        Ui.LogoView aboutLogo = Ui.logo(a, 54);
        aboutLogo.setElevation(Ui.dp(a, 10));
        logoRow.addView(aboutLogo);
        about.addView(logoRow);
        about.addView(Ui.spacer(a, 9));
        TextView name = Ui.text(a, "ZYRO Compress", 17, a.palette.text, true);
        name.setGravity(Gravity.CENTER);
        about.addView(name);
        TextView ver = Ui.text(a,
            "Version " + Updater.currentVersionName(a), 12,
            a.palette.muted, false);
        ver.setGravity(Gravity.CENTER);
        about.addView(ver);
        about.addView(Ui.spacer(a, 7));
        LinearLayout devRow = Ui.row(a);
        devRow.setGravity(Gravity.CENTER);
        devRow.addView(Ui.text(a, "Developer: ", 13, a.palette.muted, false));
        devRow.addView(Ui.gradientText(a, "Z.A.K.", 15));
        about.addView(devRow);
        about.addView(Ui.spacer(a, 12));
        LinearLayout actions = Ui.row(a);
        actions.setGravity(Gravity.CENTER);
        actions.addView(Ui.tonalButton(a, a.palette, "Share app", v -> {
            try {
                Intent intent = new Intent(Intent.ACTION_SEND);
                intent.setType("text/plain");
                intent.putExtra(Intent.EXTRA_TEXT,
                    "Zyro Compress: fit videos inside the WhatsApp "
                        + "16 MB limit, with a measured PASS check. "
                        + "https://github.com/ZyroPrimeTools/zyro-compress");
                a.startActivity(Intent.createChooser(intent, "Share app"));
            } catch (Exception ignored) {}
        }));
        actions.addView(Ui.tonalButton(a, a.palette, "Reset settings",
            v -> confirmDialog(a, "Reset all settings?",
                "Theme, presets, filename builder and defaults go back "
                    + "to the start. Your videos and history stay.",
                "Reset settings", () -> {
                    a.prefs.reset();
                    a.applyTheme();
                    a.toast("Settings reset.");
                    a.showMain("Settings");
                })));
        equalizeChildren(a, actions);
        about.addView(actions);
        col.addView(about);
        col.addView(Ui.spacer(a, 14));

        LinearLayout privacyCard = Ui.card(a, a.palette);
        privacyCard.setPadding(Ui.dp(a, 8), Ui.dp(a, 6),
            Ui.dp(a, 8), Ui.dp(a, 6));
        LinearLayout privacyRow = Ui.row(a);
        privacyRow.setPadding(Ui.dp(a, 8), Ui.dp(a, 11),
            Ui.dp(a, 8), Ui.dp(a, 11));
        privacyRow.addView(Ui.iconTile2(a, a.palette, "shield", 42));
        privacyRow.addView(Ui.hSpacer(a, 13));
        LinearLayout privacyCol = Ui.column(a);
        privacyCol.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        privacyCol.addView(Ui.text(a, "Privacy Policy", 15,
            a.palette.text, true));
        privacyCol.addView(Ui.text(a,
            "What stays on your phone, and what never leaves it",
            11.5f, a.palette.muted, false));
        privacyRow.addView(privacyCol);
        privacyRow.addView(Ui.icon(a, "chevron", 18, a.palette.muted));
        privacyRow.setContentDescription("Privacy Policy");
        privacyRow.setOnClickListener(v -> {
            a.hapticTick(v);
            a.setScreen(wrapMain(a, "Settings", settingsPrivacy(a)));
            a.setBackRoute("SettingsSub",
                () -> a.setScreen(wrapMain(a, "Settings",
                    settingsAbout(a))));
        });
        Ui.ripple(privacyRow, a.palette, 16);
        privacyCard.addView(privacyRow);
        col.addView(privacyCard);
        page.addView(a.scroll(col));
        return page;
    }

    /** Full privacy policy, professional and honest, in the app. */
    static View settingsPrivacy(MainActivity a) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader("Privacy Policy", () -> {
            a.setScreen(wrapMain(a, "Settings", settingsAbout(a)));
            a.setBackRoute("SettingsSub", () -> a.showMain("Settings"));
        }));
        LinearLayout col = padded(a, Ui.column(a));
        LinearLayout head = Ui.card(a, a.palette);
        LinearLayout headRow = Ui.row(a);
        headRow.addView(Ui.iconTile2(a, a.palette, "shield", 46));
        headRow.addView(Ui.hSpacer(a, 13));
        LinearLayout headCol = Ui.column(a);
        headCol.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        headCol.addView(Ui.text(a, "Your videos never leave this phone",
            15, a.palette.text, true));
        headCol.addView(Ui.text(a,
            "Zyro Compress works on-device. This page explains exactly "
                + "what the app does with data.",
            12, a.palette.muted, false));
        headRow.addView(headCol);
        head.addView(headRow);
        col.addView(head);
        col.addView(Ui.spacer(a, 14));

        String[][] sections = {
            {"What is processed on your phone",
             "Every video you compress, trim, resize, convert or turn "
                + "into a GIF is processed on this phone with the "
                + "Android hardware encoder. Thumbnails, sizes and "
                + "the PASS measurement are also calculated here."},
            {"What is never uploaded",
             "Your videos, photos, audio, filenames and history are "
                + "never uploaded anywhere. There is no account, no "
                + "login, no analytics, no tracking and no watermark."},
            {"Internet use",
             "Internet permission is used for one thing only: checking "
                + "and downloading app updates from the GitHub "
                + "repository ZyroPrimeTools/zyro-compress. Every tool "
                + "works fully offline. An update downloads only after "
                + "you tap Download, and its package and signature are "
                + "verified before install."},
            {"Permissions, and why",
             "Video access is asked only for Smart Scan, to list the "
                + "largest videos already on your device. Notification "
                + "permission is asked only when an update download "
                + "starts, to show its progress. Install permission is "
                + "used only to install an update you approved."},
            {"Where your data lives",
             "Settings, presets and compression history stay in the "
                + "app storage on this phone. Finished videos are saved "
                + "to the gallery folder you choose in Settings. Your "
                + "original files are never modified."},
            {"Deleting your data",
             "Clear history in Files to remove the job list, delete "
                + "finished files from Files or your gallery, reset "
                + "settings in About, or uninstall the app to remove "
                + "its settings and history completely."},
            {"Ads and Premium",
             "This version has no ads and no ads SDK, so no ad "
                + "company receives any data. Premium is not live yet "
                + "and nothing can be purchased. If that ever changes, "
                + "this policy will say so clearly before it happens."},
            {"Children and third parties",
             "The app is a general video tool and does not collect "
                + "personal data from anyone, including children. The "
                + "only third party the app talks to is GitHub, and "
                + "only for the update check described above."},
            {"Changes to this policy",
             "If a future version changes any of this, the change "
                + "will be written here and in the release notes before "
                + "you install that version."},
        };
        for (String[] section : sections) {
            LinearLayout card = Ui.card(a, a.palette);
            card.addView(Ui.text(a, section[0], 14.5f,
                a.palette.text, true));
            card.addView(Ui.spacer(a, 6));
            card.addView(Ui.text(a, section[1], 12.5f,
                a.palette.muted, false));
            col.addView(card);
            col.addView(Ui.spacer(a, 10));
        }
        TextView foot = Ui.text(a,
            "Developer: Z.A.K. · Zyro Compress "
                + Updater.currentVersionName(a),
            11.5f, a.palette.muted, false);
        foot.setGravity(Gravity.CENTER);
        col.addView(foot);
        page.addView(a.scroll(col));
        return page;
    }

    interface ToggleCallback { void onToggle(boolean on); }

    static View toggle(MainActivity a, boolean initial, ToggleCallback cb) {
        Ui.ToggleView pill = new Ui.ToggleView(a, a.palette, initial);
        Ui.pressable(pill);
        pill.setOnClickListener(v -> {
            boolean on = !pill.isOn();
            pill.setOn(on, a.motionEnabled());
            cb.onToggle(on);
            // Tick after the change, so switching haptics on answers
            // once and switching it off stays silent.
            a.hapticTick(v);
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
        if (trailing instanceof Ui.ToggleView) {
            row.setClickable(true);
            row.setContentDescription(title);
            row.setOnClickListener(v -> trailing.performClick());
        }
        return row;
    }

    // ------------------------------------------------------------ Setup

    static final class EncodeOptions {
        boolean h265;
        int height, fps, audioKbps;
        boolean mute;
        int volumePercent;
        int aspect = 0;          // 0 original, 169, 916, 11, 45
        int bitrateKbps = 0;     // 0 = auto from target/quality
        EncodeOptions(MainActivity a) {
            h265 = a.prefs.h265();
            height = a.prefs.height();
            fps = a.prefs.fps();
            audioKbps = a.prefs.audioKbps();
            mute = a.prefs.mute();
            volumePercent = a.prefs.volumePercent();
        }
    }

    /** Big board thumbnail card with play overlay and file meta. */
    static View bigVideoCard(MainActivity a, Store.VideoInfo info) {
        LinearLayout card = Ui.card(a, a.palette);
        card.setPadding(Ui.dp(a, 10), Ui.dp(a, 10),
            Ui.dp(a, 10), Ui.dp(a, 12));
        FrameLayout wrap = new FrameLayout(a);
        ImageView thumb = a.thumbView(info.uri, 340, 178);
        thumb.setLayoutParams(Ui.lp(
            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 178)));
        thumb.setClipToOutline(true);
        wrap.addView(thumb);
        FrameLayout playWrap = new FrameLayout(a);
        playWrap.setBackground(Ui.solid(a, 0x59000000, 999));
        Ui.IconView play = Ui.icon(a, "play", 24, Color.WHITE);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
            Ui.dp(a, 24), Ui.dp(a, 24));
        plp.gravity = Gravity.CENTER;
        playWrap.addView(play, plp);
        FrameLayout.LayoutParams pwlp = new FrameLayout.LayoutParams(
            Ui.dp(a, 54), Ui.dp(a, 54));
        pwlp.gravity = Gravity.CENTER;
        wrap.addView(playWrap, pwlp);
        TextView dur = Ui.text(a, Logic.formatDuration(info.durationMs),
            11, Color.WHITE, true);
        dur.setBackground(Ui.solid(a, 0x99000000, 999));
        dur.setPadding(Ui.dp(a, 8), Ui.dp(a, 3), Ui.dp(a, 8), Ui.dp(a, 3));
        FrameLayout.LayoutParams durLp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        durLp.gravity = Gravity.BOTTOM | Gravity.END;
        durLp.setMargins(0, 0, Ui.dp(a, 10), Ui.dp(a, 10));
        wrap.addView(dur, durLp);
        final boolean[] playing = {false};
        wrap.setOnClickListener(v -> {
            if (playing[0]) return;
            playing[0] = true;
            VideoView video = new VideoView(a);
            video.setVideoURI(info.uri);
            video.setLayoutParams(Ui.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 178)));
            wrap.removeAllViews();
            wrap.addView(video);
            FrameLayout badge = new FrameLayout(a);
            badge.setBackground(Ui.solid(a, 0x59000000, 999));
            Ui.IconView badgeIcon = Ui.icon(a, "play", 20, Color.WHITE);
            FrameLayout.LayoutParams bilp = new FrameLayout.LayoutParams(
                Ui.dp(a, 20), Ui.dp(a, 20));
            bilp.gravity = Gravity.CENTER;
            badge.addView(badgeIcon, bilp);
            FrameLayout.LayoutParams blp2 = new FrameLayout.LayoutParams(
                Ui.dp(a, 44), Ui.dp(a, 44));
            blp2.gravity = Gravity.CENTER;
            badge.setVisibility(View.GONE);
            wrap.addView(badge, blp2);
            video.setOnPreparedListener(mp -> video.start());
            video.setOnCompletionListener(mp -> {
                playing[0] = false;
                badge.setVisibility(View.VISIBLE);
            });
            video.setOnClickListener(vv -> {
                a.hapticTick(vv);
                if (video.isPlaying()) {
                    video.pause();
                    badge.setVisibility(View.VISIBLE);
                } else {
                    video.start();
                    badge.setVisibility(View.GONE);
                }
            });
        });
        card.addView(wrap);
        card.addView(Ui.spacer(a, 11));
        LinearLayout metaRow = Ui.row(a);
        LinearLayout metaCol = Ui.column(a);
        metaCol.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView name = Ui.text(a, info.name, 13.5f, a.palette.text, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        metaCol.addView(name);
        String meta = Logic.formatBytesUnit(info.sizeBytes, a.prefs.units())
            + " · " + info.resolutionLabel() + " · "
            + Logic.formatDuration(info.durationMs);
        if (a.prefs.showBitrate() && info.bitrate > 0) {
            meta += " · " + (info.bitrate / 1000) + " kbps";
        }
        metaCol.addView(Ui.text(a, meta, 11.5f, a.palette.muted, false));
        metaRow.addView(metaCol);
        metaRow.addView(Ui.logo(a, 34));
        card.addView(metaRow);
        return card;
    }

    /** Setup/tool hero: real preview player plus file meta. */
    static View playerCard(MainActivity a, Store.VideoInfo info) {
        LinearLayout card = Ui.card(a, a.palette);
        card.setPadding(Ui.dp(a, 10), Ui.dp(a, 10),
            Ui.dp(a, 10), Ui.dp(a, 12));
        boolean portrait = info.height > info.width;
        card.addView(Ui.player(a, a.palette, info.uri,
            portrait ? 300 : 210));
        card.addView(Ui.spacer(a, 11));
        LinearLayout metaRow = Ui.row(a);
        LinearLayout metaCol = Ui.column(a);
        metaCol.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView name = Ui.text(a, info.name, 13.5f, a.palette.text, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        metaCol.addView(name);
        String meta = Logic.formatBytesUnit(info.sizeBytes, a.prefs.units())
            + " \u00b7 " + info.width + "x" + info.height
            + " \u00b7 " + info.resolutionLabel()
            + " \u00b7 " + Logic.formatDuration(info.durationMs);
        metaCol.addView(Ui.text(a, meta, 11.5f, a.palette.muted, false));
        metaRow.addView(metaCol);
        metaRow.addView(Ui.logo(a, 34));
        card.addView(metaRow);
        return card;
    }

    static View platformChip(MainActivity a, String glyph, String name,
                             String size, boolean selected, Runnable click) {
        LinearLayout chip = Ui.column(a);
        chip.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, 58), 1f));
        chip.setPadding(Ui.dp(a, 11), Ui.dp(a, 9),
            Ui.dp(a, 10), Ui.dp(a, 9));
        chip.setBackground(selected ? Ui.gradient(a, 15)
            : Ui.glass(a, a.palette, 15));
        LinearLayout top = Ui.row(a);
        if ("All presets".equals(name)) {
            top.addView(Ui.icon(a, "sliders", 17,
                selected ? Color.WHITE : Ui.VIOLET));
        } else if ("Exact MB".equals(name)) {
            top.addView(Ui.platformIcon(a, "target", 17, selected));
        } else {
            top.addView(Ui.platformIcon(a,
                Logic.platformIconKey(name), 17, selected));
        }
        top.addView(Ui.hSpacer(a, 6));
        TextView nameView = Ui.text(a, name, 12.5f,
            selected ? Color.WHITE : a.palette.text, true);
        nameView.setSingleLine(true);
        nameView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        top.addView(nameView);
        chip.addView(top);
        chip.addView(Ui.spacer(a, 2));
        chip.addView(Ui.text(a, size, 11,
            selected ? 0xEBFFFFFF : a.palette.muted, false));
        chip.setContentDescription(name + " " + size
            + (selected ? ", selected" : ""));
        chip.setSelected(selected);
        chip.setOnClickListener(v -> { a.hapticTick(v); click.run(); });
        Ui.ripple(chip, a.palette, 15);
        return chip;
    }

    static String platformGlyph(String name) {
        switch (name) {
            case "WhatsApp": return "share";
            case "Telegram": return "arrow";
            case "Instagram": return "gif";
            case "YT Shorts": return "play";
            case "TikTok": return "audio";
            case "Discord": return "batch";
            case "Email": return "files";
            case "X": return "x";
            default: return "check";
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
        col.addView(equalRow(a, codecs));
        col.addView(Ui.spacer(a, 6));

        col.addView(Ui.sectionLabel(a, a.palette, "Resolution"));
        col.addView(Ui.spacer(a, 8));
        LinearLayout resolutions = Ui.row(a);
        for (int h : new int[]{0, 2160, 1440, 1080, 720, 480, 360}) {
            if (h != 0 && h >= Logic.shortSide(info.width, info.height)) {
                continue;
            }
            resolutions.addView(Ui.chip(a, a.palette,
                h == 0 ? "Original" : h + "p", opts.height == h,
                v -> { opts.height = h; onChange.run(); }));
        }
        col.addView(flowOf(a, resolutions));
        col.addView(Ui.spacer(a, 6));

        col.addView(Ui.sectionLabel(a, a.palette, "Frame rate"));
        col.addView(Ui.spacer(a, 8));
        LinearLayout fpsRow = Ui.row(a);
        for (int f : new int[]{0, 60, 30, 24}) {
            fpsRow.addView(Ui.chip(a, a.palette,
                f == 0 ? "Original" : f + "fps", opts.fps == f,
                v -> { opts.fps = f; onChange.run(); }));
        }
        col.addView(flowOf(a, fpsRow));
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
        col.addView(flowOf(a, audioRow));
        col.addView(Ui.spacer(a, 8));
        TextView volumeLabel = Ui.text(a,
            "Volume · " + opts.volumePercent + "%",
            12.5f, a.palette.muted, true);
        col.addView(volumeLabel);
        col.addView(slider(a, opts.volumePercent, 200, Ui.PINK,
            value -> {
                opts.volumePercent = Math.round(value);
                onChange.run();
            },
            value -> volumeLabel.setText(
                "Volume · " + Math.round(value) + "%")));
        col.addView(Ui.spacer(a, 10));
        col.addView(Ui.sectionLabel(a, a.palette, "Aspect ratio"));
        col.addView(Ui.spacer(a, 8));
        LinearLayout aspectRow = Ui.row(a);
        for (int asp : new int[]{0, 169, 916, 11, 45}) {
            aspectRow.addView(Ui.chip(a, a.palette,
                Logic.aspectLabel(asp), opts.aspect == asp,
                v -> { opts.aspect = asp; onChange.run(); }));
        }
        col.addView(flowOf(a, aspectRow));
        if (opts.aspect != 0) {
            int[] cropped = Logic.aspectSize(info.width, info.height,
                opts.height, opts.aspect);
            col.addView(Ui.text(a,
                "Cropped to " + cropped[0] + "x" + cropped[1]
                    + ". Nothing is stretched or upscaled.",
                12, a.palette.muted, false));
        }
        col.addView(Ui.spacer(a, 10));
        col.addView(Ui.sectionLabel(a, a.palette, "Advanced bitrate"));
        col.addView(Ui.spacer(a, 8));
        LinearLayout bitRow = Ui.row(a);
        for (int kb : new int[]{0, 1000, 2000, 4000, 8000}) {
            bitRow.addView(Ui.chip(a, a.palette,
                kb == 0 ? "Auto" : (kb / 1000) + " Mbps",
                opts.bitrateKbps == kb,
                v -> { opts.bitrateKbps = kb; onChange.run(); }));
        }
        col.addView(flowOf(a, bitRow));
        col.addView(Ui.spacer(a, 10));
        LinearLayout metaRow = Ui.row(a);
        metaRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout metaCol = Ui.column(a);
        metaCol.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        metaCol.addView(Ui.text(a, "Metadata stripped", 13.5f,
            a.palette.text, true));
        metaCol.addView(Ui.text(a,
            "Every output is written fresh. Location and device "
                + "info are never copied.",
            12, a.palette.muted, false));
        metaRow.addView(metaCol);
        metaRow.addView(Ui.passBadge(a, a.palette, true, "PRIVATE"));
        col.addView(metaRow);
        return col;
    }

    /**
     * Quality in target mode caps resolution and audio. It never
     * changes the target size itself, so it cannot blow the limit.
     */
    static void applyQuality(SetupState state, String quality,
                             Store.VideoInfo info) {
        int side = Logic.shortSide(info.width, info.height);
        if ("Smallest".equals(quality)) {
            if (side > 720) state.opts.height = 720;
            if (!state.opts.mute && state.opts.audioKbps > 128) {
                state.opts.audioKbps = 128;
            }
        } else if ("Balanced".equals(quality)) {
            if (side > 1080
                    && (state.opts.height == 0 || state.opts.height > 1080)) {
                state.opts.height = 1080;
            }
            if (!state.opts.mute && state.opts.audioKbps > 192) {
                state.opts.audioKbps = 192;
            }
        }
    }

    static void setup(MainActivity a, Store.VideoInfo info, String mode) {
        setupPlatform(a, info, Logic.PLATFORMS[0], mode);
    }

    /** Hero icon tap: that exact platform preselected in setup. */
    static void setupPlatform(MainActivity a, Store.VideoInfo info,
                              Logic.Platform platform) {
        setupPlatform(a, info, platform, "Platform");
    }

    static void setupPlatform(MainActivity a, Store.VideoInfo info,
                              Logic.Platform platform, String mode) {
        SetupState state = new SetupState();
        state.platform = platform;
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
        boolean qualityTab;
        int qualityPreset = 1;
        long targetPresetBytes = 0;
        String targetPresetName = "";
    }

    static void renderSetup(MainActivity a, Store.VideoInfo info,
                            String mode, SetupState state) {
        LinearLayout page = Ui.column(a);
        String title = "Platform".equals(mode) ? "Platform Pass"
            : "Quick".equals(mode) ? "Quick Compress" : "Custom Size";
        page.addView(a.backHeader(title, () -> a.showMain("Compress")));
        LinearLayout col = padded(a, Ui.column(a));
        col.addView(playerCard(a, info));
        col.addView(Ui.spacer(a, 14));

        Runnable rebuild = () -> { a.markRefresh(); renderSetup(a, info, mode, state); };

        // Smart detection + one-tap Smart Best, our own lane.
        Logic.SmartBest best = Logic.smartBest(info.width, info.height,
            0, info.sizeBytes, info.durationMs);
        LinearLayout smartCard = Ui.card(a, a.palette);
        LinearLayout smartHead = Ui.row(a);
        smartHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView smartTitle = Ui.text(a,
            info.resolutionLabel() + " video detected", 14.5f,
            a.palette.text, true);
        smartTitle.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        smartHead.addView(smartTitle);
        smartHead.addView(Ui.passBadge(a, a.palette, true, "SMART BEST"));
        smartCard.addView(smartHead);
        smartCard.addView(Ui.spacer(a, 6));
        smartCard.addView(Ui.text(a, best.reason, 12.5f,
            a.palette.muted, false));
        smartCard.addView(Ui.spacer(a, 12));
        LinearLayout smartRow = Ui.row(a);
        smartRow.addView(Ui.tonalButton(a, a.palette, "Apply Smart Best",
            v -> {
                a.haptic(v);
                state.quality = best.quality;
                state.opts.h265 = best.h265;
                state.opts.height = best.capShortSide;
                state.opts.fps = best.fps;
                state.opts.audioKbps = best.audioKbps;
                state.opts.mute = false;
                state.opts.aspect = 0;
                state.opts.bitrateKbps = 0;
                rebuild.run();
            }));
        smartRow.addView(Ui.hSpacer(a, 10));
        smartRow.addView(Ui.tonalButton(a, a.palette, "Trim first",
            v -> tool(a, info, "Trim")));
        equalizeChildren(a, smartRow);
        smartCard.addView(smartRow);
        col.addView(smartCard);
        col.addView(Ui.spacer(a, 16));

        if (a.prefs.showPresetTabs() && !"Custom".equals(mode)) {
            LinearLayout tabs = Ui.row(a);
            tabs.setBackground(Ui.glass(a, a.palette, 15));
            tabs.setPadding(Ui.dp(a, 5), Ui.dp(a, 5),
                Ui.dp(a, 5), Ui.dp(a, 5));
            String[] tabNames = {"Target size", "Quality presets"};
            for (int i = 0; i < tabNames.length; i++) {
                final boolean qualitySide = i == 1;
                TextView tab = Ui.text(a, tabNames[i], 13,
                    state.qualityTab == qualitySide
                        ? Color.WHITE : a.palette.muted, true);
                tab.setGravity(Gravity.CENTER);
                if (state.qualityTab == qualitySide) {
                    tab.setBackground(Ui.gradient(a, 12));
                }
                tab.setLayoutParams(new LinearLayout.LayoutParams(
                    0, Ui.dp(a, 40), 1f));
                Ui.pressable(tab);
                tab.setOnClickListener(v -> {
                    a.hapticTick(v);
                    state.qualityTab = qualitySide;
                    rebuild.run();
                });
                tabs.addView(tab);
            }
            col.addView(tabs);
            col.addView(Ui.spacer(a, 16));
        }

        if (state.qualityTab && !"Custom".equals(mode)) {
            col.addView(sectionHead(a, "Quality presets", "Edit",
                () -> {
                    a.setScreen(wrapMain(a, "Settings",
                        settingsPresets(a)));
                    a.setBackRoute("SettingsSub", rebuild);
                }));
            col.addView(Ui.spacer(a, 11));
            List<Logic.QualityPreset> presets = a.prefs.qualityPresets();
            if (state.qualityPreset >= presets.size()) {
                state.qualityPreset = 0;
            }
            for (int i = 0; i < presets.size(); i++) {
                Logic.QualityPreset q = presets.get(i);
                LinearLayout card = Ui.card(a, a.palette);
                card.setPadding(Ui.dp(a, 16), Ui.dp(a, 13),
                    Ui.dp(a, 16), Ui.dp(a, 13));
                if (state.qualityPreset == i) {
                    card.setBackground(Ui.gradient(a, 22));
                }
                LinearLayout row = Ui.row(a);
                LinearLayout textCol = Ui.column(a);
                textCol.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                boolean sel = state.qualityPreset == i;
                textCol.addView(Ui.text(a, q.name, 15,
                    sel ? Color.WHITE : a.palette.text, true));
                textCol.addView(Ui.text(a, q.summary(), 12,
                    sel ? 0xEBFFFFFF : a.palette.muted, false));
                row.addView(textCol);
                if (sel) row.addView(Ui.icon(a, "check", 20, Color.WHITE));
                card.addView(row);
                final int index = i;
                Ui.ripple(card, a.palette, 22);
                card.setOnClickListener(v -> {
                    a.hapticTick(v);
                    state.qualityPreset = index;
                    state.opts.height = q.height;
                    state.opts.fps = q.fps;
                    state.opts.audioKbps = q.audioKbps;
                    state.opts.mute = false;
                    rebuild.run();
                });
                col.addView(card);
                col.addView(Ui.spacer(a, 10));
            }
        } else if ("Quick".equals(mode)) {
            col.addView(Ui.text(a, "Quality", 15, a.palette.text, true));
            col.addView(Ui.spacer(a, 10));
            LinearLayout qRow = Ui.row(a);
            for (String q : new String[]{"High", "Balanced", "Smallest"}) {
                qRow.addView(Ui.chip(a, a.palette, q, q.equals(state.quality),
                    v -> {
                        state.quality = q;
                        applyQuality(state, q, info);
                        rebuild.run();
                    }));
            }
            col.addView(equalRow(a, qRow));
            col.addView(Ui.text(a,
                "High".equals(state.quality)
                    ? "Original resolution, gentle squeeze."
                    : "Smallest".equals(state.quality)
                        ? "720p cap, smallest file."
                        : "1080p cap, best balance.",
                12, a.palette.muted, false));
        } else {
            col.addView(Ui.text(a, "Select platform", 15,
                a.palette.text, true));
            col.addView(Ui.spacer(a, 11));
            for (int i = 0; i < Logic.PLATFORMS.length; i += 3) {
                LinearLayout row = Ui.row(a);
                row.setGravity(Gravity.TOP);
                for (int j = i; j < Math.min(i + 3, Logic.PLATFORMS.length); j++) {
                    Logic.Platform pl = Logic.PLATFORMS[j];
                    if (j > i) row.addView(Ui.hSpacer(a, 10));
                    row.addView(platformChip(a, platformGlyph(pl.name),
                        pl.name,
                        pl.limitMb >= 1024
                            ? (pl.limitMb / 1024) + " GB"
                            : (int) pl.limitMb + " MB",
                        !state.exactMode && state.targetPresetBytes == 0
                            && state.platform == pl,
                        () -> {
                            state.platform = pl;
                            state.exactMode = false;
                            state.targetPresetBytes = 0;
                            rebuild.run();
                        }));
                }
                col.addView(row);
                col.addView(Ui.spacer(a, 10));
            }
            LinearLayout exactRow = Ui.row(a);
            exactRow.addView(platformChip(a, "custom", "Exact MB",
                "Your own target", state.exactMode, () -> {
                    state.exactMode = true;
                    state.targetPresetBytes = 0;
                    rebuild.run();
                }));
            exactRow.addView(Ui.hSpacer(a, 10));
            List<Logic.TargetPreset> saved = a.prefs.targetPresets();
            exactRow.addView(platformChip(a, "gauge",
                state.targetPresetBytes > 0
                    ? state.targetPresetName : "Saved presets",
                saved.isEmpty() ? "None saved"
                    : saved.size() + " to choose from",
                state.targetPresetBytes > 0, () -> {
                    if (saved.isEmpty()) {
                        a.toast("No saved presets yet. Add one in Settings.");
                        return;
                    }
                    LinearLayout list = Ui.column(a);
                    final Dialog[] sheetRef = new Dialog[1];
                    for (Logic.TargetPreset preset : saved) {
                        LinearLayout row = Ui.row(a);
                        row.setPadding(Ui.dp(a, 8), Ui.dp(a, 10),
                            Ui.dp(a, 8), Ui.dp(a, 10));
                        row.addView(Ui.platformIcon(a,
                            Logic.platformIconKey(preset.name), 24, false));
                        row.addView(Ui.hSpacer(a, 11));
                        LinearLayout textCol = Ui.column(a);
                        textCol.setLayoutParams(new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                        textCol.addView(Ui.text(a, preset.name, 14,
                            a.palette.text, true));
                        textCol.addView(Ui.text(a, preset.sizeLabel(), 12,
                            a.palette.muted, false));
                        row.addView(textCol);
                        row.setOnClickListener(v -> {
                            if (sheetRef[0] != null) sheetRef[0].dismiss();
                            state.targetPresetBytes = preset.bytes();
                            state.targetPresetName = preset.name;
                            state.exactMode = false;
                            rebuild.run();
                        });
                        Ui.ripple(row, a.palette, 14);
                        list.addView(row);
                    }
                    sheetRef[0] = sheetDialog(a, "Saved presets", list, "Close", null);
                }));
            exactRow.addView(Ui.hSpacer(a, 10));
            exactRow.addView(platformChip(a, "sliders", "All presets",
                saved.size() + " saved", false,
                () -> {
                    a.setScreen(wrapMain(a, "Settings",
                        settingsPresets(a)));
                    a.setBackRoute("SettingsSub", rebuild);
                }));
            col.addView(exactRow);
            if (state.exactMode) {
                col.addView(Ui.spacer(a, 12));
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
                input.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(
                        CharSequence s, int st, int c, int af) {}
                    @Override public void onTextChanged(
                        CharSequence s, int st, int b, int c) {
                        state.exactMb = s.toString();
                    }
                    @Override public void afterTextChanged(Editable s) {}
                });
                col.addView(input);
                col.addView(Ui.spacer(a, 10));
                col.addView(Ui.tonalButton(a, a.palette, "Apply size",
                    v -> rebuild.run()));
            }
            col.addView(Ui.spacer(a, 14));
            LinearLayout qualityRow = Ui.row(a);
            TextView qLabel = Ui.text(a, "Quality", 13,
                a.palette.muted, false);
            qLabel.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            qualityRow.addView(qLabel);
            qualityRow.addView(Ui.text(a, state.quality, 13,
                a.palette.text, true));
            col.addView(qualityRow);
            col.addView(Ui.spacer(a, 8));
            LinearLayout qChips = Ui.row(a);
            for (String q : new String[]{"High", "Balanced", "Smallest"}) {
                qChips.addView(Ui.chip(a, a.palette, q,
                    q.equals(state.quality),
                    v -> {
                        state.quality = q;
                        applyQuality(state, q, info);
                        rebuild.run();
                    }));
            }
            col.addView(equalRow(a, qChips));
        }

        // Numbers
        Long targetBytes = null;
        if (state.qualityTab && !"Custom".equals(mode)) {
            List<Logic.QualityPreset> presets = a.prefs.qualityPresets();
            int idx = Math.min(state.qualityPreset, presets.size() - 1);
            if (idx >= 0 && info.sizeBytes > 0) {
                targetBytes = info.sizeBytes
                    * presets.get(idx).sizePercent / 100;
            }
        } else if (!"Quick".equals(mode)) {
            if (state.targetPresetBytes > 0) {
                targetBytes = state.targetPresetBytes;
            } else if (state.exactMode) {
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
        int srcSide = Logic.shortSide(info.width, info.height);
        int effHeight = Logic.effectiveHeight(chosenHeight,
            srcSide > 0 ? srcSide : 1080);
        Logic.TargetPlan plan = targetBytes != null
            ? Logic.targetPlan(targetBytes, info.durationMs,
                audioBps, state.opts.mute)
            : null;
        int videoBitrate;
        int effectiveAudioBps = audioBps;
        if (plan != null) {
            videoBitrate = plan.videoBitrate;
            effectiveAudioBps = plan.audioBitrate;
        } else if ("Quick".equals(mode) && info.sizeBytes > 0) {
            long ratioTarget = info.sizeBytes * a.prefs.targetRatio() / 100;
            int byRatio = Logic.targetVideoBitrate(
                ratioTarget, info.durationMs, audioBps);
            int byQuality = Logic.suggestedBitrate(effHeight,
                state.opts.fps > 0 ? state.opts.fps : 30,
                state.opts.h265, state.quality);
            videoBitrate = Math.min(byRatio, byQuality);
        } else {
            videoBitrate = Logic.suggestedBitrate(effHeight,
                state.opts.fps > 0 ? state.opts.fps : 30,
                state.opts.h265, state.quality);
        }
        if (state.opts.bitrateKbps > 0 && plan == null) {
            videoBitrate = state.opts.bitrateKbps * 1000;
        }
        long estimate = plan != null ? plan.estimateBytes
            : Logic.estimateBytes(videoBitrate, audioBps, info.durationMs);
        boolean alreadyUnder = targetBytes != null
            && info.sizeBytes > 0 && info.sizeBytes <= targetBytes;
        boolean feasible = plan == null || plan.feasible || alreadyUnder;
        boolean lowBitrateWarn = feasible && targetBytes != null
            && videoBitrate < 250_000;
        if (!feasible) effHeight = Math.min(effHeight, 360);

        col.addView(Ui.spacer(a, 14));
        LinearLayout estimateCard = Ui.card(a, a.palette);
        LinearLayout estHead = Ui.row(a);
        TextView estTitle = Ui.text(a, "Estimated result", 14,
            a.palette.text, true);
        estTitle.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        estHead.addView(estTitle);
        if (targetBytes != null) {
            estHead.addView(feasible
                ? Ui.passBadge(a, a.palette, true)
                : Ui.passBadge(a, a.palette, false, "TOO LONG"));
        }
        estimateCard.addView(estHead);
        estimateCard.addView(Ui.spacer(a, 8));
        LinearLayout estRow = Ui.row(a);
        estRow.setGravity(Gravity.BOTTOM);
        estRow.addView(Ui.text(a, Logic.formatBytesUnit(info.sizeBytes, a.prefs.units()), 15,
            a.palette.muted, false));
        estRow.addView(Ui.text(a, "  →  ", 15, a.palette.muted, false));
        estRow.addView(Ui.gradientText(a, Logic.formatBytesUnit(estimate, a.prefs.units()), 26));
        estRow.addView(Ui.hSpacer(a, 8));
        TextView estMeta = Ui.text(a,
            effHeight + "p · " + (state.opts.h265 ? "H.265" : "H.264")
                + (a.prefs.showBitrate()
                    ? " · " + (videoBitrate / 1000) + " kbps" : ""),
            12, a.palette.muted, false);
        estMeta.setPadding(0, 0, 0, Ui.dp(a, 4));
        estRow.addView(estMeta);
        estimateCard.addView(estRow);
        estimateCard.addView(Ui.spacer(a, 8));
        String note;
        if (alreadyUnder) {
            note = "Already inside the limit. No compression needed, "
                + "a copy can be saved as it is.";
        } else if (!feasible) {
            note = "This video is "
                + Logic.formatDuration(info.durationMs)
                + " long. Even at the smallest settings (360p, no audio) "
                + "it will be about " + Logic.formatBytes(estimate)
                + ", so it cannot fit the "
                + Logic.formatBytes(targetBytes)
                + " limit. Trim it first, or choose a larger limit.";
        } else if (plan != null && plan.audioLowered) {
            note = plan.audioBitrate == 0
                ? "Audio will be removed so the file fits the limit. "
                    + "The final file will be measured and checked."
                : "Audio lowered to " + (plan.audioBitrate / 1000)
                    + "k so the file fits the limit. "
                    + "The final file will be measured and checked.";
        } else if (lowBitrateWarn) {
            note = "This target is very small for this length, "
                + "quality will drop a lot. It still fits the limit.";
        } else if (targetBytes != null) {
            note = "Final file will be measured and checked against the "
                + Logic.formatBytes(targetBytes) + " limit.";
        } else {
            note = "Estimate from chosen quality. "
                + "Final size is measured after.";
        }
        int smaller = Logic.smallerPercent(info.sizeBytes, estimate);
        if (info.sizeBytes > 0) {
            estimateCard.addView(Ui.text(a,
                smaller > 0 ? smaller + "% smaller than the original."
                    : "Not smaller than the original at these settings.",
                12.5f, smaller > 0 ? a.palette.text : Ui.PINK, true));
            estimateCard.addView(Ui.spacer(a, 6));
        }
        Logic.Guard guard = Logic.qualityGuard(info.sizeBytes, estimate,
            srcSide, effHeight, videoBitrate);
        if (guard.warning != null && !alreadyUnder) {
            estimateCard.addView(Ui.text(a, guard.warning, 12.5f,
                Ui.PINK, true));
            estimateCard.addView(Ui.spacer(a, 6));
        }
        estimateCard.addView(Ui.text(a, note, 12, a.palette.muted, false));
        col.addView(estimateCard);
        col.addView(Ui.spacer(a, 18));
        col.addView(optionsBlock(a, state.opts, info, rebuild));
        col.addView(Ui.spacer(a, 22));

        LinearLayout actionArea = Ui.column(a);
        actionArea.setPadding(Ui.dp(a, 20), Ui.dp(a, 10),
            Ui.dp(a, 20), Ui.dp(a, 14));
        actionArea.setBackground(Ui.sheetSurface(a, a.palette));
        final Long finalTarget = targetBytes;
        final int finalVideoBitrate = videoBitrate;
        final int effAudio = effectiveAudioBps;
        final int effH = effHeight;
        final int[] encodeSize = Logic.aspectSize(
            info.width, info.height, effHeight, state.opts.aspect);
        Runnable renderAction = () -> {
            actionArea.removeAllViews();
            if (a.jobError != null && !a.jobRunning) {
                actionArea.addView(Ui.text(a, a.jobError, 13, Ui.PINK, true));
                actionArea.addView(Ui.spacer(a, 12));
            }
            if (a.jobRunning) {
                actionArea.addView(jobCard(a, rebuild));
            } else {
                if (!feasible) {
                    TextView trimBtn = Ui.tonalButton(a, a.palette,
                        "Trim this video first",
                        v -> tool(a, info, "Trim"));
                    trimBtn.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 46)));
                    actionArea.addView(trimBtn);
                    actionArea.addView(Ui.spacer(a, 10));
                }
                String label = alreadyUnder ? "Save copy · already PASS"
                    : !feasible ? "Compress to smallest possible"
                    : "Compress Video  →";
                TextView button = Ui.primaryButton(a, label, v -> {
                    a.haptic(v);
                    String presetName = state.qualityTab
                        ? a.prefs.qualityPresets().get(Math.min(
                            state.qualityPreset,
                            a.prefs.qualityPresets().size() - 1)).name
                        : state.targetPresetBytes > 0
                            ? state.targetPresetName
                            : state.exactMode ? "Exact"
                            : state.platform.name;
                    String outName = a.buildOutputName(info, presetName,
                        "mp4", finalVideoBitrate / 1000,
                        effAudio / 1000,
                        effAudio == 0,
                        state.opts.h265, encodeSize[1], state.opts.fps);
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
                        spec.videoBitrate = finalVideoBitrate;
                        spec.audioBitrate = effAudio > 0
                            ? effAudio : 128_000;
                        spec.h265 = state.opts.h265;
                        spec.capShortSide = effH < srcSide ? effH : 0;
                        spec.cropToFit = state.opts.aspect != 0;
                        if (spec.cropToFit) {
                            spec.capShortSide = Math.max(spec.capShortSide,
                                Math.min(encodeSize[0], encodeSize[1]));
                        }
                        spec.sourceWidth = info.width;
                        spec.sourceHeight = info.height;
                        spec.targetWidth = (spec.capShortSide > 0
                            || spec.cropToFit) ? encodeSize[0] : 0;
                        spec.targetHeight = (spec.capShortSide > 0
                            || spec.cropToFit) ? encodeSize[1] : 0;
                        spec.frameRate = !feasible ? 24 : state.opts.fps;
                        spec.mute = state.opts.mute
                            || effAudio == 0;
                        spec.volumePercent = state.opts.volumePercent;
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
                    "Original file will not be changed.",
                    11.5f, a.palette.muted, false);
                foot.setGravity(Gravity.CENTER);
                actionArea.addView(foot);
            }
        };
        renderAction.run();

        android.widget.ScrollView setupScroll = a.scroll(col);
        setupScroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        page.addView(setupScroll);
        page.addView(actionArea);
        a.setBackRoute("Setup", () -> a.showMain("Compress"));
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
        int gifDurationSec = 5;
        int gifFps = 12;
        int gifWidth = 480;
        float gifStartSec = 0f;
    }

    static void tool(MainActivity a, Store.VideoInfo info, String toolName) {
        ToolState state = new ToolState();
        state.trimEndSec = Math.max(1f, info.durationMs / 1000f);
        for (int h : new int[]{1080, 720, 480, 360}) {
            if (h < Logic.shortSide(info.width, info.height)) {
                state.resizeHeight = h; break;
            }
        }
        state.convertH265 = !a.prefs.h265();
        renderTool(a, info, toolName, state);
    }

    static void renderTool(MainActivity a, Store.VideoInfo info,
                           String toolName, ToolState state) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader(toolName, () -> a.showMain("Compress")));
        LinearLayout col = padded(a, Ui.column(a));
        col.addView(playerCard(a, info));
        col.addView(Ui.spacer(a, 20));
        Runnable rebuild = () -> { a.markRefresh(); renderTool(a, info, toolName, state); };
        float durSec = Math.max(1f, info.durationMs / 1000f);

        switch (toolName) {
            case "Trim": {
                col.addView(trimStrip(a, info, state));
                col.addView(Ui.spacer(a, 14));
                TextView startLabel = Ui.sectionLabel(a, a.palette,
                    "Start · " + Logic.formatDuration(
                        (long) (state.trimStartSec * 1000)));
                col.addView(startLabel);
                col.addView(slider(a, state.trimStartSec, durSec, Ui.VIOLET,
                    value -> {
                        state.trimStartSec =
                            Math.min(value, state.trimEndSec - 1f);
                        rebuild.run();
                    },
                    value -> startLabel.setText("START · "
                        + Logic.formatDuration((long) (value * 1000)))));
                TextView endLabel = Ui.sectionLabel(a, a.palette,
                    "End · " + Logic.formatDuration(
                        (long) (state.trimEndSec * 1000)));
                col.addView(endLabel);
                col.addView(slider(a, state.trimEndSec, durSec, Ui.PINK,
                    value -> {
                        state.trimEndSec =
                            Math.max(value, state.trimStartSec + 1f);
                        rebuild.run();
                    },
                    value -> endLabel.setText("END · "
                        + Logic.formatDuration((long) (value * 1000)))));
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
                boolean anyResize = false;
                for (int h : new int[]{2160, 1440, 1080, 720, 480, 360}) {
                    if (h >= Logic.shortSide(info.width, info.height)) {
                        continue;
                    }
                    anyResize = true;
                    row.addView(Ui.chip(a, a.palette, h + "p",
                        state.resizeHeight == h,
                        v -> { state.resizeHeight = h; rebuild.run(); }));
                }
                if (anyResize) {
                    col.addView(flowOf(a, row));
                    col.addView(Ui.text(a,
                        "Aspect ratio stays the same. No upscale.",
                        12.5f, a.palette.muted, false));
                } else {
                    col.addView(Ui.text(a,
                        "This video is already at the smallest size. "
                            + "Resizing would only upscale it, so there "
                            + "is nothing to do here.",
                        12.5f, a.palette.muted, false));
                }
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
                col.addView(flowOf(a, row));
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
                col.addView(flowOf(a, row));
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
                col.addView(flowOf(a, row));
                col.addView(Ui.text(a,
                    "H.265 is smaller, H.264 plays everywhere. "
                        + "Resolution and length stay the same.",
                    12.5f, a.palette.muted, false));
                break;
            }
            case "To GIF": {
                TextView gifStartLabel = Ui.sectionLabel(a, a.palette,
                    "Start · " + Logic.formatDuration(
                        (long) (state.gifStartSec * 1000)));
                col.addView(gifStartLabel);
                col.addView(slider(a, state.gifStartSec,
                    Math.max(1f, durSec - state.gifDurationSec),
                    Ui.VIOLET, value -> {
                        state.gifStartSec = value;
                        rebuild.run();
                    },
                    value -> gifStartLabel.setText("START · "
                        + Logic.formatDuration((long) (value * 1000)))));
                col.addView(Ui.sectionLabel(a, a.palette, "Duration"));
                col.addView(Ui.spacer(a, 8));
                LinearLayout durRow = Ui.row(a);
                for (int d : new int[]{3, 5, 10}) {
                    durRow.addView(Ui.chip(a, a.palette, d + "s",
                        state.gifDurationSec == d, v -> {
                            state.gifDurationSec = d;
                            rebuild.run();
                        }));
                }
                col.addView(flowOf(a, durRow));
                col.addView(Ui.sectionLabel(a, a.palette, "Frame rate"));
                col.addView(Ui.spacer(a, 8));
                LinearLayout fpsRow = Ui.row(a);
                for (int f : new int[]{8, 12, 15}) {
                    fpsRow.addView(Ui.chip(a, a.palette, f + "fps",
                        state.gifFps == f, v -> {
                            state.gifFps = f;
                            rebuild.run();
                        }));
                }
                col.addView(flowOf(a, fpsRow));
                col.addView(Ui.sectionLabel(a, a.palette, "Width"));
                col.addView(Ui.spacer(a, 8));
                LinearLayout widthRow = Ui.row(a);
                for (int w : new int[]{320, 480, 640}) {
                    widthRow.addView(Ui.chip(a, a.palette, w + "px",
                        state.gifWidth == w, v -> {
                            state.gifWidth = w;
                            rebuild.run();
                        }));
                }
                col.addView(flowOf(a, widthRow));
                col.addView(Ui.text(a,
                    "Real frames from your video, saved as an animated "
                        + "GIF in Pictures/ZyroCompress.",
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
                    case "To GIF": label = "Create GIF"; break;
                    default: label = "Convert video";
                }
                actionArea.addView(Ui.primaryButton(a, label, v -> {
                    if ("Resize".equals(toolName)
                            && state.resizeHeight >= Logic.shortSide(
                                info.width, info.height)) {
                        a.toast("Already at the smallest size.");
                        return;
                    }
                    if ("To GIF".equals(toolName)) {
                        a.executeGifJob(info,
                            (long) (state.gifStartSec * 1000),
                            state.gifDurationSec, state.gifFps,
                            state.gifWidth,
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
                        return;
                    }
                    boolean audio = "Extract Audio".equals(toolName);
                    String outName = a.buildOutputName(info,
                        toolName.replace(' ', '_'),
                        audio ? "m4a" : "mp4", 0,
                        state.audioKbps, false, a.prefs.h265(),
                        info.height, 0);
                    int baseBitrate = Logic.suggestedBitrate(
                        Logic.shortSide(info.width, info.height) > 0
                            ? Logic.shortSide(info.width, info.height)
                            : 1080, 30,
                        a.prefs.h265(), "Balanced");
                    Engine.JobSpec spec = new Engine.JobSpec();
                    spec.input = info.uri;
                    spec.audioBitrate = a.prefs.audioKbps() * 1000;
                    spec.h265 = a.prefs.h265();
                    spec.volumePercent = a.prefs.volumePercent();
                    spec.mute = a.prefs.mute() && !audio;
                    spec.sourceWidth = info.width;
                    spec.sourceHeight = info.height;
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
                            spec.capShortSide = state.resizeHeight;
                            int[] resizeSize = Logic.encodeSize(
                                info.width, info.height,
                                state.resizeHeight);
                            spec.targetWidth = resizeSize[0];
                            spec.targetHeight = resizeSize[1];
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
                                Logic.shortSide(info.width, info.height) > 0
                                    ? Logic.shortSide(
                                        info.width, info.height)
                                    : 1080, 30,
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
        a.setBackRoute("Tool", () -> a.showMain("Compress"));
        a.setScreen(page);
    }

    /** Film strip of real frames with the selected range highlighted. */
    static View trimStrip(MainActivity a, Store.VideoInfo info,
                          ToolState state) {
        LinearLayout wrap = Ui.column(a);
        LinearLayout strip = Ui.row(a);
        strip.setBackground(Ui.glass(a, a.palette, 16));
        strip.setPadding(Ui.dp(a, 6), Ui.dp(a, 6),
            Ui.dp(a, 6), Ui.dp(a, 6));
        int frames = 6;
        float durSec = Math.max(1f, info.durationMs / 1000f);
        for (int i = 0; i < frames; i++) {
            final long atMs = (long) (info.durationMs * (i + 0.5f) / frames);
            ImageView frame = new ImageView(a);
            frame.setBackground(Ui.gradient(a, 10));
            frame.setScaleType(ImageView.ScaleType.CENTER_CROP);
            frame.setClipToOutline(true);
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                0, Ui.dp(a, 54), 1f);
            if (i > 0) flp.setMargins(Ui.dp(a, 4), 0, 0, 0);
            frame.setLayoutParams(flp);
            float atSec = atMs / 1000f;
            boolean inside = atSec >= state.trimStartSec
                && atSec <= state.trimEndSec;
            frame.setAlpha(inside ? 1f : 0.35f);
            a.thumbExecutor.execute(() -> {
                android.graphics.Bitmap bmp =
                    Store.frameAt(a, info.uri, atMs, 220);
                if (bmp != null) a.main.post(() -> frame.setImageBitmap(bmp));
            });
            strip.addView(frame);
        }
        wrap.addView(strip);
        wrap.addView(Ui.spacer(a, 8));
        FrameLayout rangeTrack = new FrameLayout(a);
        rangeTrack.setBackground(Ui.solid(a,
            a.palette.dark ? 0x26FFFFFF : 0x1A14142E, 999));
        rangeTrack.setLayoutParams(Ui.lp(
            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 7)));
        View rangeFill = new View(a);
        rangeFill.setBackground(Ui.gradient(a, 999));
        rangeTrack.addView(rangeFill);
        rangeTrack.post(() -> {
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                Math.max(8, (int) (rangeTrack.getWidth()
                    * (state.trimEndSec - state.trimStartSec) / durSec)),
                ViewGroup.LayoutParams.MATCH_PARENT);
            lp.setMargins((int) (rangeTrack.getWidth()
                * state.trimStartSec / durSec), 0, 0, 0);
            rangeFill.setLayoutParams(lp);
        });
        wrap.addView(rangeTrack);
        return wrap;
    }

    interface SliderCallback { void onValue(float value); }

    static SeekBar slider(MainActivity a, float value, float max,
                          int color, SliderCallback cb) {
        return slider(a, value, max, color, cb, null);
    }

    static SeekBar slider(MainActivity a, float value, float max,
                          int color, SliderCallback cb,
                          SliderCallback live) {
        SeekBar bar = new SeekBar(a);
        Ui.styleSeekBar(bar);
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
                    SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && live != null) {
                    live.onValue(progress / 1000f * max);
                }
            }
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
        page.addView(a.backHeader("Smart Scan", () -> a.showMain("Compress")));
        LinearLayout col = padded(a, Ui.column(a));
        page.addView(a.scroll(col));
        a.setBackRoute("Scan", () -> a.showMain("Compress"));
        a.setScreen(page);

        if (!a.hasScanPermission()) {
            LinearLayout empty = Ui.column(a);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setPadding(0, Ui.dp(a, 70), 0, 0);
            LinearLayout iconRow = Ui.row(a);
            iconRow.setGravity(Gravity.CENTER);
            iconRow.addView(Ui.iconTile2(a, a.palette, "scan", 64));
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
                v -> a.requestScanPermission(() -> {
                    if (a.hasScanPermission()) scan(a);
                    else a.toast("Video access is needed for Smart Scan.");
                })));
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
                    Ui.ripple(card, a.palette, 22);
                    card.setOnClickListener(v -> {
                        a.hapticTick(v);
                        setup(a, info, "Platform");
                    });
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
        Runnable rebuild = () -> { a.markRefresh(); renderBatch(a, infos, state); };

        long totalBytes = 0;
        for (Store.VideoInfo info : infos) totalBytes += info.sizeBytes;
        long estEach = state.usePlatform
            ? Math.min(totalBytes,
                state.platform.limitBytes() * infos.size())
            : totalBytes * 55 / 100;
        LinearLayout batchSummary = Ui.card(a, a.palette);
        LinearLayout sumRow = Ui.row(a);
        sumRow.setGravity(Gravity.CENTER);
        sumRow.addView(sizeColumn(a, String.valueOf(infos.size()),
            "selected", false));
        sumRow.addView(Ui.hSpacer(a, 22));
        sumRow.addView(sizeColumn(a, Logic.formatBytes(totalBytes),
            "total size", false));
        sumRow.addView(Ui.hSpacer(a, 22));
        sumRow.addView(sizeColumn(a, "~" + Logic.formatBytes(estEach),
            "est. output", true));
        batchSummary.addView(sumRow);
        batchSummary.addView(Ui.spacer(a, 8));
        TextView batchNote = Ui.text(a,
            "Metadata is stripped from every output. Originals stay.",
            12, a.palette.muted, false);
        batchNote.setGravity(Gravity.CENTER);
        batchSummary.addView(batchNote);
        col.addView(batchSummary);
        col.addView(Ui.spacer(a, 16));
        col.addView(Ui.sectionLabel(a, a.palette, "Same setting for all"));
        col.addView(Ui.spacer(a, 8));
        LinearLayout pRow = Ui.row(a);
        for (int i = 0; i < Logic.PLATFORMS.length; i++) {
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
        col.addView(flowOf(a, pRow));
        if (!state.usePlatform) {
            LinearLayout qRow = Ui.row(a);
            for (String q : new String[]{"High", "Balanced", "Smallest"}) {
                qRow.addView(Ui.chip(a, a.palette, q,
                    q.equals(state.quality),
                    v -> { state.quality = q; rebuild.run(); }));
            }
            col.addView(equalRow(a, qRow));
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
                row.addView(Ui.passBadge(a, a.palette, true));
            } else if (!state.started && !a.jobRunning
                    && infos.size() > 1) {
                final int idx = i;
                TextView remove = Ui.tonalButton(a, a.palette,
                    "Remove", v -> {
                        infos.remove(idx);
                        String[] next = new String[infos.size()];
                        int w = 0;
                        for (int k = 0; k < state.states.length; k++) {
                            if (k != idx) next[w++] = state.states[k];
                        }
                        state.states = next;
                        rebuild.run();
                    });
                remove.setTextColor(Ui.PINK);
                row.addView(remove);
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
        a.setBackRoute("Batch", () -> a.showMain("Compress"));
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
        int batchSide = Logic.shortSide(info.width, info.height);
        int effH = Logic.effectiveHeight(
            Logic.qualityHeightCap(state.quality),
            batchSide > 0 ? batchSide : 1080);
        Logic.TargetPlan batchPlan = limit != null
            ? Logic.targetPlan(limit, info.durationMs, audioBps,
                a.prefs.mute())
            : null;
        int bitrate = batchPlan != null
            ? batchPlan.videoBitrate
            : Logic.suggestedBitrate(effH, 30, a.prefs.h265(), state.quality);
        int batchAudioBps = batchPlan != null
            ? batchPlan.audioBitrate : audioBps;
        String outName = a.buildOutputName(info,
            state.usePlatform ? state.platform.name : "Batch", "mp4",
            bitrate / 1000, batchAudioBps / 1000,
            a.prefs.mute() || batchAudioBps == 0,
            a.prefs.h265(), effH, a.prefs.fps());
        Engine.JobSpec spec = new Engine.JobSpec();
        spec.input = info.uri;
        spec.videoBitrate = bitrate;
        spec.audioBitrate = batchAudioBps > 0 ? batchAudioBps : 128_000;
        spec.h265 = a.prefs.h265();
        spec.capShortSide = effH < batchSide ? effH : 0;
        spec.sourceWidth = info.width;
        spec.sourceHeight = info.height;
        int[] batchSize = Logic.encodeSize(info.width, info.height, effH);
        spec.targetWidth = spec.capShortSide > 0 ? batchSize[0] : 0;
        spec.targetHeight = spec.capShortSide > 0 ? batchSize[1] : 0;
        spec.volumePercent = a.prefs.volumePercent();
        spec.mute = a.prefs.mute() || batchAudioBps == 0;
        spec.frameRate = a.prefs.fps();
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
        Ui.LogoView resultLogo = Ui.logo(a, 76);
        resultLogo.setElevation(Ui.dp(a, 14));
        logoRow.addView(resultLogo);
        col.addView(logoRow);
        if (!data.celebrated) {
            data.celebrated = true;
            if (Boolean.TRUE.equals(data.pass)) a.haptic(col);
            if (a.motionEnabled()) {
                resultLogo.setAlpha(Logic.CONTENT_ALPHA);
                resultLogo.setScaleX(0.86f);
                resultLogo.setScaleY(0.86f);
                resultLogo.animate().scaleX(1f).scaleY(1f)
                    .setDuration(260)
                    .setInterpolator(
                        new android.view.animation.DecelerateInterpolator())
                    .withEndAction(() -> Ui.resetView(resultLogo))
                    .start();
            }
        }
        col.addView(Ui.spacer(a, 18));
        TextView headline = Ui.text(a,
            Boolean.TRUE.equals(data.pass) ? "PASS, ready to send"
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
        if (data.pass != null) head.addView(Ui.passBadge(a, a.palette, data.pass));
        card.addView(head);
        card.addView(Ui.spacer(a, 12));
        LinearLayout sizes = Ui.row(a);
        sizes.setGravity(Gravity.CENTER);
        sizes.addView(sizeColumn(a, Logic.formatBytesUnit(data.inputBytes, a.prefs.units()),
            "Before", false));
        TextView arrow = Ui.text(a, "  →  ", 20, a.palette.muted, false);
        sizes.addView(arrow);
        sizes.addView(sizeColumn(a, Logic.formatBytesUnit(data.outputBytes, a.prefs.units()),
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
        col.addView(Ui.spacer(a, 14));

        // Send Ready report: measured truth, not an estimate.
        LinearLayout sendCard = Ui.card(a, a.palette);
        LinearLayout sendHead = Ui.row(a);
        TextView sendTitle = Ui.text(a, "Send Ready report", 14.5f,
            a.palette.text, true);
        sendTitle.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sendHead.addView(sendTitle);
        sendHead.addView(data.pass == null
            ? Ui.passBadge(a, a.palette, true, "MEASURED")
            : Ui.passBadge(a, a.palette, data.pass));
        sendCard.addView(sendHead);
        sendCard.addView(Ui.spacer(a, 8));
        int sendPct = Logic.smallerPercent(data.inputBytes,
            data.outputBytes);
        sendCard.addView(Ui.text(a,
            "Real output " + Logic.formatBytes(data.outputBytes)
                + (sendPct > 0 ? ", " + sendPct + "% smaller" : "")
                + ". Metadata stripped. Original untouched.",
            12.5f, a.palette.muted, false));
        col.addView(sendCard);

        if (data.inputUri != null && data.outputUri != null
                && !data.audio && !data.gif) {
            col.addView(Ui.spacer(a, 14));
            LinearLayout cmpCard = Ui.card(a, a.palette);
            cmpCard.addView(Ui.text(a, "Before / after slider", 14.5f,
                a.palette.text, true));
            cmpCard.addView(Ui.spacer(a, 10));
            FrameLayout cmpWrap = new FrameLayout(a);
            cmpWrap.setClipToOutline(true);
            cmpWrap.setBackground(Ui.solid(a, 0xFF05050F, 16));
            ImageView before = a.thumbView(data.inputUri, 340, 170);
            before.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 170)));
            cmpWrap.addView(before);
            ImageView after = a.thumbView(data.outputUri, 340, 170);
            after.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 170)));
            after.setAlpha(0.5f);
            cmpWrap.addView(after);
            cmpCard.addView(cmpWrap);
            TextView cmpLabel = Ui.text(a,
                "Drag to blend original and compressed frames.",
                12, a.palette.muted, false);
            cmpCard.addView(Ui.spacer(a, 8));
            cmpCard.addView(cmpLabel);
            SeekBar blend = new SeekBar(a);
            Ui.styleSeekBar(blend);
            blend.setMax(100);
            blend.setProgress(50);
            blend.setContentDescription("Before after blend");
            blend.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override public void onProgressChanged(
                            SeekBar s, int progress, boolean fromUser) {
                        after.setAlpha(progress / 100f);
                        cmpLabel.setText(progress < 40
                            ? "Mostly original frame."
                            : progress > 60
                                ? "Mostly compressed frame."
                                : "Half original, half compressed.");
                    }
                    @Override public void onStartTrackingTouch(SeekBar s) {}
                    @Override public void onStopTrackingTouch(SeekBar s) {}
                });
            cmpCard.addView(blend);
            col.addView(cmpCard);
        }
        col.addView(Ui.spacer(a, 20));

        if (!data.saved) {
            col.addView(Ui.primaryButton(a, "Save to gallery", v -> {
                a.executor.execute(() -> {
                    Uri uri = a.saveResultNow(data);
                    a.main.post(() -> {
                        if (uri != null) {
                            a.toast("Saved to gallery.");
                            result(a, data);
                        } else {
                            a.toast("Could not save. Try again.");
                        }
                    });
                });
            }));
            col.addView(Ui.spacer(a, 10));
            TextView unsaved = Ui.text(a,
                "Auto-save is off, so this file is not in your gallery yet.",
                12, a.palette.muted, false);
            unsaved.setGravity(Gravity.CENTER);
            col.addView(unsaved);
            col.addView(Ui.spacer(a, 14));
        }
        String resultMime = data.gif ? "image/gif"
            : data.audio ? "audio/mp4" : "video/mp4";
        View.OnClickListener shareClick = v -> {
                if (data.outputUri == null) {
                    a.toast("File not found.");
                    return;
                }
                Intent intent = new Intent(Intent.ACTION_SEND);
                intent.setType(resultMime);
                intent.putExtra(Intent.EXTRA_STREAM, data.outputUri);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                a.startActivity(Intent.createChooser(intent, "Share"));
            };
        String shareLabel = data.gif ? "Share GIF"
            : data.audio ? "Share audio" : "Share video";
        if (data.saved) {
            col.addView(Ui.primaryButton(a, shareLabel, shareClick));
        } else {
            TextView shareBtn = Ui.tonalButton(a, a.palette, shareLabel,
                shareClick);
            shareBtn.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 54)));
            col.addView(shareBtn);
        }
        col.addView(Ui.spacer(a, 12));
        LinearLayout actions = Ui.row(a);
        TextView open = Ui.tonalButton(a, a.palette, "Open", v -> {
            if (data.outputUri == null) {
                a.toast("File not found.");
                return;
            }
            try {
                Intent intent = new Intent(Intent.ACTION_VIEW);
                intent.setDataAndType(data.outputUri, resultMime);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                a.startActivity(intent);
            } catch (Exception e) {
                a.toast("No player found for this file.");
            }
        });
        open.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, 54), 1f));
        actions.addView(open);
        if (!data.audio && !data.gif) {
            actions.addView(Ui.hSpacer(a, 12));
            TextView compareBtn = Ui.tonalButton(a, a.palette, "Compare",
                v -> compare(a, data.inputUri, data.outputUri));
            compareBtn.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(a, 54), 1f));
            actions.addView(compareBtn);
        }
        actions.addView(Ui.hSpacer(a, 12));
        TextView homeBtn = Ui.tonalButton(a, a.palette, "Home",
            v -> a.showMain("Home"));
        homeBtn.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, 54), 1f));
        actions.addView(homeBtn);
        col.addView(actions);

        page.addView(a.scroll(col));
        a.setBackRoute("Result", () -> a.showMain("Files"));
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
        page.addView(a.backHeader("Compare", () -> a.showMain("Compress")));
        LinearLayout col = padded(a, Ui.column(a));
        Runnable rebuild = () -> { a.markRefresh(); renderCompare(a, state); };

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
            final TextView[] playBtnRef = new TextView[1];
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
                    // In place: rebuilding would recreate both players
                    // and restart the videos from zero.
                    if (playBtnRef[0] != null) {
                        playBtnRef[0].setText(state.playing
                            ? "Pause both" : "Play both in sync");
                    }
                });
            playBtnRef[0] = playBtn;
            playBtn.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(a, 54), 1f));
            actions.addView(playBtn);
            actions.addView(Ui.hSpacer(a, 12));
            actions.addView(Ui.tonalButton(a, a.palette, "Swap", v -> {
                Uri tmp = state.original;
                state.original = state.compressed;
                state.compressed = tmp;
                state.playing = false;
                rebuild.run();
            }));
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
                if (playBtnRef[0] != null) {
                    playBtnRef[0].setText("Pause both");
                }
            }));
            for (int i = 0; i < actions.getChildCount(); i++) {
                View child = actions.getChildAt(i);
                if (child instanceof android.widget.TextView) {
                    LinearLayout.LayoutParams lp =
                        new LinearLayout.LayoutParams(
                            0, Ui.dp(a, Logic.DIALOG_BUTTON_HEIGHT_DP), 1f);
                    if (i > 0) lp.setMargins(Ui.dp(a, 12), 0, 0, 0);
                    child.setLayoutParams(lp);
                }
            }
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
        a.setBackRoute("Compare", () -> a.showMain("Compress"));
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
            LinearLayout playRow = Ui.row(a);
            playRow.setGravity(Gravity.CENTER);
            playRow.addView(Ui.icon(a, "play", 38, a.palette.muted));
            empty.addView(playRow);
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
