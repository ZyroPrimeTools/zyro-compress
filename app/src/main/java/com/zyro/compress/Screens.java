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
        col.setPadding(Ui.dp(a, 20), 0, Ui.dp(a, 20),
            Ui.dp(a, Logic.PAGE_BOTTOM_PAD_DP));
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
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            t.setAutoSizeTextTypeUniformWithConfiguration(
                Math.round(minSp), Math.round(maxSp), 1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        } else {
            // Auto-size text is API 26; older Android gets the
            // tested floor size, still one line, never clipped
            // by a larger size than the row can hold.
            t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                minSp);
        }
    }

    static View toolTile(MainActivity a, String icon, String title,
                         String subtitle, Runnable click) {
        LinearLayout card = Ui.card(a, a.palette);
        card.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, 100), 1f));
        card.setPadding(Ui.dp(a, 16), Ui.dp(a, 13),
            Ui.dp(a, 16), Ui.dp(a, 11));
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
            act.setGravity(Gravity.CENTER);
            act.setMinHeight(Ui.dp(a, Ui.TOUCH_MIN));
            act.setMinWidth(Ui.dp(a, Ui.TOUCH_MIN));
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

    /** 48dp checkbox with a drawn check, never colour alone. */
    static View checkBox(MainActivity a, boolean checked,
                         String description, Runnable click) {
        FrameLayout box = new FrameLayout(a);
        box.setLayoutParams(Ui.lp(Ui.dp(a, Ui.TOUCH_MIN),
            Ui.dp(a, Ui.TOUCH_MIN)));
        TextView mark = Ui.text(a, checked ? "\u2713" : "", 18,
            checked ? Color.WHITE : a.palette.muted, true);
        mark.setGravity(Gravity.CENTER);
        if (checked) {
            mark.setBackground(Ui.gradient(a, 10));
        } else {
            // Unchecked must read as a real empty box, not a faint
            // circle: clear border on a quiet surface.
            android.graphics.drawable.GradientDrawable empty =
                new android.graphics.drawable.GradientDrawable();
            empty.setColor(a.palette.dark ? 0x0DFFFFFF : 0x66FFFFFF);
            empty.setCornerRadius(Ui.dp(a, 10));
            empty.setStroke(Math.max(2, Ui.dp(a, 2)),
                a.palette.dark ? 0x66FFFFFF : 0x4D14142E);
            mark.setBackground(empty);
        }
        FrameLayout.LayoutParams mlp = new FrameLayout.LayoutParams(
            Ui.dp(a, 30), Ui.dp(a, 30));
        mlp.gravity = Gravity.CENTER;
        box.addView(mark, mlp);
        box.setContentDescription(description
            + (checked ? ", selected" : ", not selected"));
        box.setSelected(checked);
        Ui.ripple(box, a.palette, 14);
        Ui.pressable(box);
        box.setOnClickListener(v -> {
            a.hapticTick(v);
            click.run();
        });
        return box;
    }

    /**
     * Tool chooser for a video shared or opened into Zyro.
     * Nothing runs until the user picks a tool.
     */
    static void toolChooser(MainActivity a, Store.VideoInfo info) {
        if (a.sheetOpen) return;
        a.sheetOpen = true;
        Dialog dialog = new Dialog(a);
        dialog.setOnDismissListener(d -> a.sheetOpen = false);
        LinearLayout card = Ui.card(a, a.palette);
        card.setBackground(Ui.sheetSurface(a, a.palette));
        card.setElevation(Ui.dp(a, 18));
        card.setPadding(Ui.dp(a, 20), Ui.dp(a, 20),
            Ui.dp(a, 20), Ui.dp(a, 18));
        card.addView(Ui.text(a, "Open with Zyro Compress", 17,
            a.palette.text, true));
        card.addView(Ui.spacer(a, 4));
        TextView name = Ui.text(a, info.name + " · "
            + Logic.formatBytes(info.sizeBytes), 12.5f,
            a.palette.muted, false);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(name);
        card.addView(Ui.spacer(a, 14));
        String[][] tools = {
            {"check", "Platform Pass"},
            {"spark", "Quick Compress"},
            {"trim", "Trim"},
            {"resize", "Resize"},
            {"convert", "Convert"},
            {"speed", "Speed"},
            {"audio", "Extract Audio"},
            {"gif", "To GIF"},
        };
        for (String[] toolRow : tools) {
            LinearLayout row = Ui.row(a);
            row.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
            row.setPadding(Ui.dp(a, 8), Ui.dp(a, 6),
                Ui.dp(a, 8), Ui.dp(a, 6));
            row.addView(Ui.iconTile2(a, a.palette, toolRow[0], 40));
            row.addView(Ui.hSpacer(a, 13));
            TextView label = Ui.text(a, toolRow[1], 15,
                a.palette.text, true);
            label.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(label);
            row.addView(Ui.icon(a, "chevron", 18, a.palette.muted));
            row.setContentDescription(toolRow[1]);
            Ui.ripple(row, a.palette, 16);
            final String chosen = toolRow[1];
            row.setOnClickListener(v -> {
                a.hapticTick(v);
                dialog.dismiss();
                if ("Platform Pass".equals(chosen)) {
                    setup(a, info, "Platform");
                } else if ("Quick Compress".equals(chosen)) {
                    setup(a, info, "Quick");
                } else {
                    tool(a, info, chosen);
                }
            });
            card.addView(row);
        }
        card.addView(Ui.spacer(a, 14));
        card.addView(Ui.tonalButtonFull(a, a.palette, "Cancel",
            v -> dialog.dismiss()));
        dialog.setContentView(card);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(
                (int) (a.getResources().getDisplayMetrics()
                    .widthPixels * 0.92),
                ViewGroup.LayoutParams.WRAP_CONTENT);
            android.view.WindowManager.LayoutParams attrs =
                dialog.getWindow().getAttributes();
            attrs.dimAmount = Logic.SHEET_DIM;
            dialog.getWindow().setAttributes(attrs);
            dialog.getWindow().addFlags(
                android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        dialog.show();
        card.setAlpha(Logic.CONTENT_ALPHA);
        if (a.motionEnabled()) {
            card.setTranslationY(Ui.dp(a, 14));
            card.animate().translationY(0f).setDuration(200)
                .setInterpolator(
                    new android.view.animation.DecelerateInterpolator())
                .withEndAction(() -> Ui.resetView(card))
                .start();
        }
    }

    static View emptyState(MainActivity a, String icon, String title,
                           String body, String button, Runnable click) {
        LinearLayout card = Ui.card(a, a.palette);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(Ui.dp(a, 20), Ui.dp(a, 18),
            Ui.dp(a, 20), Ui.dp(a, 18));
        LinearLayout iconRow = Ui.row(a);
        iconRow.setGravity(Gravity.CENTER);
        iconRow.addView(Ui.iconTile2(a, a.palette, icon, 52));
        card.addView(iconRow);
        card.addView(Ui.spacer(a, 11));
        TextView t = Ui.text(a, title, 17, a.palette.text, true);
        t.setGravity(Gravity.CENTER);
        card.addView(t);
        card.addView(Ui.spacer(a, 6));
        TextView bodyView = Ui.text(a, body, 12.5f, a.palette.muted, false);
        bodyView.setGravity(Gravity.CENTER);
        card.addView(bodyView);
        if (button != null) {
            card.addView(Ui.spacer(a, 13));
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
                    new LinearLayout.LayoutParams(0, Ui.dp(a, Ui.TOUCH_MIN), 1f);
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
                0, Ui.dp(a, Ui.TOUCH_MIN), 1f);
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
        card.addView(Ui.spacer(a, 8));
        TextView eta = Ui.text(a, Logic.etaLabel(a.jobEtaMs), 12,
            a.palette.muted, false);
        card.addView(eta);
        card.addView(Ui.spacer(a, 12));
        card.addView(Ui.tonalButtonFull(a, a.palette, "Cancel",
            v -> a.cancelJob()));
        a.pendingJobUiListener = () -> {
            status.setText(a.jobStatus);
            title.setText(a.jobTitle);
            pct.setText(a.jobProgress + "%");
            int waiting = a.jobQueue.size();
            eta.setText(Logic.etaLabel(a.jobEtaMs)
                + (waiting > 0
                    ? " \u00b7 " + waiting
                        + (waiting == 1 ? " job waiting in queue"
                                        : " jobs waiting in queue")
                    : ""));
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
            view.setBackground(Ui.slimSurface(a,
                Ui.glass(a, a.palette, 999),
                Logic.TONAL_VISUAL_INSET_DP));
            view.setGravity(Gravity.CENTER);
            view.setMinHeight(Ui.dp(a, Ui.TOUCH_MIN));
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

        col.addView(sectionHead(a, "Compress", null, null));
        col.addView(Ui.spacer(a, 11));
        col.addView(tileRow(a,
            toolTile(a, "spark", "Quick Compress", "One tap, smart size",
                () -> quickPick(a)),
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
            toolTile(a, "trim", "Trim", "Cut and save clips",
                () -> a.pickVideoInfo(info -> tool(a, info, "Trim"))),
            toolTile(a, "resize", "Resize", "Resolution",
                () -> a.pickVideoInfo(info -> tool(a, info, "Resize")))));
        col.addView(Ui.spacer(a, 12));
        col.addView(tileRow(a,
            toolTile(a, "convert", "Convert", "H.264 / H.265 MP4",
                () -> a.pickVideoInfo(info -> tool(a, info, "Convert"))),
            toolTile(a, "speed", "Speed", "0.1x to 4x",
                () -> a.pickVideoInfo(info -> tool(a, info, "Speed")))));
        col.addView(Ui.spacer(a, 12));
        col.addView(tileRow(a,
            toolTile(a, "audio", "Extract Audio", "M4A file",
                () -> a.pickVideoInfo(info -> tool(a, info, "Extract Audio"))),
            toolTile(a, "gif", "To GIF", "Animated GIF",
                () -> a.pickVideoInfo(info -> tool(a, info, "To GIF")))));
        col.addView(Ui.spacer(a, 12));
        col.addView(tileRow(a,
            toolTile(a, "compare", "Compare", "Before / after wipe",
                () -> compare(a, null, null))));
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
                String recentMime = "GIF".equals(
                        Logic.historyType(e.title)) ? "image/gif"
                    : "Audio".equals(Logic.historyType(e.title))
                        ? "audio/mp4" : "video/mp4";
                TextView shareRecent = Ui.tonalButton(a, a.palette,
                    "Share", v -> {
                        if (e.outputUri == null
                                || e.outputUri.isEmpty()) {
                            a.toast("File not found.");
                            return;
                        }
                        try {
                            Intent intent = new Intent(
                                Intent.ACTION_SEND);
                            intent.setType(recentMime);
                            intent.putExtra(Intent.EXTRA_STREAM,
                                Uri.parse(e.outputUri));
                            intent.addFlags(Intent
                                .FLAG_GRANT_READ_URI_PERMISSION);
                            intent.setClipData(
                                android.content.ClipData
                                    .newRawUri("video",
                                        Uri.parse(e.outputUri)));
                            a.startActivity(Intent.createChooser(
                                intent, "Share"));
                        } catch (Exception ex) {
                            a.toast("File not found.");
                        }
                    });
                shareRecent.setLayoutParams(
                    new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Ui.dp(a, Ui.TOUCH_MIN)));
                card.addView(Ui.spacer(a, 8));
                card.addView(shareRecent);
                Ui.ripple(card, a.palette, 22);
                card.setContentDescription("Open " + e.title);
                card.setOnClickListener(v -> {
                    a.hapticTick(v);
                    if (e.outputUri == null || e.outputUri.isEmpty()) {
                        a.toast("File not found.");
                        return;
                    }
                    try {
                        Intent intent = new Intent(Intent.ACTION_VIEW);
                        intent.setDataAndType(
                            Uri.parse(e.outputUri), recentMime);
                        intent.addFlags(
                            Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        a.startActivity(intent);
                    } catch (Exception ex) {
                        a.toast("No player found.");
                    }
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
        int iconHit = Logic.heroIconHitDp(screenDp, social.length);
        int iconCircle = Math.max(30, iconHit - 4);
        for (int i = 0; i < social.length; i++) {
            Logic.Platform platform = social[i];
            FrameLayout circle = new FrameLayout(a);
            circle.setLayoutParams(Ui.lp(Ui.dp(a, iconHit),
                Ui.dp(a, iconHit)));
            View circleBg = new View(a);
            circleBg.setBackground(Ui.solid(a, 0x33FFFFFF, 999));
            FrameLayout.LayoutParams bgLp = new FrameLayout.LayoutParams(
                Ui.dp(a, iconCircle), Ui.dp(a, iconCircle));
            bgLp.gravity = Gravity.CENTER;
            circle.addView(circleBg, bgLp);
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
                () -> quickPick(a)),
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
        boolean hasWork = a.jobRunning || a.currentJob != null
            || !a.jobQueue.isEmpty()
            || !a.failedJobs.isEmpty();
        if (a.jobRunning) {
            col.addView(jobCard(a, () -> a.showMain("Activity")));
            col.addView(Ui.spacer(a, 12));
            col.addView(Ui.text(a,
                "Jobs keep running in the background with a "
                    + "notification and Cancel. " + Logic.PAUSE_HONEST_NOTE,
                12.5f, a.palette.muted, false));
            col.addView(Ui.spacer(a, 16));
        }
        if (!a.jobQueue.isEmpty()) {
            col.addView(Ui.sectionLabel(a, a.palette,
                "Queue \u00b7 " + a.jobQueue.size() + " waiting"));
            java.util.List<MainActivity.QueuedJob> waiting;
            synchronized (a.jobQueue) {
                waiting = new ArrayList<>(a.jobQueue);
            }
            for (int i = 0; i < waiting.size(); i++) {
                MainActivity.QueuedJob q = waiting.get(i);
                LinearLayout card = Ui.card(a, a.palette);
                card.setPadding(Ui.dp(a, 14), Ui.dp(a, 12),
                    Ui.dp(a, 14), Ui.dp(a, 12));
                LinearLayout row = Ui.row(a);
                row.setGravity(Gravity.CENTER_VERTICAL);
                LinearLayout infoCol = Ui.column(a);
                infoCol.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView name = Ui.text(a, q.info.name, 13.5f,
                    a.palette.text, true);
                name.setSingleLine(true);
                name.setEllipsize(
                    android.text.TextUtils.TruncateAt.END);
                infoCol.addView(name);
                String etaText = i == 0 && a.jobEtaMs >= 0
                    ? "Starts in about "
                        + Logic.playerTime(a.jobEtaMs)
                    : Logic.queuePositionLabel(i);
                infoCol.addView(Ui.text(a,
                    q.toolLabel + " \u00b7 "
                        + Logic.formatBytes(q.info.sizeBytes)
                        + " \u00b7 " + etaText,
                    12, a.palette.muted, false));
                row.addView(infoCol);
                row.addView(Ui.hSpacer(a, 10));
                TextView remove = Ui.tonalButton(a, a.palette,
                    "Remove", v -> {
                        a.removeQueuedJob(q);
                        a.showMain("Activity", true);
                    });
                remove.setTextColor(Ui.PINK);
                row.addView(remove);
                card.addView(row);
                col.addView(card);
                col.addView(Ui.spacer(a, 10));
            }
            col.addView(Ui.tonalButtonFull(a, a.palette,
                "Cancel all jobs", v -> {
                    a.cancelAllJobs();
                    a.showMain("Activity", true);
                }));
            col.addView(Ui.spacer(a, 16));
        }
        if (!a.failedJobs.isEmpty()) {
            col.addView(Ui.sectionLabel(a, a.palette, "Failed"));
            java.util.List<MainActivity.QueuedJob> failed;
            synchronized (a.failedJobs) {
                failed = new ArrayList<>(a.failedJobs);
            }
            for (MainActivity.QueuedJob q : failed) {
                LinearLayout card = Ui.card(a, a.palette);
                card.setPadding(Ui.dp(a, 14), Ui.dp(a, 12),
                    Ui.dp(a, 14), Ui.dp(a, 12));
                TextView name = Ui.text(a, q.info.name, 13.5f,
                    a.palette.text, true);
                name.setSingleLine(true);
                name.setEllipsize(
                    android.text.TextUtils.TruncateAt.END);
                card.addView(name);
                card.addView(Ui.spacer(a, 4));
                card.addView(Ui.text(a,
                    q.toolLabel + " \u00b7 "
                        + (q.error == null ? "Could not finish."
                                           : q.error),
                    12, Ui.PINK, false));
                card.addView(Ui.spacer(a, 12));
                LinearLayout actions = Ui.row(a);
                TextView retry = Ui.primaryButton(a, "Retry", v -> {
                    a.retryFailedJob(q);
                    a.showMain("Activity", true);
                });
                retry.setLayoutParams(new LinearLayout.LayoutParams(
                    0, Ui.dp(a, Logic.DIALOG_BUTTON_HEIGHT_DP), 1f));
                actions.addView(retry);
                actions.addView(Ui.hSpacer(a, 12));
                TextView dismiss = Ui.tonalButton(a, a.palette,
                    "Dismiss", v -> {
                        a.dismissFailedJob(q);
                        a.showMain("Activity", true);
                    });
                dismiss.setLayoutParams(new LinearLayout.LayoutParams(
                    0, Ui.dp(a, Logic.DIALOG_BUTTON_HEIGHT_DP), 1f));
                actions.addView(dismiss);
                card.addView(actions);
                col.addView(card);
                col.addView(Ui.spacer(a, 10));
            }
        }
        if (!hasWork) {
            LinearLayout card = Ui.card(a, a.palette);
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout iconRow = Ui.row(a);
            iconRow.setGravity(Gravity.CENTER);
            iconRow.addView(Ui.iconTile2(a, a.palette, "play", 52));
            card.addView(iconRow);
            card.addView(Ui.spacer(a, 14));
            TextView t = Ui.text(a, "No active tasks", 17, a.palette.text, true);
            t.setGravity(Gravity.CENTER);
            card.addView(t);
            card.addView(Ui.spacer(a, 6));
            TextView sub = Ui.text(a,
                "When a video is compressing, its live progress, "
                    + "time left, queue and cancel button show here.",
                12.5f, a.palette.muted, false);
            sub.setGravity(Gravity.CENTER);
            card.addView(sub);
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
    static String historySort = "Newest";
    static String historyTypeFilter = "All types";
    static final java.util.Set<Long> historySelected =
        new java.util.HashSet<>();

    static View history(MainActivity a) {
        return historyFiltered(a, "All");
    }

    static View historyFiltered(MainActivity a, String filter) {
        LinearLayout page = Ui.column(a);
        List<Store.HistoryEntry> entries = Store.loadHistory(a);
        page.addView(a.header(""));
        LinearLayout col = padded(a, Ui.column(a));

        // Slim summary strip, then filter grid. Sort and type are
        // their own labelled chip rows, selection and search work
        // in place below without rebuilding the whole screen.
        long totalSaved = 0;
        for (Store.HistoryEntry e : entries) {
            totalSaved += Math.max(0, e.inputBytes - e.outputBytes);
        }
        LinearLayout summary = Ui.card(a, a.palette);
        summary.setPadding(Ui.dp(a, 14), Ui.dp(a, 8),
            Ui.dp(a, 14), Ui.dp(a, 8));
        summary.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, Logic.FILES_SUMMARY_STRIP_HEIGHT_DP)));
        LinearLayout summaryRow = Ui.row(a);
        summaryRow.setGravity(Gravity.CENTER_VERTICAL);
        summaryRow.addView(Ui.iconTile2(a, a.palette, "history",
            Logic.FILES_SUMMARY_ICON_DP));
        summaryRow.addView(Ui.hSpacer(a, 11));
        LinearLayout summaryText = Ui.column(a);
        summaryText.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView count = Ui.text(a,
            entries.size() + (entries.size() == 1
                ? " finished job" : " finished jobs"),
            14.5f, a.palette.text, true);
        fitSingleLine(count, 10, 14.5f);
        summaryText.addView(count);
        TextView saved = Ui.text(a,
            Logic.formatBytesUnit(totalSaved, a.prefs.units()) + " saved",
            11.5f, a.palette.muted, false);
        fitSingleLine(saved, 10.5f, 11.5f);
        summaryText.addView(saved);
        summaryRow.addView(summaryText);
        if (!entries.isEmpty()) {
            summaryRow.addView(Ui.hSpacer(a, 8));
            TextView clear = Ui.tonalButton(a, a.palette, "Clear all",
                v -> confirmDialog(a, "Clear history?",
                    "This removes the list only. Your finished files "
                        + "stay in the gallery.",
                    "Clear history", () -> {
                        Store.saveHistory(a, new ArrayList<>());
                        historySelected.clear();
                        a.toast("History cleared. Files stay in gallery.");
                        a.refreshScreen(wrapMain(a, "Files",
                            historyFiltered(a, "All")));
                    }));
            clear.setTextColor(Ui.PINK);
            clear.setPadding(Ui.dp(a, 11), 0, Ui.dp(a, 11), 0);
            fitSingleLine(clear, 11, 12.5f);
            clear.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(a, 48)));
            summaryRow.addView(clear);
        }
        summary.addView(summaryRow);
        // An empty history has a dedicated empty state below. Hiding
        // the zero-stat strip removes duplicated "0 finished jobs /
        // 0 B saved" chrome and brings the useful filters into view.
        if (Logic.showFilesSummary(entries.size())) {
            col.addView(summary);
            col.addView(Ui.spacer(a, 12));
        }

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
        col.addView(Ui.sectionLabel(a, a.palette, "Sort"));
        LinearLayout sortRow = Ui.row(a);
        for (String sort : Logic.HISTORY_SORTS) {
            sortRow.addView(Ui.chip(a, a.palette, sort,
                sort.equals(historySort), v -> {
                    historySort = sort;
                    a.refreshScreen(wrapMain(a, "Files",
                        historyFiltered(a, filter)));
                }));
        }
        col.addView(flowOf(a, sortRow));
        col.addView(Ui.sectionLabel(a, a.palette, "Type"));
        LinearLayout typeRow = Ui.row(a);
        for (String type : Logic.HISTORY_TYPES) {
            typeRow.addView(Ui.chip(a, a.palette, type,
                type.equals(historyTypeFilter), v -> {
                    historyTypeFilter = type;
                    a.refreshScreen(wrapMain(a, "Files",
                        historyFiltered(a, filter)));
                }));
        }
        col.addView(flowOf(a, typeRow));

        LinearLayout listHolder = Ui.column(a);
        LinearLayout selectionHolder = Ui.column(a);

        // In-place list render: search typing and selection taps
        // repaint only the list and selection bar. The screen,
        // scroll, keyboard and cursor never reset.
        Runnable[] renderListRef = new Runnable[1];
        Runnable renderSelection = () -> {
            selectionHolder.removeAllViews();
            if (historySelected.isEmpty()) return;
            List<Store.HistoryEntry> selected = new ArrayList<>();
            for (Store.HistoryEntry e : Store.loadHistory(a)) {
                if (historySelected.contains(e.id)) selected.add(e);
            }
            if (selected.isEmpty()) {
                historySelected.clear();
                return;
            }
            LinearLayout bar = Ui.card(a, a.palette);
            bar.setPadding(Ui.dp(a, 14), Ui.dp(a, 12),
                Ui.dp(a, 14), Ui.dp(a, 12));
            bar.addView(Ui.text(a, selected.size()
                + (selected.size() == 1 ? " file selected"
                                        : " files selected"),
                14.5f, a.palette.text, true));
            bar.addView(Ui.spacer(a, 10));
            LinearLayout actions = Ui.row(a);
            actions.addView(Ui.tonalButton(a, a.palette, "Share",
                v -> {
                    ArrayList<Uri> uris = new ArrayList<>();
                    List<String> titles = new ArrayList<>();
                    for (Store.HistoryEntry e : selected) {
                        if (e.outputUri != null
                                && !e.outputUri.isEmpty()) {
                            uris.add(Uri.parse(e.outputUri));
                            titles.add(e.title);
                        }
                    }
                    if (uris.isEmpty()) {
                        a.toast("File not found.");
                        return;
                    }
                    try {
                        Intent intent = new Intent(
                            Intent.ACTION_SEND_MULTIPLE);
                        intent.setType(
                            Logic.selectionShareMime(titles));
                        intent.putParcelableArrayListExtra(
                            Intent.EXTRA_STREAM, uris);
                        android.content.ClipData clip =
                            android.content.ClipData.newRawUri(
                                "files", uris.get(0));
                        for (int i = 1; i < uris.size(); i++) {
                            clip.addItem(new android.content
                                .ClipData.Item(uris.get(i)));
                        }
                        intent.setClipData(clip);
                        intent.addFlags(Intent
                            .FLAG_GRANT_READ_URI_PERMISSION);
                        a.startActivity(Intent.createChooser(intent,
                            "Share " + uris.size() + " files"));
                    } catch (Exception ex) {
                        a.toast("File not found.");
                    }
                }));
            TextView deleteSelected = Ui.tonalButton(a, a.palette,
                "Delete", v -> confirmDialog(a,
                    "Delete " + selected.size() + " files?",
                    "The finished files will be deleted from your "
                        + "gallery. Original videos are not touched.",
                    "Delete files", () -> {
                        List<Store.HistoryEntry> left =
                            new ArrayList<>();
                        for (Store.HistoryEntry x
                                : Store.loadHistory(a)) {
                            if (historySelected.contains(x.id)) {
                                try {
                                    if (x.outputUri != null
                                            && !x.outputUri.isEmpty()) {
                                        a.getContentResolver().delete(
                                            Uri.parse(x.outputUri),
                                            null, null);
                                    }
                                } catch (Exception ignored) {}
                            } else {
                                left.add(x);
                            }
                        }
                        Store.saveHistory(a, left);
                        historySelected.clear();
                        a.toast("Deleted.");
                        a.refreshScreen(wrapMain(a, "Files",
                            historyFiltered(a, filter)));
                    }));
            deleteSelected.setTextColor(Ui.PINK);
            actions.addView(deleteSelected);
            actions.addView(Ui.tonalButton(a, a.palette, "Clear",
                v -> {
                    historySelected.clear();
                    renderListRef[0].run();
                }));
            equalizeChildren(a, actions);
            bar.addView(actions);
            selectionHolder.addView(bar);
            selectionHolder.addView(Ui.spacer(a, 12));
        };

        Runnable renderList = () -> {
            listHolder.removeAllViews();
            List<Store.HistoryEntry> all = Store.loadHistory(a);
            List<Store.HistoryEntry> shown = new ArrayList<>();
            for (Store.HistoryEntry e : all) {
                boolean keep;
                switch (filter) {
                    case "PASS":
                        keep = Boolean.TRUE.equals(e.pass); break;
                    case "Today": keep = isToday(e.timeMs); break;
                    case "This Week":
                        keep = System.currentTimeMillis() - e.timeMs
                            < 7L * 24 * 3600 * 1000;
                        break;
                    case "Compressed":
                        keep = e.tool.contains("Compress")
                            || e.tool.contains("Pass")
                            || e.tool.contains("Custom")
                            || e.tool.equals("Batch");
                        break;
                    case "Tools":
                        keep = e.tool.equals("Trim")
                            || e.tool.equals("Resize")
                            || e.tool.equals("Speed")
                            || e.tool.equals("Extract Audio")
                            || e.tool.equals("Convert")
                            || e.tool.equals("To GIF");
                        break;
                    default: keep = true;
                }
                if (keep && Logic.historyTypeMatches(e.title,
                        historyTypeFilter)
                        && Logic.matchesQuery(e.title, e.tool,
                            historyQuery)) {
                    shown.add(e);
                }
            }
            shown.sort((x, y) -> Logic.historySortCompare(
                historySort, x.timeMs, x.inputBytes, x.outputBytes,
                y.timeMs, y.inputBytes, y.outputBytes));
            renderSelection.run();
            if (shown.isEmpty()) {
                LinearLayout empty = Ui.card(a, a.palette);
                empty.setPadding(Ui.dp(a, 16), Ui.dp(a, 12),
                    Ui.dp(a, 16), Ui.dp(a, 12));
                LinearLayout emptyRow = Ui.row(a);
                emptyRow.addView(Ui.iconTile2(a, a.palette,
                    "history", 40));
                emptyRow.addView(Ui.hSpacer(a, 13));
                LinearLayout emptyText = Ui.column(a);
                emptyText.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView t = Ui.text(a, "Nothing here yet", 15,
                    a.palette.text, true);
                fitSingleLine(t, 13, 15);
                emptyText.addView(t);
                emptyText.addView(Ui.spacer(a, 3));
                emptyText.addView(Ui.text(a, all.isEmpty()
                    ? "Finished videos will appear here with before "
                        + "and after size."
                    : historyQuery.isEmpty()
                        ? "No jobs match this filter yet."
                        : "No jobs match \"" + historyQuery
                            + "\". Clear the search to see all.",
                    12, a.palette.muted, false));
                emptyRow.addView(emptyText);
                empty.addView(emptyRow);
                empty.addView(Ui.spacer(a, 8));
                TextView action = Ui.tonalButton(a, a.palette,
                    "Compress a video", v -> a.showMain("Home"));
                action.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Ui.dp(a, Ui.TOUCH_MIN)));
                empty.addView(action);
                listHolder.addView(empty);
                return;
            }
            boolean groupByDate = "Newest".equals(historySort)
                || "Oldest".equals(historySort);
            String lastGroup = "";
            for (Store.HistoryEntry e : shown) {
                if (groupByDate) {
                    String group = new SimpleDateFormat("MMMM d",
                        Locale.US).format(new Date(e.timeMs));
                    if (!group.equals(lastGroup)) {
                        lastGroup = group;
                        listHolder.addView(Ui.spacer(a, 6));
                        listHolder.addView(sectionHead(a,
                            isToday(e.timeMs) ? "Today" : group,
                            null, null));
                        listHolder.addView(Ui.spacer(a, 10));
                    }
                }
                LinearLayout card = Ui.card(a, a.palette);
                card.setPadding(Ui.dp(a, 10), Ui.dp(a, 10),
                    Ui.dp(a, 10), Ui.dp(a, 10));
                LinearLayout row = Ui.row(a);
                row.addView(checkBox(a,
                    historySelected.contains(e.id),
                    "Select " + e.title, () -> {
                        if (historySelected.contains(e.id)) {
                            historySelected.remove(e.id);
                        } else {
                            historySelected.add(e.id);
                        }
                        renderListRef[0].run();
                    }));
                if (e.outputUri != null && !e.outputUri.isEmpty()) {
                    row.addView(a.thumbView(Uri.parse(e.outputUri),
                        80, 50));
                } else {
                    row.addView(Ui.iconTile2(a, a.palette,
                        "history", 50));
                }
                row.addView(Ui.hSpacer(a, 12));
                LinearLayout info = Ui.column(a);
                info.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView name = Ui.text(a, e.title, 12.5f,
                    a.palette.text, true);
                name.setSingleLine(true);
                name.setEllipsize(
                    android.text.TextUtils.TruncateAt.END);
                info.addView(name);
                info.addView(Ui.text(a,
                    e.tool + " \u00b7 " + Logic.historyType(e.title)
                        + " \u00b7 " + Logic.formatBytes(e.inputBytes)
                        + " \u2192 " + Logic.formatBytes(e.outputBytes),
                    11.5f, a.palette.muted, false));
                info.addView(Ui.text(a,
                    new SimpleDateFormat("d MMM, h:mm a", Locale.US)
                        .format(new Date(e.timeMs)),
                    11, a.palette.muted, false));
                row.addView(info);
                if (e.pass != null) {
                    row.addView(Ui.passBadge(a, a.palette, e.pass));
                }
                card.addView(row);
                card.addView(Ui.spacer(a, 9));
                LinearLayout actions = Ui.row(a);
                String mime = "GIF".equals(Logic.historyType(e.title))
                    ? "image/gif"
                    : "Audio".equals(Logic.historyType(e.title))
                        ? "audio/mp4" : "video/mp4";
                actions.addView(Ui.tonalButton(a, a.palette, "Share",
                    v -> {
                        if (e.outputUri == null
                                || e.outputUri.isEmpty()) {
                            a.toast("File not found.");
                            return;
                        }
                        try {
                            Intent intent = new Intent(
                                Intent.ACTION_SEND);
                            intent.setType(mime);
                            intent.putExtra(Intent.EXTRA_STREAM,
                                Uri.parse(e.outputUri));
                            intent.setClipData(android.content
                                .ClipData.newRawUri("file",
                                    Uri.parse(e.outputUri)));
                            intent.addFlags(Intent
                                .FLAG_GRANT_READ_URI_PERMISSION);
                            a.startActivity(Intent.createChooser(
                                intent, "Share"));
                        } catch (Exception ex) {
                            a.toast("File not found.");
                        }
                    }));
                actions.addView(Ui.tonalButton(a, a.palette, "Open",
                    v -> {
                        if (e.outputUri == null
                                || e.outputUri.isEmpty()) {
                            a.toast("File not found.");
                            return;
                        }
                        try {
                            Intent intent = new Intent(
                                Intent.ACTION_VIEW);
                            intent.setDataAndType(
                                Uri.parse(e.outputUri), mime);
                            intent.addFlags(Intent
                                .FLAG_GRANT_READ_URI_PERMISSION);
                            a.startActivity(intent);
                        } catch (Exception ex) {
                            a.toast("No player found.");
                        }
                    }));
                TextView deleteBtn = Ui.tonalButton(a, a.palette,
                    "Delete", v -> confirmDialog(a,
                        "Delete this file?",
                        "The finished file will be deleted from "
                            + "your gallery. The original video is "
                            + "not touched.",
                        "Delete file", () -> {
                            try {
                                if (e.outputUri != null
                                        && !e.outputUri.isEmpty()) {
                                    a.getContentResolver().delete(
                                        Uri.parse(e.outputUri),
                                        null, null);
                                }
                            } catch (Exception ignored) {}
                            List<Store.HistoryEntry> left =
                                new ArrayList<>();
                            for (Store.HistoryEntry x
                                    : Store.loadHistory(a)) {
                                if (x.id != e.id) left.add(x);
                            }
                            Store.saveHistory(a, left);
                            historySelected.remove(e.id);
                            a.toast("Deleted.");
                            renderListRef[0].run();
                        }));
                deleteBtn.setTextColor(Ui.PINK);
                actions.addView(deleteBtn);
                equalizeChildren(a, actions);
                card.addView(actions);
                listHolder.addView(card);
                listHolder.addView(Ui.spacer(a, 10));
            }
        };
        renderListRef[0] = renderList;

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
                        // In place only: no screen rebuild.
                        renderList.run();
                    }
                });
            col.addView(search);
            col.addView(Ui.spacer(a, 12));
        }
        col.addView(selectionHolder);
        col.addView(listHolder);
        renderList.run();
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
        searchWrap.setBackground(Ui.slimSurface(a,
            Ui.glass(a, a.palette, 16), Logic.TONAL_VISUAL_INSET_DP));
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
            0, Ui.dp(a, 48), 1f));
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
        // Every section subtitle shows its current value, so the
        // list itself answers what is set right now.
        String[][] sections = {
            {"sliders", "General",
                "Auto-save " + (a.prefs.autoSave() ? "on" : "off")
                    + " \u00b7 " + a.prefs.saveFolder()
                    + "/ZyroCompress \u00b7 " + a.prefs.units()
                    + " units",
                "general auto save location filename units display bitrate"},
            {"gauge", "Presets",
                a.prefs.qualityPresets().size() + " quality \u00b7 "
                    + a.prefs.targetPresets().size() + " target presets",
                "presets quality target size high medium low discord"},
            {"play", "Video",
                Logic.videoSettingsSummary(a.prefs.h265(),
                    a.prefs.height(), a.prefs.fps(),
                    a.prefs.targetRatio()),
                "video codec h265 h264 resolution framerate ratio"},
            {"audio", "Audio",
                Logic.audioSettingsSummary(a.prefs.audioKbps(),
                    a.prefs.mute(), a.prefs.volumePercent()),
                "audio bitrate mute volume"},
            {"spark", "Appearance",
                Logic.appearanceSummary(a.prefs.theme(),
                    a.prefs.haptics(), a.prefs.reduceMotion()),
                "appearance theme dark light auto system haptic motion animation"},
            {"history", "Updates",
                "Version " + Updater.currentVersionName(a)
                    + " \u00b7 Auto check "
                    + (Updater.autoCheck(a) ? "on" : "off"),
                "updates github version check download"},
            {"star", "Premium",
                "Coming soon, everything free now",
                "premium pro paid ads"},
            {"info", "About",
                "Version " + Updater.currentVersionName(a)
                    + " \u00b7 Developer Z.A.K. \u00b7 Privacy",
                "about privacy developer version share reset data changelog licenses"},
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
            row.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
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
            TextView folderChip = Ui.chip(a, a.palette,
                Logic.saveFolderChipLabel(f),
                f.equals(a.prefs.saveFolder()), v -> {
                    a.prefs.saveFolder(f);
                    a.refreshScreen(wrapMain(a, "Settings", settingsGeneral(a)));
                });
            folderChip.setContentDescription(
                Logic.saveFolderPath(f)
                    + (f.equals(a.prefs.saveFolder())
                        ? ", selected" : ""));
            folders.addView(folderChip);
        }
        locCard.addView(equalRow(a, folders));
        locCard.addView(Ui.text(a,
            "Saved in " + Logic.saveFolderPath(a.prefs.saveFolder()),
            11.5f, a.palette.muted, false));
        locCard.addView(Ui.spacer(a, 6));
        locCard.addView(Ui.text(a, "Size units", 14.5f, a.palette.text, true));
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
        nameCard.addView(Ui.text(a, "In the name", 12.5f,
            a.palette.muted, true));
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
        nameCard.addView(Ui.text(a, "Available", 12.5f, a.palette.muted, true));
        LinearLayout availRow = Ui.row(a);
        for (String token : Logic.availableNameTokens(chosen)) {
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
        if (Logic.availableNameTokens(chosen).length == 0) {
            nameCard.addView(Ui.text(a,
                "All parts are already in the name.", 12,
                a.palette.muted, false));
        } else {
            nameCard.addView(flowOf(a, availRow));
        }
        nameCard.addView(Ui.spacer(a, 8));
        LinearLayout prefixRow = Ui.row(a);
        EditText prefix = smallInput(a, a.prefs.namePrefix(), "Prefix text");
        prefix.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, 48), 1f));
        prefixRow.addView(prefix);
        prefixRow.addView(Ui.hSpacer(a, 10));
        EditText suffix = smallInput(a, a.prefs.nameSuffix(), "Suffix text");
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
        input.setBackground(Ui.slimSurface(a,
            Ui.glass(a, a.palette, 14), Logic.TONAL_VISUAL_INSET_DP));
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
        input.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, Ui.TOUCH_MIN)));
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
                    String clean = Logic.sanitizePresetName(
                        name.getText().toString());
                    List<String> names = new ArrayList<>();
                    for (Logic.QualityPreset other : list) {
                        names.add(other.name);
                    }
                    String error = Logic.presetNameError(clean, names,
                        index);
                    if (error != null) {
                        a.toast(error);
                        a.refreshScreen(wrapMain(a, "Settings",
                            settingsPresets(a)));
                        return;
                    }
                    q.name = clean;
                    q.height = clampInt(height, 0, 4320);
                    q.fps = clampInt(fps, 0, 240);
                    q.sizePercent = clampInt(percent, 5, 100);
                    q.audioKbps = clampInt(audio, 32,
                        Engine.maxAacBitrate() / 1000);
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
                    String n = Logic.sanitizePresetName(
                        name.getText().toString());
                    double mb = Double.parseDouble(
                        size.getText().toString().trim());
                    List<String> names = new ArrayList<>();
                    for (Logic.TargetPreset other : list) {
                        names.add(other.name);
                    }
                    String error = Logic.presetNameError(n, names, index);
                    if (error != null) {
                        a.toast(error);
                        a.refreshScreen(wrapMain(a, "Settings",
                            settingsPresets(a)));
                        return;
                    }
                    if (mb <= 0 || mb > 8000) throw new Exception();
                    Logic.TargetPreset next = new Logic.TargetPreset(n, mb);
                    if (index >= 0) list.set(index, next);
                    else list.add(next);
                    a.prefs.targetPresets(list);
                    a.toast("Preset saved.");
                } catch (Exception e) {
                    a.toast("Check the name and size (up to 8000 MB).");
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
        card.addView(Ui.text(a, Logic.H265_TRADEOFF_NOTE
            + (Engine.hasH265Encoder() ? ""
                : " This phone has no H.265 encoder, so H.265 "
                    + "jobs will finish as H.264 and the result "
                    + "note will say so."),
            12, a.palette.muted, false));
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
        for (int kb : Logic.audioChipsKbps(
                Engine.maxAacBitrate() / 1000)) {
            audioRow.addView(Ui.chip(a, a.palette, kb + "k",
                a.prefs.audioKbps() == kb, v -> {
                    a.prefs.audioKbps(kb);
                    a.refreshScreen(wrapMain(a, "Settings", settingsAudio(a)));
                }));
        }
        card.addView(flowOf(a, audioRow));
        card.addView(settingRow(a, "Mute by default",
            "Strip audio tracks on new jobs",
            toggle(a, a.prefs.mute(), on -> {
                a.prefs.mute(on);
                a.refreshScreen(wrapMain(a, "Settings",
                    settingsAudio(a)));
            })));
        card.addView(Ui.spacer(a, 6));
        boolean muted = a.prefs.mute();
        TextView volumeLabel = Ui.text(a,
            "Default audio volume · " + a.prefs.volumePercent() + "%",
            14.5f, muted ? a.palette.muted : a.palette.text, true);
        card.addView(volumeLabel);
        SeekBar volumeSlider = slider(a, a.prefs.volumePercent(), 200,
            Ui.PINK,
            value -> {
                a.prefs.volumePercent(Math.round(value));
                a.refreshScreen(wrapMain(a, "Settings", settingsAudio(a)));
            },
            value -> volumeLabel.setText(
                "Default audio volume · " + Math.round(value) + "%"));
        // Mute on means volume cannot apply, so it is disabled
        // instead of looking live while doing nothing.
        volumeSlider.setEnabled(!muted);
        volumeSlider.setContentDescription(muted
            ? "Default audio volume, disabled while mute is on"
            : "Default audio volume");
        card.addView(volumeSlider);
        card.addView(Ui.text(a, muted
            ? "Volume is off while mute is on. Turn mute off to "
                + "set a volume."
            : "100% is original volume. Higher can distort loud "
                + "parts. Default bitrate aligns with the Medium "
                + "preset and Extract Audio at "
                + Logic.DEFAULT_AUDIO_KBPS + "k.",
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
            themes.addView(Ui.chip(a, a.palette,
                Logic.themeDisplayLabel(t),
                t.equals(a.prefs.theme()), v -> {
                    a.prefs.theme(t);
                    a.applyTheme();
                    a.refreshScreen(wrapMain(a, "Settings",
                        settingsAppearance(a)));
                }));
        }
        card.addView(equalRow(a, themes));
        card.addView(Ui.text(a,
            "System follows your phone light and dark setting, "
                + "including while the app is open.",
            12, a.palette.muted, false));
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
            Logic.themeDisplayLabel(a.prefs.theme())
                + " theme · Liquid Glass", 12,
            a.palette.muted, false));
        previewRow.addView(previewCol);
        previewRow.addView(Ui.passBadge(a, a.palette, true));
        preview.addView(previewRow);
        preview.addView(Ui.spacer(a, 14));
        LinearLayout sampleChips = Ui.row(a);
        TextView sampleA = Ui.chip(a, a.palette, "WhatsApp 64 MB",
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
            String whatsNew = UpdateLogic.shortNotes(pending.notes, 4);
            if (!whatsNew.isEmpty()) {
                updCol.addView(Ui.spacer(a, 4));
                updCol.addView(Ui.text(a, "What's new", 12.5f,
                    a.palette.text, true));
                updCol.addView(Ui.text(a, whatsNew, 12,
                    a.palette.muted, false));
            }
        }
        updHead.addView(updCol);
        updates.addView(updHead);
        updates.addView(Ui.spacer(a, 10));
        a.updateActionBtn = Ui.tonalButton(a, a.palette,
            "Check for updates", v -> a.onUpdateActionClicked());
        a.updateActionBtn.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, Ui.TOUCH_MIN)));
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
            toggle(a, Updater.autoCheck(a), on -> {
                Updater.setAutoCheck(a, on);
                a.refreshScreen(wrapMain(a, "Settings",
                    settingsUpdates(a)));
            })));
        updates.addView(Ui.text(a,
            Logic.updateIntervalLine(Updater.autoCheck(a)),
            12, a.palette.muted, false));
        col.addView(updates);
        col.addView(Ui.spacer(a, 16));
        LinearLayout how = Ui.card(a, a.palette);
        how.addView(Ui.sectionLabel(a, a.palette, "How updates work"));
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

    static View aboutInfoRow(MainActivity a, String icon,
                             String title, String subtitle,
                             Runnable click) {
        LinearLayout row = Ui.row(a);
        row.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        row.setPadding(Ui.dp(a, 8), Ui.dp(a, 11),
            Ui.dp(a, 8), Ui.dp(a, 11));
        row.addView(Ui.iconTile2(a, a.palette, icon, 42));
        row.addView(Ui.hSpacer(a, 13));
        LinearLayout textCol = Ui.column(a);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        textCol.addView(Ui.text(a, title, 15, a.palette.text, true));
        textCol.addView(Ui.text(a, subtitle, 11.5f,
            a.palette.muted, false));
        row.addView(textCol);
        row.addView(Ui.icon(a, "chevron", 18, a.palette.muted));
        row.setContentDescription(title);
        Ui.ripple(row, a.palette, 16);
        row.setOnClickListener(v -> {
            a.hapticTick(v);
            click.run();
        });
        return row;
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
                    "Zyro Compress: fit videos inside real platform "
                        + "limits, with a measured SIZE PASS check. "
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

        LinearLayout infoCard = Ui.card(a, a.palette);
        infoCard.setPadding(Ui.dp(a, 8), Ui.dp(a, 6),
            Ui.dp(a, 8), Ui.dp(a, 6));
        infoCard.addView(aboutInfoRow(a, "history", "Changelog",
            "What changed in each version", () -> {
                LinearLayout body = Ui.column(a);
                for (String line : Logic.CHANGELOG_LINES) {
                    body.addView(Ui.text(a, line, 12.5f,
                        a.palette.muted, false));
                    body.addView(Ui.spacer(a, 8));
                }
                sheetDialog(a, "Changelog", body, "Close", null);
            }));
        infoCard.addView(aboutInfoRow(a, "info", "Open source licenses",
            "Media3, AndroidX, Guava and Android", () -> {
                LinearLayout body = Ui.column(a);
                for (String line : Logic.LICENSE_LINES) {
                    body.addView(Ui.text(a, line, 12.5f,
                        a.palette.muted, false));
                    body.addView(Ui.spacer(a, 8));
                }
                body.addView(Ui.text(a,
                    "Apache License 2.0 full text: "
                        + "apache.org/licenses/LICENSE-2.0",
                    12.5f, Ui.VIOLET, false));
                sheetDialog(a, "Open source licenses", body,
                    "Close", null);
            }));
        col.addView(infoCard);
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
        headCol.addView(Ui.text(a, Logic.PRIVACY_UPDATED, 12,
            Ui.VIOLET, true));
        headRow.addView(headCol);
        head.addView(headRow);
        head.addView(Ui.spacer(a, 12));
        TextView hosted = Ui.tonalButton(a, a.palette,
            "Read hosted privacy policy", v -> {
                try {
                    a.startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse(Logic.PRIVACY_URL)));
                } catch (Exception ex) {
                    a.toast("No browser found.");
                }
            });
        hosted.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, Ui.TOUCH_MIN)));
        head.addView(hosted);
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
                + Updater.currentVersionName(a) + " · "
                + Logic.PRIVACY_UPDATED,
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
        row.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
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
        int aspect = 0;          // 0 original, 169, 916, 11, 45, 43, 219
        int fitMode = Logic.FIT_CROP; // crop, blur or matte
        float panX = 0f;         // crop pan -1..1, dragged on player
        float panY = 0f;
        int bitrateKbps = 0;     // 0 = auto from target/quality
        EncodeOptions(MainActivity a) {
            h265 = a.prefs.h265();
            height = a.prefs.height();
            fps = a.prefs.fps();
            audioKbps = Logic.clampAudioBitrate(
                a.prefs.audioKbps() * 1000,
                Engine.maxAacBitrate()) / 1000;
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
        Ui.PlayerView player = Ui.player(a, a.palette, info.uri,
            portrait ? 300 : 210);
        player.setAspectOverlay(0, Logic.FIT_CROP, 0, 0, 0f, 0f, null);
        card.addView(player);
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
            0, Ui.dp(a, 52), 1f));
        chip.setBackground(selected ? Ui.gradient(a, 15)
            : Ui.glass(a, a.palette, 15));
        chip.setPadding(Ui.dp(a, 11), Ui.dp(a, 7),
            Ui.dp(a, 10), Ui.dp(a, 7));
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
                             Store.VideoInfo info, Runnable onChange,
                             boolean targetMode, int effectiveKbps) {
        LinearLayout col = Ui.column(a);
        col.addView(Ui.sectionLabel(a, a.palette, "Codec"));
        LinearLayout codecs = Ui.row(a);
        codecs.addView(Ui.chip(a, a.palette, "H.265 Efficient", opts.h265,
            v -> { opts.h265 = true; onChange.run(); }));
        codecs.addView(Ui.chip(a, a.palette, "H.264 Compatible", !opts.h265,
            v -> { opts.h265 = false; onChange.run(); }));
        col.addView(equalRow(a, codecs));
        col.addView(Ui.spacer(a, 6));

        col.addView(Ui.sectionLabel(a, a.palette, "Resolution"));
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
        LinearLayout fpsRow = Ui.row(a);
        for (int f : new int[]{0, 60, 30, 24}) {
            fpsRow.addView(Ui.chip(a, a.palette,
                f == 0 ? "Original" : f + "fps", opts.fps == f,
                v -> { opts.fps = f; onChange.run(); }));
        }
        col.addView(flowOf(a, fpsRow));
        col.addView(Ui.spacer(a, 6));

        col.addView(Ui.sectionLabel(a, a.palette, "Audio"));
        LinearLayout audioRow = Ui.row(a);
        for (int kb : Logic.audioChipsKbps(
                Engine.maxAacBitrate() / 1000)) {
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
        LinearLayout aspectRow = Ui.row(a);
        for (int asp : new int[]{0, 169, 916, 11, 45, 43, 219}) {
            aspectRow.addView(Ui.chip(a, a.palette,
                Logic.aspectLabel(asp), opts.aspect == asp,
                v -> {
                    opts.aspect = asp;
                    opts.panX = 0f;
                    opts.panY = 0f;
                    onChange.run();
                }));
        }
        col.addView(flowOf(a, aspectRow));
        if (opts.aspect != 0) {
            col.addView(Ui.spacer(a, 8));
            LinearLayout fitRow = Ui.row(a);
            for (int fit : new int[]{Logic.FIT_CROP, Logic.FIT_BLUR,
                    Logic.FIT_MATTE}) {
                fitRow.addView(Ui.chip(a, a.palette,
                    Logic.fitLabel(fit), opts.fitMode == fit,
                    v -> { opts.fitMode = fit; onChange.run(); }));
            }
            col.addView(flowOf(a, fitRow));
            int[] cropped = Logic.aspectSize(info.width, info.height,
                opts.height, opts.aspect);
            String fitNote = opts.fitMode == Logic.FIT_BLUR
                ? "Whole frame sharp over a blurred fill. "
                : opts.fitMode == Logic.FIT_MATTE
                    ? "Whole frame inside matte bars. "
                    : "Drag the frame on the player to pan the crop. ";
            col.addView(Ui.text(a,
                fitNote + "Output " + cropped[0] + "x" + cropped[1]
                    + ". Nothing is stretched or upscaled.",
                12, a.palette.muted, false));
        }
        // Live preview frame on the player itself, exactly the
        // rectangle the encoder will use.
        if (a.cachedPlayer != null) {
            a.cachedPlayer.setAspectOverlay(opts.aspect, opts.fitMode,
                info.width, info.height, opts.panX, opts.panY,
                (panX, panY) -> {
                    opts.panX = panX;
                    opts.panY = panY;
                });
        }
        col.addView(Ui.spacer(a, 10));
        col.addView(Ui.sectionLabel(a, a.palette, "Advanced bitrate"));
        LinearLayout bitRow = Ui.row(a);
        boolean advancedOn = Logic.advancedBitrateEnabled(targetMode);
        for (int kb : new int[]{0, 1000, 2000, 4000, 8000}) {
            TextView bitChip = Ui.chip(a, a.palette,
                kb == 0 ? "Auto" : (kb / 1000) + " Mbps",
                advancedOn && opts.bitrateKbps == kb,
                v -> {
                    if (!advancedOn) {
                        a.toast("Target size sets the bitrate here. "
                            + "Pick Quick or Auto to choose it yourself.");
                        return;
                    }
                    opts.bitrateKbps = kb;
                    onChange.run();
                });
            if (!advancedOn) {
                // Disabled reads disabled: muted solid, no alpha.
                bitChip.setTextColor(a.palette.muted);
                Ui.setBackgroundKeepPadding(bitChip,
                    Ui.slimSurface(a, Ui.glass(a, a.palette, 20),
                        Logic.CHIP_VISUAL_INSET_DP));
                bitChip.setContentDescription(
                    (kb == 0 ? "Auto" : (kb / 1000) + " Mbps")
                        + ", off in target mode");
            }
            bitRow.addView(bitChip);
        }
        col.addView(flowOf(a, bitRow));
        col.addView(Ui.text(a, Logic.effectiveBitrateLine(effectiveKbps,
                targetMode, opts.bitrateKbps),
            12, a.palette.muted, false));
        col.addView(Ui.spacer(a, 4));
        col.addView(Ui.spacer(a, 10));
        LinearLayout metaRow = Ui.row(a);
        metaRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout metaCol = Ui.column(a);
        metaCol.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        metaCol.addView(Ui.text(a, "Metadata stripped", 13.5f,
            a.palette.text, true));
        metaCol.addView(Ui.text(a,
            "Compressed outputs are written fresh. Location and "
                + "device info are never copied. An already-under "
                + "original copy keeps its own metadata.",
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

    /** Quick tile: one tap straight into the job when opted in. */
    static void quickPick(MainActivity a) {
        a.pickVideoInfo(info -> {
            SetupState state = new SetupState();
            state.platform = Logic.PLATFORMS[0];
            state.exactMb = "10";
            state.quality = "Balanced";
            state.opts = new EncodeOptions(a);
            state.autoStart = a.prefs.quickAutoStart();
            renderSetup(a, info, "Quick", state);
        });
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
        boolean autoStart;
        boolean autoStarted;
        boolean exactFocus;
        Runnable exactDebounce;
        String sampleNote;
        String samplePath;
        boolean sampleRunning;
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
            info.fps, info.sizeBytes, info.durationMs, info.bitrate,
            info.codec, Engine.hasH265Encoder());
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
        smartCard.addView(Ui.text(a,
            "Device-aware encoder tuning is applied during export when "
                + "Media3 has a chipset profile.",
            11.5f, a.palette.muted, false));
        smartCard.addView(Ui.spacer(a, 4));
        smartCard.addView(Ui.text(a,
            Engine.encoderCapabilitySummary(best.h265, info.width,
                info.height, info.fps),
            11.5f, a.palette.muted, false));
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
                state.opts.bitrateKbps = best.bitrateKbps;
                rebuild.run();
            }));
        smartRow.addView(Ui.hSpacer(a, 10));
        smartRow.addView(Ui.tonalButton(a, a.palette, "Trim first",
            v -> tool(a, info, "Trim")));
        equalizeChildren(a, smartRow);
        smartCard.addView(smartRow);
        smartCard.addView(Ui.spacer(a, 10));
        LinearLayout suggestionRow = Ui.row(a);
        for (Logic.SmartSuggestion suggestion : Logic.smartSuggestions(
                info.width, info.height, info.fps, info.sizeBytes,
                info.durationMs, info.bitrate, best.h265)) {
            suggestionRow.addView(Ui.chip(a, a.palette,
                suggestion.label + " ~"
                    + Logic.formatBytes(suggestion.estimatedBytes),
                false, v -> {
                    state.quality = suggestion.quality;
                    state.opts.height = suggestion.capShortSide;
                    state.opts.h265 = best.h265;
                    state.opts.bitrateKbps = 0;
                    rebuild.run();
                }));
        }
        smartCard.addView(flowOf(a, suggestionRow));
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
                    0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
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
                    Ui.setBackgroundKeepPadding(card,
                        Ui.gradient(a, 22));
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
            col.addView(settingRow(a, "One-tap Quick",
                "Start compressing as soon as a video is picked. "
                    + "Quick never returns a bigger file.",
                toggle(a, a.prefs.quickAutoStart(),
                    on -> a.prefs.quickAutoStart(on))));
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
                        pl.name.replace("Discord Nitro Basic",
                                "Nitro Basic")
                            .replace("Discord Nitro", "Nitro"),
                        (pl.limitMb >= 1000
                            ? Logic.trimNum(pl.limitMb / 1000) + " GB"
                            : (int) pl.limitMb + " MB")
                            + (pl.sizeVerified ? "" : " target"),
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
            if (!state.exactMode && state.targetPresetBytes == 0) {
                col.addView(Ui.spacer(a, 10));
                col.addView(Ui.text(a, state.platform.truthLine(),
                    12, a.palette.muted, false));
            }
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
                        // Live estimate: rebuild after a short
                        // pause in typing, focus and cursor kept.
                        if (state.exactDebounce != null) {
                            input.removeCallbacks(state.exactDebounce);
                        }
                        state.exactDebounce = () -> {
                            state.exactFocus = true;
                            rebuild.run();
                        };
                        input.postDelayed(state.exactDebounce,
                            Logic.EXACT_DEBOUNCE_MS);
                    }
                    @Override public void afterTextChanged(Editable s) {}
                });
                col.addView(input);
                if (state.exactFocus) {
                    state.exactFocus = false;
                    input.post(() -> {
                        input.requestFocus();
                        input.setSelection(input.getText().length());
                    });
                }
                col.addView(Ui.spacer(a, 8));
                col.addView(Ui.text(a,
                    "Estimate updates as you type. MB is decimal, "
                        + "the way platforms count.",
                    12, a.palette.muted, false));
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
                long exact = Logic.exactMbToBytes(state.exactMb);
                if (exact > 0) targetBytes = exact;
            } else {
                targetBytes = state.platform.limitBytes();
            }
        }
        int audioBps = state.opts.mute ? 0
            : Logic.clampAudioBitrate(state.opts.audioKbps * 1000,
                Engine.maxAacBitrate());
        int cap = "Quick".equals(mode)
            ? Logic.qualityHeightCap(state.quality) : 0;
        int chosenHeight = state.opts.height;
        if (cap > 0 && chosenHeight == 0) chosenHeight = cap;
        int srcSide = Logic.shortSide(info.width, info.height);
        int effHeight = Logic.effectiveHeight(chosenHeight,
            srcSide > 0 ? srcSide : 1080);
        int outFps = state.opts.fps > 0 ? state.opts.fps
            : (info.fps > 0 ? info.fps : 30);
        Logic.TargetPlan plan = targetBytes != null
            ? Logic.planEncode(targetBytes, info.durationMs,
                audioBps, state.opts.mute, info.width, info.height,
                chosenHeight, outFps, state.opts.h265)
            : null;
        int videoBitrate;
        int effectiveAudioBps = audioBps;
        if (plan != null) {
            videoBitrate = plan.videoBitrate;
            effectiveAudioBps = plan.audioBitrate;
            // Auto step-down: the plan resolution is the truth.
            effHeight = Logic.shortSide(plan.outWidth, plan.outHeight);
        } else if ("Quick".equals(mode) && info.sizeBytes > 0) {
            int byQuality = Logic.suggestedBitrate(effHeight,
                outFps, state.opts.h265, state.quality);
            videoBitrate = Logic.quickVideoBitrate(info.sizeBytes,
                info.durationMs, info.bitrate, audioBps,
                a.prefs.targetRatio(), byQuality);
        } else {
            videoBitrate = Logic.suggestedBitrate(effHeight,
                outFps, state.opts.h265, state.quality);
        }
        if (state.opts.bitrateKbps > 0 && plan == null) {
            videoBitrate = state.opts.bitrateKbps * 1000;
        }
        // Estimate from the effective clamped bitrate, always.
        int[] plannedSize = Logic.aspectSize(info.width, info.height,
            effHeight, state.opts.aspect);
        videoBitrate = Logic.clampVideoBitrate(videoBitrate,
            plannedSize[0], plannedSize[1], outFps);
        long estimate = Logic.estimateBytes(videoBitrate,
            effectiveAudioBps, info.durationMs);
        boolean alreadyUnder = targetBytes != null
            && info.sizeBytes > 0 && info.sizeBytes <= targetBytes;
        boolean feasible = plan == null || plan.feasible || alreadyUnder;
        boolean lowBitrateWarn = feasible && targetBytes != null
            && Logic.bitsPerPixel(videoBitrate, plannedSize[0],
                plannedSize[1], outFps)
                < Logic.minBitsPerPixel(state.opts.h265);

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
                + " long. Even at the smallest settings (" + effHeight
                + "p, no audio) it will be about "
                + Logic.formatBytes(estimate)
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
        } else if (plan != null && plan.steppedDown) {
            note = "Resolution stepped down to " + effHeight
                + "p so quality stays watchable at this size. "
                + "Final file will be measured and checked against the "
                + Logic.formatBytes(targetBytes) + " limit.";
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
            srcSide, effHeight, videoBitrate, plannedSize[0],
            plannedSize[1], outFps, state.opts.h265, chosenHeight);
        if (guard.warning != null && !alreadyUnder) {
            estimateCard.addView(Ui.text(a, guard.warning, 12.5f,
                Ui.PINK, true));
            estimateCard.addView(Ui.spacer(a, 6));
            if (guard.fixLabel != null) {
                TextView fixButton = Ui.tonalButton(a, a.palette,
                    guard.fixLabel, v -> {
                        if (guard.upscale) {
                            state.opts.height = 0;
                        } else if (guard.biggerThanInput) {
                            state.quality = "Smallest";
                            applyQuality(state, "Smallest", info);
                            state.opts.bitrateKbps = 0;
                        } else if (guard.fixCapShortSide > 0) {
                            state.opts.height = guard.fixCapShortSide;
                        }
                        rebuild.run();
                    });
                fixButton.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, Ui.TOUCH_MIN)));
                estimateCard.addView(fixButton);
                estimateCard.addView(Ui.spacer(a, 8));
            }
        }
        estimateCard.addView(Ui.text(a, note, 12, a.palette.muted, false));
        estimateCard.addView(Ui.spacer(a, 10));
        final int sampleVideoBitrate = videoBitrate;
        final int sampleAudioBps = effectiveAudioBps;
        final int sampleEffHeight = effHeight;
        LinearLayout sampleRow = Ui.row(a);
        TextView sampleButton = Ui.tonalButton(a, a.palette,
            state.sampleRunning ? "Making sample..."
                : "Try 4s sample first", v -> {
                if (state.sampleRunning || a.jobRunning) return;
                state.sampleRunning = true;
                state.sampleNote = "Encoding a real 4 second sample "
                    + "with these settings; safe codec fallback is "
                    + "used only if needed...";
                rebuild.run();
                Engine.JobSpec sampleSpec = new Engine.JobSpec();
                sampleSpec.input = info.uri;
                sampleSpec.videoBitrate = sampleVideoBitrate;
                sampleSpec.audioBitrate = sampleAudioBps > 0
                    ? sampleAudioBps : 128_000;
                sampleSpec.h265 = state.opts.h265;
                sampleSpec.capShortSide = sampleEffHeight < srcSide
                    ? sampleEffHeight : 0;
                sampleSpec.sourceWidth = info.width;
                sampleSpec.sourceHeight = info.height;
                sampleSpec.targetWidth = sampleSpec.capShortSide > 0
                    ? plannedSize[0] : 0;
                sampleSpec.targetHeight = sampleSpec.capShortSide > 0
                    ? plannedSize[1] : 0;
                sampleSpec.cropToFit = state.opts.aspect != 0;
                sampleSpec.aspect = state.opts.aspect;
                sampleSpec.fitMode = state.opts.fitMode;
                sampleSpec.panX = state.opts.panX;
                sampleSpec.panY = state.opts.panY;
                if (sampleSpec.cropToFit) {
                    sampleSpec.capShortSide = Math.max(
                        sampleSpec.capShortSide,
                        Math.min(plannedSize[0], plannedSize[1]));
                    sampleSpec.targetWidth = plannedSize[0];
                    sampleSpec.targetHeight = plannedSize[1];
                }
                sampleSpec.frameRate = state.opts.fps;
                sampleSpec.mute = state.opts.mute
                    || sampleAudioBps == 0;
                sampleSpec.volumePercent = state.opts.volumePercent;
                a.runSamplePreview(sampleSpec, info,
                    (file, sampleBytes, sampleMs, error, fallbackNote) -> {
                        state.sampleRunning = false;
                        if (error != null || file == null) {
                            state.sampleNote = "Sample failed: " + error;
                        } else {
                            state.samplePath = file.getAbsolutePath();
                            long full = Logic.sampleEstimateBytes(
                                sampleBytes, sampleMs, info.durationMs);
                            double bpp = Logic.bitsPerPixel(sampleVideoBitrate,
                                plannedSize[0], plannedSize[1], outFps);
                            state.sampleNote = "Sample measured "
                                + Logic.formatBytes(sampleBytes)
                                + " for 4s. Full video about "
                                + Logic.formatBytes(full)
                                + ". Quality density: "
                                + Logic.qualityDensityLabel(bpp,
                                    state.opts.h265) + "."
                                + (fallbackNote == null
                                    || fallbackNote.isEmpty() ? ""
                                    : " Safer codec settings were used: "
                                        + fallbackNote);
                        }
                        rebuild.run();
                    });
            });
        sampleButton.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
        sampleRow.addView(sampleButton);
        if (state.samplePath != null) {
            sampleRow.addView(Ui.hSpacer(a, 10));
            TextView playSample = Ui.tonalButton(a, a.palette,
                "Play sample", v -> {
                    LinearLayout body = Ui.column(a);
                    body.addView(new Ui.PlayerView(a, a.palette,
                        Uri.fromFile(new java.io.File(state.samplePath)),
                        200));
                    sheetDialog(a, "Sample preview", body, "Close", null);
                });
            playSample.setLayoutParams(new LinearLayout.LayoutParams(
                0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
            sampleRow.addView(playSample);
        }
        estimateCard.addView(sampleRow);
        if (state.sampleNote != null) {
            estimateCard.addView(Ui.spacer(a, 8));
            estimateCard.addView(Ui.text(a, state.sampleNote, 12,
                a.palette.muted, false));
        }
        col.addView(estimateCard);
        col.addView(Ui.spacer(a, 18));
        col.addView(optionsBlock(a, state.opts, info, rebuild,
            targetBytes != null, videoBitrate / 1000));
        col.addView(Ui.spacer(a, 22));

        LinearLayout actionArea = Ui.column(a);
        actionArea.setBackground(Ui.sheetSurface(a, a.palette));
        actionArea.setPadding(Ui.dp(a, 20), Ui.dp(a, 10),
            Ui.dp(a, 20), Ui.dp(a, 14));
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
                actionArea.addView(Ui.spacer(a, 12));
            }
            {
                if (!feasible && !a.jobRunning) {
                    TextView trimBtn = Ui.tonalButton(a, a.palette,
                        "Trim this video first",
                        v -> tool(a, info, "Trim"));
                    trimBtn.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, Ui.TOUCH_MIN)));
                    actionArea.addView(trimBtn);
                    actionArea.addView(Ui.spacer(a, 10));
                }
                String label = a.jobRunning ? "Queue this job"
                    : alreadyUnder ? "Save copy · already PASS"
                    : !feasible ? "Compress to smallest possible"
                    : "Compress Video  \u2192";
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
                    if (alreadyUnder && finalTarget != null
                            && (a.jobRunning || !a.jobQueue.isEmpty())) {
                        // Busy: queue a lossless whole-file copy
                        // instead of jumping the line.
                        Engine.JobSpec copySpec = new Engine.JobSpec();
                        copySpec.input = info.uri;
                        copySpec.videoBitrate = finalVideoBitrate;
                        copySpec.audioBitrate = effAudio > 0
                            ? effAudio : 128_000;
                        copySpec.h265 = state.opts.h265;
                        copySpec.sourceWidth = info.width;
                        copySpec.sourceHeight = info.height;
                        copySpec.trimStartMs = 0;
                        copySpec.trimEndMs = info.durationMs;
                        copySpec.losslessTrim = true;
                        copySpec.platformName = presetName;
                        a.executeJob(copySpec, info, "Platform Pass",
                            outName, finalTarget, false,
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
                    } else if (alreadyUnder && finalTarget != null) {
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
                            data.platformName = presetName;
                            data.limitBytes = finalTarget;
                            data.specLine = Logic.specLine(info.width,
                                info.height, state.opts.h265, info.fps,
                                info.bitrate / 1000, 0, false);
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
                        spec.aspect = state.opts.aspect;
                        spec.fitMode = state.opts.fitMode;
                        spec.panX = state.opts.panX;
                        spec.panY = state.opts.panY;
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
                        spec.platformName = finalTarget != null
                            ? presetName : null;
                        spec.neverBigger = "Quick".equals(mode);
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
                    // Disabled reads disabled, solid muted, no alpha.
                    button.setBackground(Ui.glass(a, a.palette, 17));
                    button.setTextColor(a.palette.muted);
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
        if (state.autoStart && !state.autoStarted && !a.jobRunning) {
            state.autoStarted = true;
            actionArea.post(() -> {
                for (int i = 0; i < actionArea.getChildCount(); i++) {
                    View child = actionArea.getChildAt(i);
                    if (child instanceof TextView
                            && ((TextView) child).getText() != null
                            && ((TextView) child).getText().toString()
                                .startsWith("Compress Video")) {
                        child.performClick();
                        break;
                    }
                }
            });
        }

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
        int resizeWidth = 0;
        int resizeExactHeight = 0;
        int resizePercent = 0;
        float speed = 1.5f;
        boolean convertH265;
        String convertQuality = "Original";
        int convertBitrateKbps = 0; // 0 = auto from quality
        int convertHeight = 0; // 0 = original size
        int audioKbps = 192;
        float audioTrimStartSec = 0f;
        float audioTrimEndSec = -1f;
        boolean audioCopy = true;
        int gifDurationSec = 5;
        int gifFps = 12;
        int gifWidth = 480;
        float gifStartSec = 0f;
        float gifEndSec = 5f;
        int gifColors = 256;
        boolean gifDither = true;
        int gifTargetMb = 0; // 0 = no target
        String gifPreviewPath = null;
        boolean losslessTrim = true;
    }

    /** Convert spec from the chosen controls, reused for batch. */
    static Engine.JobSpec convertSpec(MainActivity a,
                                      Store.VideoInfo info,
                                      ToolState state) {
        Engine.JobSpec spec = new Engine.JobSpec();
        spec.input = info.uri;
        spec.h265 = state.convertH265;
        spec.audioBitrate = a.prefs.audioKbps() * 1000;
        spec.volumePercent = a.prefs.volumePercent();
        spec.mute = a.prefs.mute();
        spec.sourceWidth = info.width;
        spec.sourceHeight = info.height;
        boolean originalSize = state.convertHeight == 0;
        boolean originalQuality = "Original".equals(
            state.convertQuality) && state.convertBitrateKbps == 0;
        spec.remux = Logic.remuxPossible(info.codec,
            state.convertH265, info.audioCodec, originalSize,
            originalQuality);
        int side = originalSize
            ? Logic.shortSide(info.width, info.height)
            : state.convertHeight;
        if (state.convertBitrateKbps > 0) {
            spec.videoBitrate = state.convertBitrateKbps * 1000;
        } else if (originalQuality && info.bitrate > 0) {
            spec.videoBitrate = info.bitrate;
        } else {
            spec.videoBitrate = Logic.suggestedBitrate(
                side > 0 ? side : 1080, 30, state.convertH265,
                originalQuality ? "High" : state.convertQuality);
        }
        if (!originalSize) {
            int[] size = Logic.encodeSize(info.width, info.height,
                state.convertHeight);
            spec.capShortSide = state.convertHeight;
            spec.targetWidth = size[0];
            spec.targetHeight = size[1];
        }
        if (spec.remux) {
            spec.trimStartMs = 0;
            spec.trimEndMs = info.durationMs;
        }
        return spec;
    }

    static void tool(MainActivity a, Store.VideoInfo info, String toolName) {
        ToolState state = new ToolState();
        state.trimEndSec = Math.max(1f, info.durationMs / 1000f);
        for (int h : new int[]{1080, 720, 480, 360}) {
            if (h < Logic.shortSide(info.width, info.height)) {
                state.resizeHeight = h; break;
            }
        }
        int[] resizeSize = Logic.encodeSize(info.width, info.height,
            state.resizeHeight);
        state.resizeWidth = resizeSize[0];
        state.resizeExactHeight = resizeSize[1];
        state.convertH265 = !a.prefs.h265();
        state.audioKbps = Math.min(Logic.DEFAULT_AUDIO_KBPS,
            Engine.maxAacBitrate() / 1000);
        state.audioTrimEndSec = Math.max(1f, info.durationMs / 1000f);
        state.audioCopy = Logic.audioCopyPossible(info.audioCodec);
        state.gifEndSec = Math.min(5f,
            Math.max(1f, info.durationMs / 1000f));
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
                TextView trimLabel = Ui.text(a,
                    "Drag the handles on the filmstrip. The player "
                        + "follows the handle you drag.",
                    12.5f, a.palette.muted, false);
                col.addView(trimStrip(a, info, state, trimLabel,
                    rebuild));
                col.addView(Ui.spacer(a, 10));
                col.addView(trimLabel);
                col.addView(Ui.spacer(a, 14));
                // Manual time input, m:ss, applied exactly.
                LinearLayout timeRow = Ui.row(a);
                EditText startField = timeField(a, "Start",
                    Logic.timeInputText(
                        (long) (state.trimStartSec * 1000)));
                EditText endField = timeField(a, "End",
                    Logic.timeInputText(
                        (long) (state.trimEndSec * 1000)));
                startField.setLayoutParams(new LinearLayout.LayoutParams(
                    0, Ui.dp(a, 54), 1f));
                endField.setLayoutParams(new LinearLayout.LayoutParams(
                    0, Ui.dp(a, 54), 1f));
                timeRow.addView(startField);
                timeRow.addView(Ui.hSpacer(a, 12));
                timeRow.addView(endField);
                col.addView(timeRow);
                col.addView(Ui.spacer(a, 12));
                LinearLayout trimActions = Ui.row(a);
                boolean looping = a.cachedPlayer != null
                    && a.cachedPlayer.rangeActive()
                    && a.cachedPlayer.isPlayingNow();
                TextView playSel = Ui.primaryButton(a,
                    looping ? "Pause selection" : "Play selection",
                    v -> {
                        if (a.cachedPlayer == null) return;
                        if (a.cachedPlayer.rangeActive()
                                && a.cachedPlayer.isPlayingNow()) {
                            a.cachedPlayer.pauseNow();
                        } else {
                            a.cachedPlayer.playRange(
                                (long) (state.trimStartSec * 1000),
                                (long) (state.trimEndSec * 1000));
                        }
                        rebuild.run();
                    });
                playSel.setLayoutParams(new LinearLayout.LayoutParams(
                    0, Ui.dp(a, Logic.DIALOG_BUTTON_HEIGHT_DP), 1f));
                trimActions.addView(playSel);
                trimActions.addView(Ui.hSpacer(a, 12));
                TextView setTimes = Ui.tonalButton(a, a.palette,
                    "Set times", v -> {
                        long startMs = Logic.parseTimeInput(
                            startField.getText().toString());
                        long endMs = Logic.parseTimeInput(
                            endField.getText().toString());
                        if (startMs < 0 || endMs < 0) {
                            a.toast("Type times like 0:12 and 1:05.");
                            return;
                        }
                        long[] clamped = Logic.clampTrim(startMs,
                            endMs, info.durationMs);
                        state.trimStartSec = clamped[0] / 1000f;
                        state.trimEndSec = clamped[1] / 1000f;
                        if (a.cachedPlayer != null) {
                            a.cachedPlayer.seekToMs(clamped[0]);
                        }
                        rebuild.run();
                    });
                setTimes.setLayoutParams(new LinearLayout.LayoutParams(
                    0, Ui.dp(a, Logic.DIALOG_BUTTON_HEIGHT_DP), 1f));
                trimActions.addView(setTimes);
                col.addView(trimActions);
                col.addView(Ui.spacer(a, 14));
                col.addView(Ui.sectionLabel(a, a.palette, "Trim mode"));
                LinearLayout modeRow = Ui.row(a);
                modeRow.addView(Ui.chip(a, a.palette,
                    "Lossless copy (fast)", state.losslessTrim,
                    v -> { state.losslessTrim = true; rebuild.run(); }));
                modeRow.addView(Ui.chip(a, a.palette,
                    "Exact re-encode", !state.losslessTrim,
                    v -> { state.losslessTrim = false; rebuild.run(); }));
                col.addView(flowOf(a, modeRow));
                col.addView(Ui.text(a,
                    state.losslessTrim ? Logic.LOSSLESS_TRIM_NOTE
                        : "Re-encodes at the exact times you set. "
                            + "Slower, and quality is re-encoded once.",
                    12, a.palette.muted, false));
                col.addView(Ui.spacer(a, 8));
                col.addView(Ui.text(a,
                    "Clip length " + Logic.formatDuration((long) (
                        (state.trimEndSec - state.trimStartSec) * 1000))
                        + " of " + Logic.formatDuration(info.durationMs),
                    12.5f, a.palette.muted, false));
                break;
            }
            case "Resize": {
                col.addView(Ui.sectionLabel(a, a.palette,
                    "Output size"));
                col.addView(Ui.gradientText(a,
                    Logic.resizeExactLabel(state.resizeWidth,
                        state.resizeExactHeight), 26));
                col.addView(Ui.text(a,
                    "Exact output pixels. Source is "
                        + Logic.resizeExactLabel(info.width,
                            info.height)
                        + ". No upscale, no stretch.",
                    12.5f, a.palette.muted, false));
                col.addView(Ui.spacer(a, 12));
                LinearLayout row = Ui.row(a);
                boolean anyResize = false;
                for (int h : new int[]{2160, 1440, 1080, 720, 480,
                        360}) {
                    if (h >= Logic.shortSide(info.width,
                            info.height)) {
                        continue;
                    }
                    anyResize = true;
                    int[] size = Logic.encodeSize(info.width,
                        info.height, h);
                    row.addView(Ui.chip(a, a.palette,
                        h + "p " + Logic.resizeExactLabel(size[0],
                            size[1]),
                        state.resizePercent == 0
                            && state.resizeWidth == size[0]
                            && state.resizeExactHeight == size[1],
                        v -> {
                            state.resizeHeight = h;
                            state.resizeWidth = size[0];
                            state.resizeExactHeight = size[1];
                            state.resizePercent = 0;
                            rebuild.run();
                        }));
                }
                if (anyResize) {
                    col.addView(flowOf(a, row));
                } else {
                    col.addView(Ui.text(a,
                        "This video is already at the smallest "
                            + "preset size. Custom size below can "
                            + "still make it smaller.",
                        12.5f, a.palette.muted, false));
                }
                col.addView(Ui.sectionLabel(a, a.palette,
                    "Percentage"));
                LinearLayout pctRow = Ui.row(a);
                for (int pct : new int[]{75, 50, 25}) {
                    int[] size = Logic.resizePercentSize(info.width,
                        info.height, pct);
                    pctRow.addView(Ui.chip(a, a.palette,
                        pct + "% " + Logic.resizeExactLabel(size[0],
                            size[1]),
                        state.resizePercent == pct, v -> {
                            state.resizePercent = pct;
                            state.resizeWidth = size[0];
                            state.resizeExactHeight = size[1];
                            rebuild.run();
                        }));
                }
                col.addView(flowOf(a, pctRow));
                col.addView(Ui.sectionLabel(a, a.palette,
                    "Custom width x height"));
                LinearLayout customRow = Ui.row(a);
                EditText widthField = smallInput(a,
                    String.valueOf(state.resizeWidth), "Width");
                widthField.setInputType(InputType.TYPE_CLASS_NUMBER);
                widthField.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                        Ui.dp(a, Ui.TOUCH_MIN), 1f));
                EditText heightField = smallInput(a,
                    String.valueOf(state.resizeExactHeight),
                    "Height");
                heightField.setInputType(InputType.TYPE_CLASS_NUMBER);
                heightField.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                        Ui.dp(a, Ui.TOUCH_MIN), 1f));
                customRow.addView(widthField);
                customRow.addView(Ui.hSpacer(a, 12));
                customRow.addView(heightField);
                col.addView(customRow);
                col.addView(Ui.spacer(a, 10));
                LinearLayout customActions = Ui.row(a);
                TextView applyCustom = Ui.primaryButton(a,
                    "Apply exact size", v -> {
                        try {
                            int wantW = Integer.parseInt(
                                widthField.getText().toString()
                                    .trim());
                            int wantH = Integer.parseInt(
                                heightField.getText().toString()
                                    .trim());
                            int[] size = Logic.customResizeSize(
                                info.width, info.height,
                                wantW, wantH);
                            state.resizeWidth = size[0];
                            state.resizeExactHeight = size[1];
                            state.resizePercent = 0;
                            rebuild.run();
                        } catch (Exception ex) {
                            a.toast("Type width and height "
                                + "numbers first.");
                        }
                    });
                applyCustom.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                        Ui.dp(a, Logic.DIALOG_BUTTON_HEIGHT_DP), 1f));
                customActions.addView(applyCustom);
                customActions.addView(Ui.hSpacer(a, 12));
                TextView keepAspect = Ui.tonalButton(a, a.palette,
                    "Keep aspect", v -> {
                        try {
                            int wantW = Integer.parseInt(
                                widthField.getText().toString()
                                    .trim());
                            int wantH = info.width > 0
                                ? Math.round(wantW
                                    * (float) info.height
                                    / info.width)
                                : state.resizeExactHeight;
                            int[] size = Logic.customResizeSize(
                                info.width, info.height,
                                wantW, wantH);
                            state.resizeWidth = size[0];
                            state.resizeExactHeight = size[1];
                            state.resizePercent = 0;
                            rebuild.run();
                        } catch (Exception ex) {
                            a.toast("Type a width number first.");
                        }
                    });
                keepAspect.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                        Ui.dp(a, Logic.DIALOG_BUTTON_HEIGHT_DP), 1f));
                customActions.addView(keepAspect);
                col.addView(customActions);
                col.addView(Ui.spacer(a, 8));
                col.addView(Ui.text(a,
                    "Custom size is an exact canvas. The whole "
                        + "frame fits inside it, so a different "
                        + "shape gets bars instead of stretching.",
                    12, a.palette.muted, false));
                break;
            }
            case "Speed": {
                if (a.cachedPlayer != null) {
                    a.cachedPlayer.setPreviewSpeed(state.speed);
                }
                TextView speedLabel = Ui.sectionLabel(a, a.palette,
                    "Speed " + Logic.speedLabel(state.speed));
                col.addView(speedLabel);
                col.addView(sliderRange(a, Logic.SPEED_MIN,
                    state.speed, Logic.SPEED_MAX, Ui.VIOLET,
                    value -> {
                        state.speed = Logic.clampSpeed(value);
                        rebuild.run();
                    },
                    value -> {
                        float chosen = Logic.clampSpeed(value);
                        speedLabel.setText("SPEED "
                            + Logic.speedLabel(chosen));
                        if (a.cachedPlayer != null) {
                            a.cachedPlayer.setPreviewSpeed(chosen);
                        }
                    }));
                LinearLayout row = Ui.row(a);
                for (float s : new float[]{0.25f, 0.5f, 1f, 1.5f,
                        2f, 4f}) {
                    row.addView(Ui.chip(a, a.palette,
                        Logic.speedLabel(s), state.speed == s,
                        v -> { state.speed = s; rebuild.run(); }));
                }
                col.addView(flowOf(a, row));
                col.addView(Ui.text(a,
                    "New length about " + Logic.formatDuration(
                        (long) (info.durationMs / state.speed))
                        + ". The preview above plays at "
                        + Logic.speedLabel(state.speed)
                        + " too. Audio pitch stays natural.",
                    12.5f, a.palette.muted, false));
                break;
            }
            case "Extract Audio": {
                col.addView(Ui.sectionLabel(a, a.palette,
                    "Audio quality"));
                LinearLayout row = Ui.row(a);
                for (int kb : Logic.audioChipsKbps(
                        Engine.maxAacBitrate() / 1000)) {
                    if (kb < 128) continue;
                    row.addView(Ui.chip(a, a.palette, kb + "k",
                        state.audioKbps == kb && !state.audioCopy,
                        v -> {
                            state.audioKbps = kb;
                            state.audioCopy = false;
                            rebuild.run();
                        }));
                }
                col.addView(flowOf(a, row));
                col.addView(Ui.sectionLabel(a, a.palette, "Mode"));
                LinearLayout modeRow = Ui.row(a);
                if (Logic.audioCopyPossible(info.audioCodec)) {
                    modeRow.addView(Ui.chip(a, a.palette,
                        "Fast copy (AAC)", state.audioCopy,
                        v -> { state.audioCopy = true; rebuild.run(); }));
                }
                modeRow.addView(Ui.chip(a, a.palette,
                    "Re-encode exact", !state.audioCopy,
                    v -> { state.audioCopy = false; rebuild.run(); }));
                col.addView(flowOf(a, modeRow));
                col.addView(Ui.text(a, state.audioCopy
                    ? "Audio is copied without re-encoding, so "
                        + "quality is unchanged. Trim start snaps "
                        + "to the nearest audio frame."
                    : "Re-encodes at the exact trim times and "
                        + "chosen bitrate.",
                    12, a.palette.muted, false));
                col.addView(Ui.spacer(a, 12));
                TextView audioStartLabel = Ui.sectionLabel(a,
                    a.palette, "Trim start "
                        + Logic.formatDuration(
                            (long) (state.audioTrimStartSec * 1000)));
                col.addView(audioStartLabel);
                col.addView(slider(a, state.audioTrimStartSec,
                    Math.max(1f, durSec - 1f), Ui.VIOLET,
                    value -> {
                        state.audioTrimStartSec = Math.min(value,
                            state.audioTrimEndSec - 1f);
                        rebuild.run();
                    },
                    value -> audioStartLabel.setText("TRIM START "
                        + Logic.formatDuration((long) (value * 1000)))));
                TextView audioEndLabel = Ui.sectionLabel(a,
                    a.palette, "Trim end "
                        + Logic.formatDuration(
                            (long) (state.audioTrimEndSec * 1000)));
                col.addView(audioEndLabel);
                col.addView(slider(a, state.audioTrimEndSec,
                    Math.max(1f, durSec), Ui.PINK,
                    value -> {
                        state.audioTrimEndSec = Math.max(value,
                            state.audioTrimStartSec + 1f);
                        rebuild.run();
                    },
                    value -> audioEndLabel.setText("TRIM END "
                        + Logic.formatDuration((long) (value * 1000)))));
                col.addView(Ui.text(a,
                    "Clip length " + Logic.formatDuration((long) (
                        (state.audioTrimEndSec
                            - state.audioTrimStartSec) * 1000))
                        + ". Saved as an M4A audio file in "
                        + "Music/ZyroCompress. This phone encoder "
                        + "tops out at "
                        + (Engine.maxAacBitrate() / 1000)
                        + "k, so every chip above is real. "
                        + Logic.EXTRACT_TAGS_NOTE,
                    12.5f, a.palette.muted, false));
                break;
            }
            case "Convert": {
                col.addView(Ui.text(a, Logic.CONVERT_FORMATS_NOTE,
                    12.5f, a.palette.muted, false));
                col.addView(Ui.spacer(a, 12));
                col.addView(Ui.sectionLabel(a, a.palette,
                    "Convert to"));
                LinearLayout row = Ui.row(a);
                row.addView(Ui.chip(a, a.palette, "H.265 MP4",
                    state.convertH265,
                    v -> { state.convertH265 = true; rebuild.run(); }));
                row.addView(Ui.chip(a, a.palette, "H.264 MP4",
                    !state.convertH265,
                    v -> { state.convertH265 = false; rebuild.run(); }));
                col.addView(flowOf(a, row));
                col.addView(Ui.text(a, Logic.H265_TRADEOFF_NOTE
                    + (state.convertH265
                            && !Engine.hasH265Encoder()
                        ? " This phone has no H.265 encoder, so "
                            + "the result will be H.264 and the "
                            + "note will say so." : ""),
                    12, a.palette.muted, false));
                col.addView(Ui.spacer(a, 12));
                col.addView(Ui.sectionLabel(a, a.palette, "Quality"));
                LinearLayout qualityRow = Ui.row(a);
                for (String q : new String[]{"Original", "High",
                        "Balanced", "Smallest"}) {
                    qualityRow.addView(Ui.chip(a, a.palette, q,
                        q.equals(state.convertQuality)
                            && state.convertBitrateKbps == 0,
                        v -> {
                            state.convertQuality = q;
                            state.convertBitrateKbps = 0;
                            rebuild.run();
                        }));
                }
                col.addView(flowOf(a, qualityRow));
                TextView bitrateLabel = Ui.sectionLabel(a, a.palette,
                    state.convertBitrateKbps > 0
                        ? "Bitrate " + state.convertBitrateKbps
                            + " kbps"
                        : "Bitrate auto from quality");
                col.addView(bitrateLabel);
                int autoKbps = convertSpec(a, info, state)
                    .videoBitrate / 1000;
                col.addView(sliderRange(a, 500,
                    state.convertBitrateKbps > 0
                        ? state.convertBitrateKbps
                        : Math.max(500, Math.min(20000, autoKbps)),
                    20000, Ui.VIOLET,
                    value -> {
                        state.convertBitrateKbps =
                            Math.round(value / 100f) * 100;
                        rebuild.run();
                    },
                    value -> bitrateLabel.setText("BITRATE "
                        + (Math.round(value / 100f) * 100)
                        + " KBPS")));
                col.addView(Ui.sectionLabel(a, a.palette,
                    "Resolution"));
                LinearLayout resRow = Ui.row(a);
                resRow.addView(Ui.chip(a, a.palette,
                    "Original " + Logic.resizeExactLabel(info.width,
                        info.height),
                    state.convertHeight == 0,
                    v -> { state.convertHeight = 0; rebuild.run(); }));
                for (int h : new int[]{1080, 720, 480, 360}) {
                    if (h >= Logic.shortSide(info.width,
                            info.height)) {
                        continue;
                    }
                    int[] size = Logic.encodeSize(info.width,
                        info.height, h);
                    resRow.addView(Ui.chip(a, a.palette,
                        h + "p " + Logic.resizeExactLabel(size[0],
                            size[1]),
                        state.convertHeight == h,
                        v -> {
                            state.convertHeight = h;
                            rebuild.run();
                        }));
                }
                col.addView(flowOf(a, resRow));
                boolean remuxReady = convertSpec(a, info, state).remux;
                col.addView(Ui.text(a, remuxReady
                    ? "Stream copy ready: same codec, original "
                        + "size and quality, so video and audio "
                        + "copy without re-encoding."
                    : "This will re-encode. Stream copy needs the "
                        + "same codec, original size, Original "
                        + "quality and AAC audio.",
                    12.5f, a.palette.muted, false));
                col.addView(Ui.spacer(a, 12));
                TextView convertMore = Ui.tonalButton(a, a.palette,
                    "Convert more videos (batch queue)", v -> {
                        a.pickVideos(uris -> {
                            int queued = 0;
                            for (Uri uri : uris) {
                                Store.VideoInfo other =
                                    Store.videoInfo(a, uri);
                                if (other == null
                                        || other.durationMs <= 0) {
                                    continue;
                                }
                                String name = a.buildOutputName(
                                    other, "Convert", "mp4", 0,
                                    a.prefs.audioKbps(), false,
                                    state.convertH265, other.height,
                                    0);
                                a.executeJob(
                                    convertSpec(a, other, state),
                                    other, "Convert", name, null,
                                    false,
                                    new MainActivity.JobCallback() {
                                        @Override public void onDone(
                                                MainActivity.ResultData
                                                    data) {
                                            a.toast("Converted "
                                                + data.title);
                                        }
                                        @Override public void onError(
                                                String msg) {
                                            a.toast(msg);
                                        }
                                    });
                                queued++;
                            }
                            a.toast(queued == 0
                                ? "No readable videos selected."
                                : queued + " videos added to the "
                                    + "convert queue.");
                            rebuild.run();
                        });
                    });
                convertMore.setLayoutParams(
                    new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Ui.dp(a, Ui.TOUCH_MIN)));
                col.addView(convertMore);
                break;
            }
            case "To GIF": {
                long gifStartMs = (long) (state.gifStartSec * 1000);
                long gifEndMs = (long) (state.gifEndSec * 1000);
                int[] gifPlan = state.gifTargetMb > 0
                    ? Logic.gifPlanForTarget(
                        state.gifTargetMb * 1_000_000L, gifStartMs,
                        gifEndMs, state.gifFps, state.gifWidth,
                        state.gifColors, state.gifDither,
                        info.width, info.height)
                    : new int[]{state.gifFps, state.gifWidth,
                        state.gifColors};
                TextView gifStartLabel = Ui.sectionLabel(a, a.palette,
                    "Start " + Logic.formatDuration(gifStartMs));
                col.addView(gifStartLabel);
                col.addView(slider(a, state.gifStartSec,
                    Math.max(1f, durSec - 0.5f), Ui.VIOLET,
                    value -> {
                        state.gifStartSec = Logic.snapGifTimeSec(
                            Math.min(value, state.gifEndSec - 0.5f),
                            durSec);
                        state.gifPreviewPath = null;
                        rebuild.run();
                    },
                    value -> gifStartLabel.setText("START "
                        + Logic.formatDuration((long) (value * 1000)))));
                TextView gifEndLabel = Ui.sectionLabel(a, a.palette,
                    "End " + Logic.formatDuration(gifEndMs)
                        + " exact");
                col.addView(gifEndLabel);
                col.addView(slider(a, state.gifEndSec,
                    Math.max(1f, durSec), Ui.PINK,
                    value -> {
                        state.gifEndSec = Logic.snapGifTimeSec(
                            Math.max(value, state.gifStartSec + 0.5f),
                            durSec);
                        state.gifPreviewPath = null;
                        rebuild.run();
                    },
                    value -> gifEndLabel.setText("END "
                        + Logic.formatDuration((long) (value * 1000))
                        + " EXACT")));
                col.addView(Ui.sectionLabel(a, a.palette,
                    "Duration"));
                LinearLayout durRow = Ui.row(a);
                for (int d : new int[]{3, 5, 10}) {
                    durRow.addView(Ui.chip(a, a.palette, d + "s",
                        Math.abs((state.gifEndSec
                            - state.gifStartSec) - d) < 0.05f,
                        v -> {
                            state.gifDurationSec = d;
                            state.gifEndSec = Logic.snapGifTimeSec(
                                state.gifStartSec + d, durSec);
                            if (state.gifEndSec
                                    - state.gifStartSec < d
                                    && state.gifEndSec >= durSec) {
                                state.gifStartSec =
                                    Logic.snapGifTimeSec(
                                        state.gifEndSec - d, durSec);
                            }
                            state.gifPreviewPath = null;
                            rebuild.run();
                        }));
                }
                col.addView(flowOf(a, durRow));
                col.addView(Ui.sectionLabel(a, a.palette,
                    "Frame rate"));
                LinearLayout fpsRow = Ui.row(a);
                for (int f : Logic.GIF_FPS) {
                    fpsRow.addView(Ui.chip(a, a.palette, f + "fps",
                        state.gifFps == f, v -> {
                            state.gifFps = f;
                            state.gifPreviewPath = null;
                            rebuild.run();
                        }));
                }
                col.addView(flowOf(a, fpsRow));
                col.addView(Ui.sectionLabel(a, a.palette, "Width"));
                LinearLayout widthRow = Ui.row(a);
                for (int w : new int[]{320, 480, 640}) {
                    widthRow.addView(Ui.chip(a, a.palette, w + "px",
                        state.gifWidth == w, v -> {
                            state.gifWidth = w;
                            state.gifPreviewPath = null;
                            rebuild.run();
                        }));
                }
                col.addView(flowOf(a, widthRow));
                col.addView(Ui.sectionLabel(a, a.palette,
                    "Colours"));
                LinearLayout colorRow = Ui.row(a);
                for (int c : Logic.GIF_COLORS) {
                    colorRow.addView(Ui.chip(a, a.palette,
                        c + " colours", state.gifColors == c,
                        v -> {
                            state.gifColors = c;
                            state.gifPreviewPath = null;
                            rebuild.run();
                        }));
                }
                col.addView(flowOf(a, colorRow));
                col.addView(Ui.sectionLabel(a, a.palette,
                    "Dithering"));
                LinearLayout ditherRow = Ui.row(a);
                ditherRow.addView(Ui.chip(a, a.palette,
                    "On, smoother gradients", state.gifDither,
                    v -> {
                        state.gifDither = true;
                        state.gifPreviewPath = null;
                        rebuild.run();
                    }));
                ditherRow.addView(Ui.chip(a, a.palette, "Off",
                    !state.gifDither, v -> {
                        state.gifDither = false;
                        state.gifPreviewPath = null;
                        rebuild.run();
                    }));
                col.addView(flowOf(a, ditherRow));
                col.addView(Ui.sectionLabel(a, a.palette,
                    "Target size auto"));
                LinearLayout targetRow = Ui.row(a);
                for (int mb : new int[]{0, 2, 5, 10, 16}) {
                    targetRow.addView(Ui.chip(a, a.palette,
                        mb == 0 ? "No target" : mb + " MB",
                        state.gifTargetMb == mb, v -> {
                            state.gifTargetMb = mb;
                            state.gifPreviewPath = null;
                            rebuild.run();
                        }));
                }
                col.addView(flowOf(a, targetRow));
                int[] planSize = Logic.gifSize(info.width,
                    info.height, gifPlan[1]);
                int planFrames = Logic.gifFrameTimesRange(gifStartMs,
                    gifEndMs, gifPlan[0]).length;
                long estimate = Logic.gifEstimateBytes(planSize[0],
                    planSize[1], planFrames, gifPlan[2],
                    state.gifDither);
                col.addView(Ui.text(a,
                    "Plan: " + Logic.gifPlanLabel(gifPlan[0],
                        gifPlan[1], gifPlan[2], state.gifDither)
                        + " · " + planFrames + " frames · about "
                        + Logic.formatBytes(estimate)
                        + (state.gifTargetMb > 0
                            ? ". If the real file is over "
                                + state.gifTargetMb
                                + " MB, it encodes again smaller."
                            : "."),
                    12.5f, a.palette.muted, false));
                col.addView(Ui.spacer(a, 12));
                LinearLayout previewCard = Ui.card(a, a.palette);
                previewCard.addView(Ui.sectionLabel(a, a.palette,
                    "Preview"));
                if (state.gifPreviewPath != null) {
                    ImageView preview = new ImageView(a);
                    preview.setScaleType(
                        ImageView.ScaleType.CENTER_CROP);
                    preview.setClipToOutline(true);
                    preview.setLayoutParams(new LinearLayout
                        .LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            Ui.dp(a, 180)));
                    try {
                        if (android.os.Build.VERSION.SDK_INT >= 28) {
                            android.graphics.drawable.Drawable drawable =
                                android.graphics.ImageDecoder
                                    .decodeDrawable(android.graphics
                                        .ImageDecoder.createSource(
                                            new java.io.File(
                                                state.gifPreviewPath)));
                            preview.setImageDrawable(drawable);
                            if (drawable instanceof android.graphics
                                    .drawable.AnimatedImageDrawable) {
                                ((android.graphics.drawable
                                    .AnimatedImageDrawable) drawable)
                                    .start();
                            }
                        } else {
                            // ImageDecoder is API 28; older Android
                            // shows the first GIF frame, honestly
                            // still, from the same file.
                            android.graphics.Bitmap frame =
                                android.graphics.BitmapFactory
                                    .decodeFile(state.gifPreviewPath);
                            if (frame == null) {
                                throw new Exception("no frame");
                            }
                            preview.setImageBitmap(frame);
                        }
                    } catch (Exception ex) {
                        preview.setBackground(
                            Ui.gradient(a, 16));
                    }
                    previewCard.addView(preview);
                    previewCard.addView(Ui.spacer(a, 8));
                }
                TextView previewButton = Ui.tonalButton(a, a.palette,
                    state.gifPreviewPath == null
                        ? "Play preview" : "Refresh preview",
                    v -> {
                        a.toast("Making preview...");
                        int previewWidth = Math.min(gifPlan[1], 320);
                        a.thumbExecutor.execute(() -> {
                            try {
                                java.io.File tmp = new java.io.File(
                                    a.getCacheDir(),
                                    "gif_preview_"
                                        + System.currentTimeMillis()
                                        + ".gif");
                                new Engine(a).runGif(info.uri,
                                    gifStartMs, gifEndMs, gifPlan[0],
                                    previewWidth, info.width,
                                    info.height, gifPlan[2],
                                    state.gifDither, tmp, null);
                                a.main.post(() -> {
                                    state.gifPreviewPath =
                                        tmp.getAbsolutePath();
                                    rebuild.run();
                                });
                            } catch (Exception ex) {
                                a.main.post(() -> a.toast(
                                    "Preview could not be made."));
                            }
                        });
                    });
                previewButton.setLayoutParams(
                    new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Ui.dp(a, Ui.TOUCH_MIN)));
                previewCard.addView(previewButton);
                previewCard.addView(Ui.spacer(a, 8));
                previewCard.addView(Ui.text(a,
                    "Preview uses the same timing, colours and "
                        + "dithering at up to 320px wide, so it "
                        + "stays quick. The saved GIF uses the "
                        + "full plan above.",
                    12, a.palette.muted, false));
                col.addView(previewCard);
                col.addView(Ui.spacer(a, 8));
                col.addView(Ui.text(a,
                    "Real frames from your video, saved as an "
                        + "animated GIF in Pictures/ZyroCompress.",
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
                actionArea.addView(Ui.spacer(a, 12));
            }
            {
                String label;
                switch (toolName) {
                    case "Trim": label = "Save trimmed clip"; break;
                    case "Resize": label = "Resize video"; break;
                    case "Speed": label = "Save at " + Logic.speedLabel(state.speed) + " speed"; break;
                    case "Extract Audio": label = "Extract audio"; break;
                    case "To GIF": label = "Create GIF"; break;
                    default: label = "Convert video";
                }
                actionArea.addView(Ui.primaryButton(a,
                    a.jobRunning ? "Queue: " + label : label, v -> {
                    if ("Resize".equals(toolName)
                            && state.resizeWidth >= info.width
                            && state.resizeExactHeight >= info.height) {
                        a.toast("Choose a size smaller than the "
                            + "original first.");
                        return;
                    }
                    if ("To GIF".equals(toolName)) {
                        a.executeGifJob(info,
                            (long) (state.gifStartSec * 1000),
                            (long) (state.gifEndSec * 1000),
                            state.gifFps, state.gifWidth,
                            state.gifColors, state.gifDither,
                            state.gifTargetMb * 1_000_000L,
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
                            spec.losslessTrim = state.losslessTrim;
                            break;
                        case "Resize":
                            spec.videoBitrate = Logic.suggestedBitrate(
                                Logic.shortSide(state.resizeWidth,
                                    state.resizeExactHeight),
                                30, a.prefs.h265(), "Balanced");
                            spec.capShortSide = Logic.shortSide(
                                state.resizeWidth,
                                state.resizeExactHeight);
                            spec.targetWidth = state.resizeWidth;
                            spec.targetHeight =
                                state.resizeExactHeight;
                            break;
                        case "Speed":
                            spec.videoBitrate = baseBitrate;
                            spec.speed = state.speed;
                            break;
                        case "Extract Audio":
                            spec.removeVideo = true;
                            spec.audioBitrate = state.audioKbps * 1000;
                            spec.trimStartMs =
                                (long) (state.audioTrimStartSec
                                    * 1000);
                            spec.trimEndMs =
                                (long) (state.audioTrimEndSec * 1000);
                            spec.audioCopy = state.audioCopy
                                && Logic.audioCopyPossible(
                                    info.audioCodec);
                            spec.mute = false;
                            break;
                        case "Convert":
                            spec = convertSpec(a, info, state);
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

    /** Manual m:ss time field, glass style, digits and colon. */
    static EditText timeField(MainActivity a, String label,
                              String value) {
        EditText field = new EditText(a);
        field.setText(value);
        field.setHint(label + " m:ss");
        field.setContentDescription(label + " time");
        field.setSingleLine(true);
        field.setGravity(Gravity.CENTER);
        field.setTextColor(a.palette.text);
        field.setHintTextColor(a.palette.muted);
        field.setTextSize(15);
        field.setBackground(Ui.glass(a, a.palette, 16));
        field.setPadding(Ui.dp(a, 12), 0, Ui.dp(a, 12), 0);
        field.setInputType(InputType.TYPE_CLASS_TEXT);
        field.setKeyListener(android.text.method.DigitsKeyListener
            .getInstance("0123456789:."));
        return field;
    }

    interface TrimDragListener {
        void onDrag(long startMs, long endMs, boolean released,
                    int handle);
    }

    /** Draggable start and end handles over the filmstrip. */
    static final class TrimOverlayView extends View {
        private final MainActivity activity;
        private float startFraction;
        private float endFraction;
        private TrimDragListener listener;
        private int activeHandle = -1;
        private final android.graphics.Paint scrim =
            new android.graphics.Paint();
        private final android.graphics.Paint border =
            new android.graphics.Paint();
        private final android.graphics.Paint handle =
            new android.graphics.Paint();
        private final android.graphics.Paint grip =
            new android.graphics.Paint();

        TrimOverlayView(MainActivity a, float startFraction,
                        float endFraction, TrimDragListener listener) {
            super(a);
            this.activity = a;
            this.startFraction = startFraction;
            this.endFraction = endFraction;
            this.listener = listener;
            scrim.setColor(0x8C05050F);
            border.setColor(Ui.VIOLET);
            border.setStyle(android.graphics.Paint.Style.STROKE);
            border.setStrokeWidth(Ui.dp(a, 2));
            border.setAntiAlias(true);
            handle.setAntiAlias(true);
            grip.setColor(Color.WHITE);
            grip.setStrokeWidth(Ui.dp(a, 2));
            grip.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            grip.setAntiAlias(true);
            setContentDescription("Trim handles");
        }

        @Override protected void onDraw(android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            if (w <= 0) return;
            float left = startFraction * w;
            float right = endFraction * w;
            canvas.drawRect(0, 0, left, h, scrim);
            canvas.drawRect(right, 0, w, h, scrim);
            canvas.drawRect(left, Ui.dp(activity, 1), right,
                h - Ui.dp(activity, 1), border);
            drawHandle(canvas, left, h, Ui.VIOLET);
            drawHandle(canvas, right, h, Ui.PINK);
        }

        private void drawHandle(android.graphics.Canvas canvas,
                                float x, float h, int color) {
            float hw = Ui.dp(activity, 18);
            float hx = Math.max(0, Math.min(getWidth() - hw, x - hw / 2f));
            handle.setColor(color);
            canvas.drawRoundRect(hx, 0, hx + hw, h,
                Ui.dp(activity, 8), Ui.dp(activity, 8), handle);
            float cx = hx + hw / 2f;
            float cy = h / 2f;
            float gl = Ui.dp(activity, 7);
            canvas.drawLine(cx - Ui.dp(activity, 3), cy - gl,
                cx - Ui.dp(activity, 3), cy + gl, grip);
            canvas.drawLine(cx + Ui.dp(activity, 3), cy - gl,
                cx + Ui.dp(activity, 3), cy + gl, grip);
        }

        @Override public boolean onTouchEvent(
                android.view.MotionEvent e) {
            float fraction = getWidth() <= 0 ? 0
                : Math.max(0f, Math.min(1f, e.getX() / getWidth()));
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    activeHandle = Logic.trimHandleAt(fraction,
                        startFraction, endFraction);
                    if (activeHandle < 0) return false;
                    if (getParent() != null) {
                        getParent()
                            .requestDisallowInterceptTouchEvent(true);
                    }
                    return true;
                case android.view.MotionEvent.ACTION_MOVE:
                    if (activeHandle < 0) return false;
                    float minGap = 0.02f;
                    if (activeHandle == 0) {
                        startFraction = Math.min(fraction,
                            endFraction - minGap);
                    } else {
                        endFraction = Math.max(fraction,
                            startFraction + minGap);
                    }
                    invalidate();
                    if (listener != null) {
                        listener.onDrag(
                            Math.round(startFraction * 1000),
                            Math.round(endFraction * 1000), false,
                            activeHandle);
                    }
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    if (activeHandle >= 0 && listener != null) {
                        listener.onDrag(
                            Math.round(startFraction * 1000),
                            Math.round(endFraction * 1000), true,
                            activeHandle);
                    }
                    activeHandle = -1;
                    if (getParent() != null) {
                        getParent()
                            .requestDisallowInterceptTouchEvent(false);
                    }
                    return true;
                default:
                    return super.onTouchEvent(e);
            }
        }
    }

    /**
     * Film strip of real frames with draggable trim handles.
     * Dragging seeks the player to that handle; release rebuilds
     * so times, fields and clip length agree.
     */
    static View trimStrip(MainActivity a, Store.VideoInfo info,
                          ToolState state, TextView label,
                          Runnable rebuild) {
        FrameLayout wrap = new FrameLayout(a);
        LinearLayout strip = Ui.row(a);
        strip.setBackground(Ui.glass(a, a.palette, 16));
        strip.setPadding(Ui.dp(a, 6), Ui.dp(a, 6),
            Ui.dp(a, 6), Ui.dp(a, 6));
        int frames = 6;
        for (int i = 0; i < frames; i++) {
            final long atMs = (long) (info.durationMs * (i + 0.5f) / frames);
            ImageView frame = new ImageView(a);
            frame.setBackground(Ui.gradient(a, 10));
            frame.setScaleType(ImageView.ScaleType.CENTER_CROP);
            frame.setClipToOutline(true);
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                0, Ui.dp(a, 62), 1f);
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
        wrap.addView(strip, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        float durSec = Math.max(1f, info.durationMs / 1000f);
        final long[] lastSeekAt = {0};
        TrimOverlayView overlay = new TrimOverlayView(a,
            state.trimStartSec / durSec, state.trimEndSec / durSec,
            (startPermille, endPermille, released, handle) -> {
                long startMs = startPermille * info.durationMs / 1000;
                long endMs = endPermille * info.durationMs / 1000;
                long[] clamped = Logic.clampTrim(startMs, endMs,
                    info.durationMs);
                state.trimStartSec = clamped[0] / 1000f;
                state.trimEndSec = clamped[1] / 1000f;
                label.setText("Start "
                    + Logic.formatDuration(clamped[0]) + " \u00b7 End "
                    + Logic.formatDuration(clamped[1]) + " \u00b7 Clip "
                    + Logic.formatDuration(clamped[1] - clamped[0]));
                long nowMs = android.os.SystemClock.elapsedRealtime();
                if (a.cachedPlayer != null
                        && (released || nowMs - lastSeekAt[0] > 120)) {
                    // Player follows the handle being dragged,
                    // throttled so seeks never queue up.
                    lastSeekAt[0] = nowMs;
                    a.cachedPlayer.seekToMs(
                        handle == 0 ? clamped[0] : clamped[1]);
                }
                if (released) rebuild.run();
            });
        wrap.addView(overlay, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, 74)));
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
        return sliderRange(a, 0f, value, max, color, cb, live);
    }

    /**
     * 48dp slider with a light tick at each detent step, so a
     * value can be felt as well as seen. Tick dedupe in
     * MainActivity keeps it from buzzing continuously.
     */
    static SeekBar sliderRange(MainActivity a, float min, float value,
                               float max, int color,
                               SliderCallback cb,
                               SliderCallback live) {
        SeekBar bar = new SeekBar(a);
        Ui.styleSeekBar(bar);
        bar.setMax(1000);
        float span = Math.max(0.001f, max - min);
        bar.setProgress(Math.max(0, Math.min(1000,
            Math.round((value - min) / span * 1000))));
        bar.getProgressDrawable().setColorFilter(
            color, android.graphics.PorterDuff.Mode.SRC_IN);
        bar.getThumb().setColorFilter(
            color, android.graphics.PorterDuff.Mode.SRC_IN);
        bar.setLayoutParams(Ui.lp(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, Logic.SLIDER_TOUCH_HEIGHT_DP)));
        bar.setMinimumHeight(Ui.dp(a, Logic.SLIDER_TOUCH_HEIGHT_DP));
        final float[] lastTick = {value};
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(
                    SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                float current = min + progress / 1000f * span;
                if (Logic.sliderTickDue(lastTick[0], current,
                        span / 40f)) {
                    lastTick[0] = current;
                    a.hapticTick(seekBar);
                }
                if (live != null) live.onValue(current);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                cb.onValue(min + seekBar.getProgress() / 1000f * span);
            }
        });
        return bar;
    }

    // ------------------------------------------------------------ Smart Scan

    static final class ScanState {
        List<Store.VideoInfo> videos = new ArrayList<>();
        final java.util.Set<String> selected = new java.util.HashSet<>();
        String tier = "All sizes";
        String sort = "Biggest";
        long totalBytes = 0;
        boolean complete = true;
        boolean cancelled = false;
        // Rows render in pages so a 1,000 video library never
        // builds 1,000 cards at once. The scan itself has no cap.
        int shownLimit = Logic.SCAN_PAGE_SIZE;
    }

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

        ScanState state = new ScanState();
        java.util.concurrent.atomic.AtomicBoolean scanCancelled =
            new java.util.concurrent.atomic.AtomicBoolean(false);
        TextView cancelScan = Ui.tonalButton(a, a.palette,
            "Cancel scan", v -> {
                scanCancelled.set(true);
                a.toast("Scan cancelled.");
                a.showMain("Compress");
            });
        LinearLayout cancelRow = Ui.row(a);
        cancelRow.setGravity(Gravity.CENTER);
        cancelRow.addView(cancelScan);
        col.addView(Ui.spacer(a, 16));
        col.addView(cancelRow);
        a.scanExecutor.execute(() -> {
            Store.ScanResult result =
                Store.scanAllVideos(a, scanCancelled);
            a.main.post(() -> {
                if (scanCancelled.get()) return;
                state.videos = result.videos;
                state.totalBytes = result.totalBytes;
                state.complete = result.complete;
                state.cancelled = result.cancelled;
                renderScan(a, col, state);
            });
        });
    }

    static void renderScan(MainActivity a, LinearLayout col,
                           ScanState state) {
        // Keep scroll where the user is: ticking a checkbox far
        // down the list must not jump back to the top.
        android.widget.ScrollView scroll = col.getParent()
            instanceof android.widget.ScrollView
            ? (android.widget.ScrollView) col.getParent() : null;
        int scrollY = scroll == null ? 0 : scroll.getScrollY();
        col.removeAllViews();
        if (scroll != null && scrollY > 0) {
            scroll.getViewTreeObserver().addOnPreDrawListener(
                new android.view.ViewTreeObserver.OnPreDrawListener() {
                    @Override public boolean onPreDraw() {
                        scroll.getViewTreeObserver()
                            .removeOnPreDrawListener(this);
                        scroll.scrollTo(0, scrollY);
                        return true;
                    }
                });
        }
        if (state.videos.isEmpty()) {
            TextView t = Ui.text(a, state.complete
                ? "No videos found on this phone"
                : "Some storage could not be read",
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
        Runnable rebuild = () -> renderScan(a, col, state);
        col.addView(Ui.text(a,
            "Tick videos to compress together, or tap one to "
                + "compress it alone.",
            12.5f, a.palette.muted, false));
        col.addView(Ui.spacer(a, 6));
        col.addView(Ui.text(a,
            Logic.scanSummaryLine(state.videos.size(),
                state.totalBytes, state.complete),
            12.5f, a.palette.muted, true));
        col.addView(Ui.spacer(a, 12));
        col.addView(Ui.sectionLabel(a, a.palette, "Size"));
        LinearLayout tierRow = Ui.row(a);
        for (String tier : Logic.SCAN_TIERS) {
            tierRow.addView(Ui.chip(a, a.palette, tier,
                tier.equals(state.tier), v -> {
                    state.tier = tier;
                    state.shownLimit = Logic.SCAN_PAGE_SIZE;
                    rebuild.run();
                }));
        }
        col.addView(flowOf(a, tierRow));
        col.addView(Ui.sectionLabel(a, a.palette, "Sort"));
        LinearLayout sortRow = Ui.row(a);
        for (String sort : Logic.SCAN_SORTS) {
            sortRow.addView(Ui.chip(a, a.palette, sort,
                sort.equals(state.sort), v -> {
                    state.sort = sort;
                    state.shownLimit = Logic.SCAN_PAGE_SIZE;
                    rebuild.run();
                }));
        }
        col.addView(flowOf(a, sortRow));

        List<Store.VideoInfo> shown = new ArrayList<>();
        for (Store.VideoInfo info : state.videos) {
            if (Logic.scanTierMatches(info.sizeBytes, state.tier)) {
                shown.add(info);
            }
        }
        shown.sort((x, y) -> Logic.scanSortCompare(state.sort,
            x.sizeBytes, x.durationMs, x.name,
            y.sizeBytes, y.durationMs, y.name));

        List<Store.VideoInfo> selected = new ArrayList<>();
        long selectedTotal = 0;
        long selectedEstimate = 0;
        for (Store.VideoInfo info : state.videos) {
            if (state.selected.contains(info.uri.toString())) {
                selected.add(info);
                selectedTotal += info.sizeBytes;
                selectedEstimate += Logic.batchItemEstimateBytes(
                    info.sizeBytes, info.durationMs, info.width,
                    info.height, info.fps, true,
                    Logic.PLATFORMS[0].limitBytes(), "Balanced",
                    a.prefs.h265(), a.prefs.audioKbps(),
                    a.prefs.mute());
            }
        }
        LinearLayout selectionCard = Ui.card(a, a.palette);
        selectionCard.setPadding(Ui.dp(a, 14), Ui.dp(a, 12),
            Ui.dp(a, 14), Ui.dp(a, 12));
        selectionCard.addView(Ui.text(a, selected.isEmpty()
            ? "Nothing selected yet"
            : selected.size() + " selected · "
                + Logic.formatBytes(selectedTotal) + " total",
            14.5f, a.palette.text, true));
        if (!selected.isEmpty()) {
            selectionCard.addView(Ui.text(a,
                "Estimated output about "
                    + Logic.formatBytes(selectedEstimate)
                    + " with the first Batch setting. You can "
                    + "change the setting in Batch.",
                12, a.palette.muted, false));
        }
        selectionCard.addView(Ui.spacer(a, 10));
        LinearLayout selectionActions = Ui.row(a);
        TextView compressSelected = selected.isEmpty()
            ? Ui.primaryButtonDisabled(a, a.palette,
                "Compress selected")
            : Ui.primaryButton(a,
                "Compress " + selected.size() + " selected",
                v -> batch(a, new ArrayList<>(selected)));
        compressSelected.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, Logic.DIALOG_BUTTON_HEIGHT_DP), 1f));
        selectionActions.addView(compressSelected);
        selectionActions.addView(Ui.hSpacer(a, 12));
        boolean everyShownSelected = !shown.isEmpty();
        for (Store.VideoInfo info : shown) {
            if (!state.selected.contains(info.uri.toString())) {
                everyShownSelected = false;
                break;
            }
        }
        final boolean allShownSelected = everyShownSelected;
        TextView selectAll = Ui.tonalButton(a, a.palette,
            allShownSelected ? "Clear" : "Select shown",
            v -> {
                boolean allShown = allShownSelected;
                if (allShown) {
                    state.selected.clear();
                } else {
                    for (Store.VideoInfo info : shown) {
                        state.selected.add(info.uri.toString());
                    }
                }
                rebuild.run();
            });
        selectAll.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, Logic.DIALOG_BUTTON_HEIGHT_DP), 1f));
        selectionActions.addView(selectAll);
        selectionCard.addView(selectionActions);
        col.addView(selectionCard);
        col.addView(Ui.spacer(a, 14));

        if (shown.isEmpty()) {
            col.addView(Ui.text(a,
                "No videos in this size group.",
                13, a.palette.muted, false));
            return;
        }
        int renderCount = Math.min(shown.size(), state.shownLimit);
        for (int rowIndex = 0; rowIndex < renderCount; rowIndex++) {
            Store.VideoInfo info = shown.get(rowIndex);
            boolean checked = state.selected.contains(
                info.uri.toString());
            LinearLayout card = Ui.card(a, a.palette);
            card.setPadding(Ui.dp(a, 10), Ui.dp(a, 10),
                Ui.dp(a, 10), Ui.dp(a, 10));
            LinearLayout row = Ui.row(a);
            row.addView(checkBox(a, checked, "Select " + info.name,
                () -> {
                    if (checked) {
                        state.selected.remove(info.uri.toString());
                    } else {
                        state.selected.add(info.uri.toString());
                    }
                    rebuild.run();
                }));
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
                    + Logic.formatDuration(info.durationMs)
                    + " · " + Logic.scanTier(info.sizeBytes),
                11.5f, a.palette.muted, false));
            row.addView(infoCol);
            // One clean colour: a gradient size is half blue half
            // pink and hard to read at a glance.
            TextView sizeText = Ui.text(a,
                Logic.formatBytes(info.sizeBytes), 15,
                a.palette.text, true);
            sizeText.setSingleLine(true);
            row.addView(sizeText);
            card.addView(row);
            Ui.ripple(card, a.palette, 22);
            card.setContentDescription("Compress " + info.name);
            card.setOnClickListener(v -> {
                a.hapticTick(v);
                setup(a, info, "Platform");
            });
            col.addView(card);
            col.addView(Ui.spacer(a, 10));
        }
        if (shown.size() > renderCount) {
            TextView more = Ui.tonalButton(a, a.palette,
                "Show more (" + (shown.size() - renderCount)
                    + " more)", v -> {
                    state.shownLimit += Logic.SCAN_PAGE_SIZE;
                    rebuild.run();
                });
            LinearLayout moreRow = Ui.row(a);
            moreRow.setGravity(Gravity.CENTER);
            moreRow.addView(more);
            col.addView(moreRow);
            col.addView(Ui.spacer(a, 12));
        }
    }

    // ------------------------------------------------------------ Batch

    static final class BatchState {
        Logic.Platform platform = Logic.PLATFORMS[0];
        boolean usePlatform = true;
        String quality = "Balanced";
        String[] states;
        boolean started = false;
        boolean finishedAll = false;
        int settled = 0;
        int totalToRun = 0;
        boolean[] counted;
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
        long estEach = 0;
        for (Store.VideoInfo info : infos) {
            totalBytes += info.sizeBytes;
            estEach += Logic.batchItemEstimateBytes(info.sizeBytes,
                info.durationMs, info.width, info.height, info.fps,
                state.usePlatform,
                state.usePlatform ? state.platform.limitBytes() : 0,
                state.quality, a.prefs.h265(), a.prefs.audioKbps(),
                a.prefs.mute());
        }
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
            "Compressed outputs are written fresh, metadata not copied. Originals stay.",
            12, a.palette.muted, false);
        batchNote.setGravity(Gravity.CENTER);
        batchSummary.addView(batchNote);
        col.addView(batchSummary);
        col.addView(Ui.spacer(a, 16));
        col.addView(Ui.sectionLabel(a, a.palette, "Same setting for all"));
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
            long itemEstimate = Logic.batchItemEstimateBytes(
                info.sizeBytes, info.durationMs, info.width,
                info.height, info.fps, state.usePlatform,
                state.usePlatform ? state.platform.limitBytes() : 0,
                state.quality, a.prefs.h265(), a.prefs.audioKbps(),
                a.prefs.mute());
            infoCol.addView(Ui.text(a,
                Logic.formatBytes(info.sizeBytes) + " \u2192 ~"
                    + Logic.formatBytes(itemEstimate) + " \u00b7 "
                    + state.states[i],
                11.5f, a.palette.muted, false));
            row.addView(infoCol);
            if ("PASS".equals(state.states[i])) {
                row.addView(Ui.passBadge(a, a.palette, true));
            }
            card.addView(row);
            if (!state.started && !a.jobRunning
                    && infos.size() > 1) {
                final int idx = i;
                card.addView(Ui.spacer(a, 10));
                LinearLayout controls = Ui.row(a);
                TextView up = Ui.tonalButton(a, a.palette, "Move up",
                    v -> {
                        List<String> stateList = new ArrayList<>(
                            java.util.Arrays.asList(state.states));
                        Logic.moveInList(infos, idx, -1);
                        Logic.moveInList(stateList, idx, -1);
                        state.states = stateList.toArray(
                            new String[0]);
                        rebuild.run();
                    });
                up.setEnabled(idx > 0);
                controls.addView(up);
                TextView down = Ui.tonalButton(a, a.palette,
                    "Move down", v -> {
                        List<String> stateList = new ArrayList<>(
                            java.util.Arrays.asList(state.states));
                        Logic.moveInList(infos, idx, 1);
                        Logic.moveInList(stateList, idx, 1);
                        state.states = stateList.toArray(
                            new String[0]);
                        rebuild.run();
                    });
                down.setEnabled(idx < infos.size() - 1);
                controls.addView(down);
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
                controls.addView(remove);
                equalizeChildren(a, controls);
                card.addView(controls);
            }
            col.addView(card);
            col.addView(Ui.spacer(a, 9));
        }
        col.addView(Ui.spacer(a, 8));

        boolean hasFailed = false;
        for (String itemState : state.states) {
            if ("Failed".equals(itemState)) hasFailed = true;
        }
        Runnable addMore = () -> a.pickVideos(uris -> {
            int added = 0;
            List<String> stateList = new ArrayList<>(
                java.util.Arrays.asList(state.states));
            for (Uri uri : uris) {
                Store.VideoInfo info = Store.videoInfo(a, uri);
                if (info != null && info.durationMs > 0) {
                    infos.add(info);
                    stateList.add("Waiting");
                    added++;
                }
            }
            if (added > 0) {
                state.states = stateList.toArray(new String[0]);
                state.finishedAll = false;
                state.started = false;
                a.toast(added + " videos added to Batch.");
            } else {
                a.toast("No readable videos selected.");
            }
            rebuild.run();
        });
        Runnable retryFailed = () -> {
            for (int i = 0; i < state.states.length; i++) {
                if ("Failed".equals(state.states[i])
                        || "Cancelled".equals(state.states[i])) {
                    state.states[i] = "Waiting";
                }
            }
            state.started = true;
            state.finishedAll = false;
            runBatch(a, infos, state, rebuild);
            rebuild.run();
        };

        if (state.started && !state.finishedAll) {
            if (a.jobRunning) {
                col.addView(jobCard(a, rebuild));
                col.addView(Ui.spacer(a, 12));
            }
            col.addView(Ui.text(a,
                "Batch jobs are in the queue. See Activity for "
                    + "positions and time left.",
                12.5f, a.palette.muted, false));
            col.addView(Ui.spacer(a, 12));
            col.addView(Ui.tonalButtonFull(a, a.palette,
                "Cancel all jobs", v -> {
                    a.cancelAllJobs();
                    rebuild.run();
                }));
            if (hasFailed && !a.jobRunning) {
                col.addView(Ui.spacer(a, 12));
                col.addView(Ui.primaryButton(a, "Retry failed",
                    v -> retryFailed.run()));
            }
        } else if (!state.finishedAll) {
            int waitingCount = 0;
            for (String itemState : state.states) {
                if (Logic.batchItemNeedsRun(itemState)) waitingCount++;
            }
            col.addView(Ui.primaryButton(a,
                "Compress " + waitingCount + " videos", v -> {
                    a.haptic(v);
                    state.started = true;
                    runBatch(a, infos, state, rebuild);
                    rebuild.run();
                }));
            col.addView(Ui.spacer(a, 12));
            col.addView(Ui.tonalButtonFull(a, a.palette,
                "Add more videos", v -> addMore.run()));
            if (hasFailed) {
                col.addView(Ui.spacer(a, 12));
                col.addView(Ui.tonalButtonFull(a, a.palette,
                    "Retry failed only", v -> retryFailed.run()));
            }
        } else {
            LinearLayout card = Ui.card(a, a.palette);
            card.addView(Ui.text(a, "Batch finished", 16,
                a.palette.text, true));
            card.addView(Ui.text(a,
                "Results are in Files and your gallery folder.",
                12.5f, a.palette.muted, false));
            if (hasFailed) {
                card.addView(Ui.spacer(a, 12));
                card.addView(Ui.primaryButton(a, "Retry failed",
                    v -> retryFailed.run()));
            }
            card.addView(Ui.spacer(a, 12));
            card.addView(Ui.tonalButtonFull(a, a.palette,
                "Add more videos", v -> addMore.run()));
            card.addView(Ui.spacer(a, 12));
            card.addView(Ui.tonalButtonFull(a, a.palette,
                "Back to Home", v -> a.showMain("Home")));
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

    /**
     * Every batch item joins the job queue up front, in order, so
     * Activity shows real positions and Cancel all works. A failed
     * item never stops the rest, and Retry from Activity reuses
     * the same callback so this screen stays truthful.
     */
    static void runBatch(MainActivity a, List<Store.VideoInfo> infos,
                         BatchState state, Runnable rebuild) {
        state.counted = new boolean[infos.size()];
        state.settled = 0;
        state.totalToRun = 0;
        for (String itemState : state.states) {
            if (Logic.batchItemNeedsRun(itemState)) {
                state.totalToRun++;
            }
        }
        if (state.totalToRun == 0) {
            state.finishedAll = true;
            return;
        }
        for (int i = 0; i < infos.size(); i++) {
            if (!Logic.batchItemNeedsRun(state.states[i])) continue;
            final int index = i;
            Store.VideoInfo info = infos.get(i);
            state.states[index] = "Queued";
            int audioBps = a.prefs.audioKbps() * 1000;
            Long limit = state.usePlatform
                ? state.platform.limitBytes() : null;
            int batchSide = Logic.shortSide(info.width, info.height);
            int effH = Logic.effectiveHeight(
                Logic.qualityHeightCap(state.quality),
                batchSide > 0 ? batchSide : 1080);
            Logic.TargetPlan batchPlan = limit != null
                ? Logic.planEncode(limit, info.durationMs, audioBps,
                    a.prefs.mute(), info.width, info.height, effH,
                    info.fps > 0 ? info.fps : 30, a.prefs.h265())
                : null;
            if (batchPlan != null) {
                effH = Logic.shortSide(batchPlan.outWidth,
                    batchPlan.outHeight);
            }
            int bitrate = batchPlan != null
                ? batchPlan.videoBitrate
                : Logic.suggestedBitrate(effH, 30, a.prefs.h265(),
                    state.quality);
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
            int[] batchSize = Logic.encodeSize(info.width, info.height,
                effH);
            spec.targetWidth = spec.capShortSide > 0 ? batchSize[0] : 0;
            spec.targetHeight = spec.capShortSide > 0 ? batchSize[1] : 0;
            spec.volumePercent = a.prefs.volumePercent();
            spec.mute = a.prefs.mute() || batchAudioBps == 0;
            spec.frameRate = a.prefs.fps();
            spec.platformName = state.usePlatform
                ? state.platform.name : null;
            a.executeJob(spec, info, "Batch", outName, limit, false,
                new MainActivity.JobCallback() {
                    @Override public void onDone(
                            MainActivity.ResultData data) {
                        state.states[index] =
                            Boolean.TRUE.equals(data.pass) ? "PASS"
                            : Boolean.FALSE.equals(data.pass)
                                ? "Over limit"
                                : "Done \u00b7 "
                                    + Logic.formatBytes(data.outputBytes);
                        if (!state.counted[index]) {
                            state.counted[index] = true;
                            state.settled++;
                        }
                        if (state.settled >= state.totalToRun) {
                            state.finishedAll = true;
                        }
                        rebuild.run();
                    }
                    @Override public void onError(String msg) {
                        state.states[index] = msg != null
                                && msg.startsWith("Cancelled")
                            ? "Cancelled" : "Failed";
                        if (!state.counted[index]) {
                            state.counted[index] = true;
                            state.settled++;
                        }
                        if (state.settled >= state.totalToRun) {
                            state.finishedAll = true;
                        }
                        rebuild.run();
                    }
                });
        }
    }

    /**
     * Real before/after wipe: two same-timestamp frames, the after
     * frame clipped at a draggable divider. No alpha blend.
     */
    static final class WipeView extends View {
        private final MainActivity activity;
        private android.graphics.Bitmap before;
        private android.graphics.Bitmap after;
        private String beforeLabel = "Before";
        private String afterLabel = "After";
        private float fraction = 0.5f;
        private final android.graphics.Paint paint =
            new android.graphics.Paint();
        private final android.graphics.Paint labelPaint =
            new android.graphics.Paint();
        private final android.graphics.Paint chipPaint =
            new android.graphics.Paint();

        WipeView(MainActivity a) {
            super(a);
            this.activity = a;
            setBackground(Ui.solid(a, 0xFF05050F, 16));
            setClipToOutline(true);
            paint.setAntiAlias(true);
            paint.setFilterBitmap(true);
            labelPaint.setColor(Color.WHITE);
            labelPaint.setTextSize(Ui.dp(a, 11.5f));
            labelPaint.setTypeface(
                android.graphics.Typeface.DEFAULT_BOLD);
            labelPaint.setAntiAlias(true);
            chipPaint.setColor(0xCC0B0B22);
            chipPaint.setAntiAlias(true);
            setContentDescription(
                "Before after wipe, drag to compare");
        }

        void setFrames(android.graphics.Bitmap before,
                       android.graphics.Bitmap after) {
            this.before = before;
            this.after = after;
            invalidate();
        }

        void setLabels(String beforeLabel, String afterLabel) {
            this.beforeLabel = beforeLabel;
            this.afterLabel = afterLabel;
            invalidate();
        }

        private void drawCover(android.graphics.Canvas canvas,
                               android.graphics.Bitmap bmp) {
            if (bmp == null) return;
            float scale = Math.max(getWidth() / (float) bmp.getWidth(),
                getHeight() / (float) bmp.getHeight());
            float w = bmp.getWidth() * scale;
            float h = bmp.getHeight() * scale;
            float left = (getWidth() - w) / 2f;
            float top = (getHeight() - h) / 2f;
            canvas.drawBitmap(bmp, null,
                new android.graphics.RectF(left, top, left + w,
                    top + h), paint);
        }

        private void drawLabel(android.graphics.Canvas canvas,
                               String label, boolean leftSide) {
            float pad = Ui.dp(activity, 8);
            float maxTw = getWidth() / 2f - Ui.dp(activity, 16);
            String text = label;
            while (text.length() > 4
                    && labelPaint.measureText(text) + pad * 2 > maxTw) {
                text = text.substring(0, text.length() - 2);
            }
            if (!text.equals(label)) text = text + "\u2026";
            label = text;
            float tw = labelPaint.measureText(label) + pad * 2;
            float x = leftSide ? Ui.dp(activity, 10)
                : getWidth() - tw - Ui.dp(activity, 10);
            float y = Ui.dp(activity, 10);
            canvas.drawRoundRect(x, y, x + tw,
                y + Ui.dp(activity, 24), Ui.dp(activity, 12),
                Ui.dp(activity, 12), chipPaint);
            canvas.drawText(label, x + pad,
                y + Ui.dp(activity, 16), labelPaint);
        }

        @Override protected void onDraw(android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            if (getWidth() <= 0) return;
            drawCover(canvas, before);
            float dividerX = fraction * getWidth();
            canvas.save();
            canvas.clipRect(dividerX, 0, getWidth(), getHeight());
            drawCover(canvas, after);
            canvas.restore();
            // Divider line and handle.
            android.graphics.Paint line = new android.graphics.Paint();
            line.setColor(Color.WHITE);
            line.setStrokeWidth(Ui.dp(activity, 2.5f));
            line.setAntiAlias(true);
            canvas.drawLine(dividerX, 0, dividerX, getHeight(), line);
            float cy = getHeight() / 2f;
            float r = Ui.dp(activity, 19);
            android.graphics.Paint handlePaint =
                new android.graphics.Paint();
            handlePaint.setAntiAlias(true);
            handlePaint.setShader(new android.graphics.LinearGradient(
                dividerX - r, cy - r, dividerX + r, cy + r,
                new int[]{Ui.BLUE, Ui.VIOLET, Ui.PINK}, null,
                android.graphics.Shader.TileMode.CLAMP));
            canvas.drawCircle(dividerX, cy, r, handlePaint);
            android.graphics.Paint arrow =
                new android.graphics.Paint();
            arrow.setColor(Color.WHITE);
            arrow.setStrokeWidth(Ui.dp(activity, 2.5f));
            arrow.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            arrow.setAntiAlias(true);
            float ah = Ui.dp(activity, 6);
            canvas.drawLine(dividerX - Ui.dp(activity, 4), cy - ah,
                dividerX - Ui.dp(activity, 10), cy, arrow);
            canvas.drawLine(dividerX - Ui.dp(activity, 10), cy,
                dividerX - Ui.dp(activity, 4), cy + ah, arrow);
            canvas.drawLine(dividerX + Ui.dp(activity, 4), cy - ah,
                dividerX + Ui.dp(activity, 10), cy, arrow);
            canvas.drawLine(dividerX + Ui.dp(activity, 10), cy,
                dividerX + Ui.dp(activity, 4), cy + ah, arrow);
            drawLabel(canvas, beforeLabel, true);
            drawLabel(canvas, afterLabel, false);
        }

        @Override public boolean onTouchEvent(
                android.view.MotionEvent e) {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                case android.view.MotionEvent.ACTION_MOVE:
                    fraction = Logic.wipeFraction(e.getX(), getWidth());
                    invalidate();
                    if (getParent() != null) {
                        getParent()
                            .requestDisallowInterceptTouchEvent(true);
                    }
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    if (getParent() != null) {
                        getParent()
                            .requestDisallowInterceptTouchEvent(false);
                    }
                    return true;
                default:
                    return super.onTouchEvent(e);
            }
        }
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
            Logic.sendReadyLine(data.platformName, data.limitBytes,
                data.outputBytes, data.pass)
                + (sendPct > 0 ? " " + sendPct + "% smaller." : "")
                + " Original untouched.",
            12.5f, a.palette.muted, false));
        if (data.specLine != null && !data.specLine.isEmpty()) {
            sendCard.addView(Ui.spacer(a, 6));
            sendCard.addView(Ui.text(a, data.specLine, 12,
                a.palette.text, true));
        }
        col.addView(sendCard);

        if (data.inputUri != null && data.outputUri != null
                && !data.audio && !data.gif) {
            col.addView(Ui.spacer(a, 14));
            LinearLayout cmpCard = Ui.card(a, a.palette);
            cmpCard.addView(Ui.text(a, "Before / after wipe", 14.5f,
                a.palette.text, true));
            cmpCard.addView(Ui.spacer(a, 10));
            WipeView wipe = new WipeView(a);
            wipe.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 190)));
            wipe.setLabels(
                Logic.wipeLabel("Before", data.inputBytes, 0, 0),
                Logic.wipeLabel("After", data.outputBytes, 0, 0));
            cmpCard.addView(wipe);
            cmpCard.addView(Ui.spacer(a, 8));
            TextView cmpLabel = Ui.text(a,
                "Drag the divider. Both frames are the same moment.",
                12, a.palette.muted, false);
            cmpCard.addView(cmpLabel);
            col.addView(cmpCard);
            // Same-timestamp frames from both files, loaded off the
            // main thread. Labels gain real resolution once read.
            a.thumbExecutor.execute(() -> {
                Store.VideoInfo inInfo =
                    Store.videoInfo(a, data.inputUri);
                Store.VideoInfo outInfo =
                    Store.videoInfo(a, data.outputUri);
                long atMs = Logic.wipeFrameMs(
                    inInfo != null ? inInfo.durationMs : 0,
                    outInfo != null ? outInfo.durationMs : 0);
                android.graphics.Bitmap beforeBmp =
                    Store.frameAt(a, data.inputUri, atMs, 720);
                android.graphics.Bitmap afterBmp =
                    Store.frameAt(a, data.outputUri, atMs, 720);
                a.main.post(() -> {
                    wipe.setFrames(beforeBmp, afterBmp);
                    wipe.setLabels(
                        Logic.wipeLabel("Before", data.inputBytes,
                            inInfo != null ? inInfo.width : 0,
                            inInfo != null ? inInfo.height : 0),
                        Logic.wipeLabel("After", data.outputBytes,
                            outInfo != null ? outInfo.width : 0,
                            outInfo != null ? outInfo.height : 0));
                    cmpLabel.setText(
                        "Drag the divider. Same frame at "
                            + Logic.playerTime(atMs)
                            + " in both files.");
                });
            });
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
        android.media.MediaPlayer origPlayer, compPlayer;
        boolean playing = false;
        int soundMode = Logic.COMPARE_SOUND_ORIGINAL;
        String origChip = "Reading file...";
        String compChip = "Reading file...";
        Runnable syncTicker;
    }

    static void compare(MainActivity a, Uri original, Uri compressed) {
        CompareState state = new CompareState();
        state.original = original;
        state.compressed = compressed;
        renderCompare(a, state);
    }

    static void applyCompareSound(CompareState state) {
        try {
            if (state.origPlayer != null) {
                state.origPlayer.setVolume(
                    Logic.compareSideMuted(state.soundMode, true)
                        ? 0f : 1f,
                    Logic.compareSideMuted(state.soundMode, true)
                        ? 0f : 1f);
            }
        } catch (Exception ignored) {}
        try {
            if (state.compPlayer != null) {
                state.compPlayer.setVolume(
                    Logic.compareSideMuted(state.soundMode, false)
                        ? 0f : 1f,
                    Logic.compareSideMuted(state.soundMode, false)
                        ? 0f : 1f);
            }
        } catch (Exception ignored) {}
    }

    static void renderCompare(MainActivity a, CompareState state) {
        LinearLayout page = Ui.column(a);
        page.addView(a.backHeader("Compare", () -> a.showMain("Compress")));
        LinearLayout col = padded(a, Ui.column(a));
        Runnable rebuild = () -> { a.markRefresh(); renderCompare(a, state); };

        col.addView(Ui.sectionLabel(a, a.palette, "Original"));
        col.addView(compareSlot(a, state, true,
            () -> a.pickVideo(uri -> {
                state.original = uri;
                state.playing = false;
                state.origChip = "Reading file...";
                rebuild.run();
            })));
        col.addView(Ui.spacer(a, 8));
        col.addView(compareChipView(a, state.origChip));
        col.addView(Ui.spacer(a, 16));
        col.addView(Ui.sectionLabel(a, a.palette, "Compressed"));
        col.addView(compareSlot(a, state, false,
            () -> a.pickVideo(uri -> {
                state.compressed = uri;
                state.playing = false;
                state.compChip = "Reading file...";
                rebuild.run();
            })));
        col.addView(Ui.spacer(a, 8));
        col.addView(compareChipView(a, state.compChip));
        col.addView(Ui.spacer(a, 18));

        // Real size, resolution and length chips from both files.
        if (state.original != null
                && "Reading file...".equals(state.origChip)) {
            Uri uri = state.original;
            a.thumbExecutor.execute(() -> {
                Store.VideoInfo info = Store.videoInfo(a, uri);
                if (info != null) {
                    state.origChip = Logic.compareChip(info.sizeBytes,
                        info.width, info.height, info.durationMs);
                    a.main.post(rebuild);
                }
            });
        }
        if (state.compressed != null
                && "Reading file...".equals(state.compChip)) {
            Uri uri = state.compressed;
            a.thumbExecutor.execute(() -> {
                Store.VideoInfo info = Store.videoInfo(a, uri);
                if (info != null) {
                    state.compChip = Logic.compareChip(info.sizeBytes,
                        info.width, info.height, info.durationMs);
                    a.main.post(rebuild);
                }
            });
        }

        if (state.original != null && state.compressed != null) {
            // Shared seek: one bar moves both videos together.
            col.addView(Ui.sectionLabel(a, a.palette, "Shared seek"));
            SeekBar sharedSeek = new SeekBar(a);
            Ui.styleSeekBar(sharedSeek);
            sharedSeek.setMax(1000);
            sharedSeek.setContentDescription("Shared seek");
            sharedSeek.setLayoutParams(Ui.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, Ui.TOUCH_MIN)));
            sharedSeek.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override public void onProgressChanged(
                            SeekBar seekBar, int progress,
                            boolean fromUser) {
                        if (!fromUser) return;
                        float fraction = progress / 1000f;
                        if (state.origView != null) {
                            state.origView.seekTo(Logic.sharedSeekMs(
                                fraction,
                                state.origView.getDuration()));
                        }
                        if (state.compView != null) {
                            state.compView.seekTo(Logic.sharedSeekMs(
                                fraction,
                                state.compView.getDuration()));
                        }
                    }
                    @Override public void onStartTrackingTouch(
                            SeekBar seekBar) {}
                    @Override public void onStopTrackingTouch(
                            SeekBar seekBar) {}
                });
            col.addView(sharedSeek);
            // Sound: one side at a time, compressed muted by default.
            col.addView(Ui.sectionLabel(a, a.palette, "Sound"));
            LinearLayout soundRow = Ui.row(a);
            String[] soundLabels = {"Original", "Compressed", "Mute"};
            for (int mode = 0; mode < soundLabels.length; mode++) {
                final int m = mode;
                soundRow.addView(Ui.chip(a, a.palette, soundLabels[mode],
                    state.soundMode == mode, v -> {
                        state.soundMode = m;
                        applyCompareSound(state);
                        rebuild.run();
                    }));
            }
            col.addView(flowOf(a, soundRow));
            col.addView(Ui.spacer(a, 14));

            LinearLayout actions = Ui.row(a);
            final TextView[] playBtnRef = new TextView[1];
            TextView playBtn = Ui.primaryButton(a,
                state.playing ? "Pause both" : "Play both in sync", v -> {
                    if (state.playing) {
                        if (state.origView != null) state.origView.pause();
                        if (state.compView != null) state.compView.pause();
                        state.playing = false;
                    } else {
                        applyCompareSound(state);
                        if (state.origView != null) state.origView.start();
                        if (state.compView != null) state.compView.start();
                        state.playing = true;
                    }
                    if (playBtnRef[0] != null) {
                        playBtnRef[0].setText(state.playing
                            ? "Pause both" : "Play both in sync");
                    }
                });
            playBtnRef[0] = playBtn;
            actions.addView(playBtn);
            actions.addView(Ui.hSpacer(a, 12));
            actions.addView(Ui.tonalButton(a, a.palette, "Swap", v -> {
                Uri tmp = state.original;
                state.original = state.compressed;
                state.compressed = tmp;
                String chipTmp = state.origChip;
                state.origChip = state.compChip;
                state.compChip = chipTmp;
                state.playing = false;
                rebuild.run();
            }));
            actions.addView(Ui.hSpacer(a, 12));
            actions.addView(Ui.tonalButton(a, a.palette, "Restart", v -> {
                applyCompareSound(state);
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
                "Drift is corrected automatically so both stay in "
                    + "sync. Only one side plays sound at a time.",
                12, a.palette.muted, false));

            // Drift correction ticker: original is the master clock,
            // the compressed side is seeked back when it wanders.
            if (state.syncTicker != null) {
                a.main.removeCallbacks(state.syncTicker);
            }
            state.syncTicker = new Runnable() {
                @Override public void run() {
                    if (!"Compare".equals(a.currentRoute)) return;
                    if (state.playing && state.origView != null
                            && state.compView != null
                            && state.origView.isPlaying()) {
                        int seek = Logic.compareDriftSeek(
                            state.origView.getCurrentPosition(),
                            state.compView.getCurrentPosition());
                        if (seek >= 0) state.compView.seekTo(seek);
                        int dur = state.origView.getDuration();
                        if (dur > 0) {
                            sharedSeek.setProgress(
                                state.origView.getCurrentPosition()
                                    * 1000 / dur);
                        }
                    }
                    a.main.postDelayed(this, 500);
                }
            };
            a.main.postDelayed(state.syncTicker, 500);
        } else {
            col.addView(Ui.text(a,
                "Pick both videos, then play them together to check quality.",
                12.5f, a.palette.muted, false));
        }

        page.addView(a.scroll(col));
        a.setBackRoute("Compare", () -> a.showMain("Compress"));
        a.setScreen(page);
    }

    static View compareChipView(MainActivity a, String chip) {
        TextView view = Ui.text(a, chip, 12, a.palette.text, true);
        view.setBackground(Ui.glass(a, a.palette, 999));
        view.setPadding(Ui.dp(a, 12), Ui.dp(a, 7),
            Ui.dp(a, 12), Ui.dp(a, 7));
        LinearLayout row = Ui.row(a);
        row.addView(view);
        return row;
    }

    static View compareSlot(MainActivity a, CompareState state,
                            boolean originalSide, Runnable onPick) {
        Uri uri = originalSide ? state.original : state.compressed;
        String pickLabel = originalSide ? "Pick original"
            : "Pick compressed";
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
            video.setOnPreparedListener(mp -> {
                mp.setLooping(true);
                if (originalSide) state.origPlayer = mp;
                else state.compPlayer = mp;
                applyCompareSound(state);
            });
            if (originalSide) state.origView = video;
            else state.compView = video;
            box.addView(video, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            TextView change = Ui.tonalButton(a, a.palette, "Change",
                v -> onPick.run());
            FrameLayout.LayoutParams changeLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(a, Ui.TOUCH_MIN));
            changeLp.gravity = Gravity.BOTTOM | Gravity.END;
            changeLp.setMargins(0, 0, Ui.dp(a, 10), Ui.dp(a, 10));
            box.addView(change, changeLp);
        }
        return box;
    }
}
