package com.zyro.compress;

import android.app.Dialog;
import android.net.Uri;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Step 26 Presets screen + the shared preset bar every setup
 * screen shows. Presets are grouped by tool, each card carries
 * a plain settings summary, Built-in / Default are words (never
 * ticks), and Duplicate / Set as default / Edit / Delete live
 * in one overflow menu. Export writes one versioned JSON file
 * through the system save picker; import previews conflicts
 * first and never silently overwrites. Scroll and expanded
 * groups survive edit/delete and Back.
 */
final class PresetsScreen {
    private PresetsScreen() {}

    static final class State {
        int scrollY;
        final Set<String> expanded = new HashSet<>();
        boolean expandedInit;
        String note;
    }

    private static State retained;

    static State state() {
        if (retained == null) retained = new State();
        return retained;
    }

    // -------------------------------------------------- screen

    static View view(MainActivity a) {
        State state = state();
        PresetStore.Data data = a.prefs.presetStore();
        if (!state.expandedInit) {
            state.expandedInit = true;
            state.expanded.add("compressVideo");
            state.expanded.add("platform");
            state.expanded.add("custom");
            for (PresetStore.Preset p : data.presets) {
                if (!p.builtin || data.isDefault(p)) {
                    state.expanded.add(p.toolId);
                }
            }
        }
        LinearLayout page = Ui.column(a);
        page.addView(Screens.plainBackHeader(a, "Presets",
            () -> a.goBack()));
        LinearLayout col = Screens.padded(a, Ui.column(a));
        ScrollView scroll = a.scroll(col);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        scroll.setOnScrollChangeListener(
            (v, x, y, ox, oy) -> state.scrollY = y);

        col.addView(Ui.text(a,
            "Saved settings for each tool. A preset fills the "
                + "tool screen; the Default preset is applied "
                + "when a tool opens fresh. Export keeps a copy "
                + "in a file you choose.",
            12.5f, a.palette.muted, false));
        col.addView(Ui.spacer(a, 14));

        LinearLayout actions = Ui.row(a);
        TextView export = Ui.tonalButton(a, a.palette,
            "Export", v -> exportPresets(a));
        export.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
        TextView importBtn = Ui.tonalButton(a, a.palette,
            "Import", v -> importPresets(a));
        importBtn.setLayoutParams(new LinearLayout.LayoutParams(
            0, Ui.dp(a, Ui.TOUCH_MIN), 1f));
        actions.addView(export);
        actions.addView(Ui.hSpacer(a, 10));
        actions.addView(importBtn);
        col.addView(actions);
        col.addView(Ui.spacer(a, 10));

        int missing = 0;
        for (PresetStore.Preset b : PresetStore.builtins()) {
            if (data.byId(b.id) == null) missing++;
        }
        if (missing > 0) {
            col.addView(Ui.tonalButtonFull(a, a.palette,
                "Restore built-ins (" + missing + " missing)",
                v -> {
                    PresetStore.Data fresh =
                        a.prefs.presetStore();
                    int added =
                        PresetStore.restoreBuiltins(fresh);
                    a.prefs.savePresetStore(fresh);
                    state.note = added == 0
                        ? "All built-in presets are already here."
                        : added + " built-in preset"
                            + (added == 1 ? "" : "s")
                            + " restored. Your presets were "
                            + "not changed.";
                    refresh(a);
                }));
            col.addView(Ui.spacer(a, 10));
        }

        if (state.note != null) {
            LinearLayout note = Ui.card(a, a.palette);
            note.setPadding(Ui.dp(a, 16), Ui.dp(a, 13),
                Ui.dp(a, 16), Ui.dp(a, 13));
            note.addView(Ui.text(a, state.note, 12.5f,
                a.palette.text, false));
            col.addView(note);
            col.addView(Ui.spacer(a, 12));
        }

        if (data.presets.isEmpty()) {
            LinearLayout empty = Ui.card(a, a.palette);
            empty.setPadding(Ui.dp(a, 18), Ui.dp(a, 18),
                Ui.dp(a, 18), Ui.dp(a, 18));
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.addView(Ui.icon(a, "presets", 34,
                Ui.accentText(a.palette)));
            empty.addView(Ui.spacer(a, 10));
            empty.addView(Ui.text(a, "No presets yet", 16,
                a.palette.text, true));
            empty.addView(Ui.spacer(a, 6));
            empty.addView(Ui.text(a,
                "Every preset was deleted. Restore the "
                    + "built-ins, import a file, or save current "
                    + "settings from any tool screen.",
                12.5f, a.palette.muted, false));
            empty.addView(Ui.spacer(a, 14));
            empty.addView(Ui.primaryButton(a,
                "Restore built-ins", v -> {
                    PresetStore.Data fresh =
                        a.prefs.presetStore();
                    int added =
                        PresetStore.restoreBuiltins(fresh);
                    a.prefs.savePresetStore(fresh);
                    state.note = added
                        + " built-in presets restored.";
                    refresh(a);
                }));
            col.addView(empty);
            col.addView(Ui.spacer(a, 16));
        }

        for (String toolId : PresetStore.TOOL_IDS) {
            List<PresetStore.Preset> list = data.forTool(toolId);
            ToolRegistry.ToolDef def = ToolRegistry.byId(toolId);
            String toolName = def == null ? toolId : def.name;
            boolean open = state.expanded.contains(toolId);

            LinearLayout head = Ui.row(a);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
            TextView title = Ui.text(a,
                toolName + "  ·  " + list.size(), 15,
                Ui.accentText(a.palette), true);
            title.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            title.setAccessibilityHeading(true);
            head.addView(title);
            TextView add = Ui.text(a, "Add", 13,
                Ui.accentText(a.palette), true);
            add.setGravity(Gravity.CENTER);
            add.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
            add.setMinimumWidth(Ui.dp(a, Ui.TOUCH_MIN));
            add.setPadding(Ui.dp(a, 10), 0, Ui.dp(a, 10), 0);
            Ui.pressable(add);
            add.setContentDescription(
                "Add preset for " + toolName);
            add.setOnClickListener(v -> editSheet(a, toolId,
                null, null));
            head.addView(add);
            TextView chevron = Ui.text(a, open ? "Hide" : "Show",
                13, a.palette.muted, true);
            chevron.setGravity(Gravity.CENTER);
            chevron.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
            chevron.setMinimumWidth(Ui.dp(a, Ui.TOUCH_MIN));
            chevron.setPadding(Ui.dp(a, 10), 0, Ui.dp(a, 6), 0);
            Ui.pressable(chevron);
            chevron.setContentDescription((open ? "Hide " : "Show ")
                + toolName + " presets");
            chevron.setOnClickListener(v -> {
                if (open) state.expanded.remove(toolId);
                else state.expanded.add(toolId);
                refresh(a);
            });
            head.addView(chevron);
            col.addView(head);

            if (!open) {
                col.addView(Ui.spacer(a, 6));
                continue;
            }
            if (list.isEmpty()) {
                col.addView(Ui.text(a,
                    "No presets for " + toolName
                        + ". Tap Add, or save current settings "
                        + "from the tool screen.",
                    12.5f, a.palette.muted, false));
                col.addView(Ui.spacer(a, 12));
                continue;
            }
            for (PresetStore.Preset p : list) {
                col.addView(presetCard(a, data, p));
                col.addView(Ui.spacer(a, 10));
            }
            col.addView(Ui.spacer(a, 10));
        }

        page.addView(scroll);
        if (state.scrollY > 0) {
            scroll.post(() -> scroll.scrollTo(0, state.scrollY));
        }
        return page;
    }

    private static void refresh(MainActivity a) {
        a.markRefresh();
        a.refreshScreen(Screens.wrapMain(a, "Settings", view(a)));
    }

    private static View presetCard(MainActivity a,
            PresetStore.Data data, PresetStore.Preset p) {
        LinearLayout card = Ui.card(a, a.palette);
        card.setPadding(Ui.dp(a, 16), Ui.dp(a, 13),
            Ui.dp(a, 8), Ui.dp(a, 13));
        LinearLayout row = Ui.row(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout textCol = Ui.column(a);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView name = Ui.text(a, p.name, 15,
            a.palette.text, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        textCol.addView(name);
        TextView summary = Ui.text(a, p.summary(), 12.5f,
            a.palette.muted, false);
        summary.setMaxLines(2);
        summary.setEllipsize(
            android.text.TextUtils.TruncateAt.END);
        textCol.addView(summary);
        LinearLayout pills = Ui.row(a);
        pills.setPadding(0, Ui.dp(a, 6), 0, 0);
        if (p.builtin) pills.addView(pill(a, "Built-in", false));
        if (data.isDefault(p)) {
            if (p.builtin) pills.addView(Ui.hSpacer(a, 8));
            pills.addView(pill(a, "Default", true));
        }
        if (p.builtin || data.isDefault(p)) {
            textCol.addView(pills);
        }
        row.addView(textCol);
        View overflow = Ui.iconAction(a, a.palette, "more",
            "Preset actions for " + p.name,
            Ui.iconColorFor("more"),
            v -> presetMenu(a, v, p));
        row.addView(overflow);
        card.addView(row);
        card.setContentDescription(p.name + ", " + p.summary()
            + (p.builtin ? ", built-in" : "")
            + (data.isDefault(p) ? ", default" : ""));
        Ui.pressable(card);
        card.setOnClickListener(v -> editSheet(a, p.toolId, p,
            null));
        return card;
    }

    private static TextView pill(MainActivity a, String label,
            boolean filled) {
        TextView pill = Ui.text(a, label, 11,
            filled ? android.graphics.Color.WHITE
                : Ui.accentText(a.palette), true);
        pill.setGravity(Gravity.CENTER);
        pill.setBackground(filled
            ? Ui.solid(a, 0xFF1A63D9, 999)
            : Ui.tintSurface(a, a.palette,
                Ui.SELECTION_BLUE, 999));
        pill.setPadding(Ui.dp(a, 10), Ui.dp(a, 4),
            Ui.dp(a, 10), Ui.dp(a, 4));
        return pill;
    }

    private static void presetMenu(MainActivity a, View anchor,
            PresetStore.Preset p) {
        PresetStore.Data data = a.prefs.presetStore();
        boolean isDefault = data.isDefault(p);
        LinearLayout body = Ui.column(a);
        Dialog[] holder = new Dialog[1];
        body.addView(menuRow(a, "Edit", () -> {
            if (holder[0] != null) holder[0].dismiss();
            editSheet(a, p.toolId, p, null);
        }));
        body.addView(menuRow(a, "Duplicate", () -> {
            if (holder[0] != null) holder[0].dismiss();
            PresetStore.Data fresh = a.prefs.presetStore();
            PresetStore.Preset copy =
                PresetStore.duplicate(fresh, p.id);
            if (copy == null) {
                a.toast("Could not duplicate. "
                    + "Too many presets.");
                return;
            }
            a.prefs.savePresetStore(fresh);
            state().note = "Duplicated as \"" + copy.name + "\".";
            refresh(a);
        }));
        body.addView(menuRow(a,
            isDefault ? "Clear default" : "Set as default",
            () -> {
                if (holder[0] != null) holder[0].dismiss();
                PresetStore.Data fresh = a.prefs.presetStore();
                if (isDefault) {
                    PresetStore.clearDefault(fresh, p.toolId);
                    state().note = "\"" + p.name
                        + "\" is no longer the default.";
                } else {
                    PresetStore.setDefault(fresh, p.id);
                    state().note = "\"" + p.name
                        + "\" will apply when the tool opens "
                        + "fresh.";
                }
                a.prefs.savePresetStore(fresh);
                refresh(a);
            }));
        if (p.builtin) {
            body.addView(menuRow(a, "Reset built-in", () -> {
                if (holder[0] != null) holder[0].dismiss();
                PresetStore.Data fresh = a.prefs.presetStore();
                if (PresetStore.resetBuiltin(fresh, p.id)) {
                    a.prefs.savePresetStore(fresh);
                    state().note = "\"" + p.name
                        + "\" is back to its factory settings.";
                }
                refresh(a);
            }));
        }
        body.addView(menuRow(a, "Delete", () -> {
            if (holder[0] != null) holder[0].dismiss();
            Screens.confirmDialog(a, "Delete preset?",
                "\"" + p.name + "\" will be removed."
                    + (isDefault
                        ? " It is the default, so the tool "
                            + "will open with its normal "
                            + "settings." : ""),
                "Delete preset", () -> {
                    PresetStore.Data fresh =
                        a.prefs.presetStore();
                    boolean clearedDefault =
                        PresetStore.delete(fresh, p.id);
                    a.prefs.savePresetStore(fresh);
                    state().note = "\"" + p.name + "\" deleted."
                        + (clearedDefault
                            ? " Default cleared." : "");
                    refresh(a);
                });
        }));
        holder[0] = Screens.menuCardDialog(a, p.name, body,
            anchor);
    }

    private static View menuRow(MainActivity a, String label,
            Runnable click) {
        TextView row = Ui.text(a, label, 14.5f,
            a.palette.text, false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        row.setPadding(Ui.dp(a, 12), 0, Ui.dp(a, 12), 0);
        row.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, Ui.TOUCH_MIN)));
        Ui.ripple(row, a.palette, 14);
        Ui.pressable(row);
        row.setOnClickListener(v -> click.run());
        return row;
    }

    // -------------------------------------------------- edit sheet

    /**
     * Add/edit sheet. existing null = add (seedValues may carry
     * current tool settings). Validation is inline: the sheet
     * stays open, the error shows under the field, nothing is
     * silently clamped.
     */
    static void editSheet(MainActivity a, String toolId,
            PresetStore.Preset existing,
            Map<String, String> seedValues) {
        ToolRegistry.ToolDef def = ToolRegistry.byId(toolId);
        String toolName = def == null ? toolId : def.name;
        Map<String, String> start = new LinkedHashMap<>();
        if (existing != null) {
            start.putAll(existing.values);
        } else if (seedValues != null) {
            start.putAll(seedValues);
        } else {
            for (PresetStore.Preset b : PresetStore.builtins()) {
                if (b.toolId.equals(toolId)) {
                    start.putAll(b.values);
                    break;
                }
            }
        }
        LinearLayout form = Ui.column(a);
        TextView summary = Ui.text(a, "", 12.5f,
            Ui.accentText(a.palette), true);
        form.addView(summary);
        form.addView(Ui.spacer(a, 10));

        form.addView(Ui.text(a, "Name", 12.5f,
            a.palette.muted, true));
        form.addView(Ui.spacer(a, 4));
        EditText name = Screens.smallInput(a,
            existing != null ? existing.name : "", "Preset name");
        name.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, Ui.TOUCH_MIN)));
        form.addView(name);
        TextView nameError = errorText(a);
        form.addView(nameError);
        form.addView(Ui.spacer(a, 6));

        Map<String, EditText> inputs = new HashMap<>();
        Map<String, TextView> errors = new HashMap<>();
        Map<String, boolean[]> bools = new HashMap<>();
        Map<String, String[]> texts = new HashMap<>();

        Runnable updateSummary = () -> {
            PresetStore.Preset preview = new PresetStore.Preset();
            preview.toolId = toolId;
            preview.values.putAll(collect(toolId, inputs, bools,
                texts));
            summary.setText(toolName + " · "
                + preview.summary());
        };

        for (PresetStore.Field f : PresetStore.schema(toolId)) {
            form.addView(Ui.text(a, f.label, 12.5f,
                a.palette.muted, true));
            form.addView(Ui.spacer(a, 4));
            String current = start.get(f.key);
            if (f.type == PresetStore.T_BOOL) {
                boolean[] value = {
                    "true".equals(current) || "1".equals(current)};
                bools.put(f.key, value);
                LinearLayout row = Ui.row(a);
                TextView[] chips = new TextView[2];
                String[] labels = {"Off", "On"};
                for (int i = 0; i < 2; i++) {
                    final boolean on = i == 1;
                    chips[i] = Ui.chip(a, a.palette, labels[i],
                        value[0] == on, v -> {
                            value[0] = on;
                            Ui.paintChip(a, a.palette, chips[0],
                                !on);
                            Ui.paintChip(a, a.palette, chips[1],
                                on);
                            updateSummary.run();
                        });
                    row.addView(chips[i]);
                }
                form.addView(row);
            } else if (f.type == PresetStore.T_TEXT
                    && f.options.length > 0) {
                String[] value = {current == null
                    ? f.options[0] : current};
                texts.put(f.key, value);
                LinearLayout row = Ui.row(a);
                List<TextView> chips = new ArrayList<>();
                for (String option : f.options) {
                    TextView chip = Ui.chip(a, a.palette, option,
                        option.equals(value[0]), v -> {
                            value[0] = option;
                            for (int i = 0; i < chips.size(); i++) {
                                Ui.paintChip(a, a.palette,
                                    chips.get(i),
                                    f.options[i].equals(option));
                            }
                            updateSummary.run();
                        });
                    chips.add(chip);
                    row.addView(chip);
                }
                form.addView(Screens.flowOf(a, row));
            } else {
                EditText input = Screens.smallInput(a,
                    current == null ? "" : current, f.label);
                if (f.type == PresetStore.T_INT
                        || f.type == PresetStore.T_DOUBLE) {
                    input.setInputType(InputType.TYPE_CLASS_NUMBER
                        | InputType.TYPE_NUMBER_FLAG_DECIMAL
                        | (f.min < 0
                            ? InputType.TYPE_NUMBER_FLAG_SIGNED
                            : 0));
                }
                input.setLayoutParams(
                    new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Ui.dp(a, Ui.TOUCH_MIN)));
                input.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(
                            CharSequence s, int st, int c,
                            int after) {}
                    @Override public void onTextChanged(
                            CharSequence s, int st, int b,
                            int c) {
                        updateSummary.run();
                    }
                    @Override public void afterTextChanged(
                            Editable s) {}
                });
                inputs.put(f.key, input);
                form.addView(input);
            }
            form.addView(Ui.text(a, f.helper, 11.5f,
                a.palette.muted, false));
            TextView error = errorText(a);
            errors.put(f.key, error);
            form.addView(error);
            form.addView(Ui.spacer(a, 8));
        }
        updateSummary.run();

        Screens.sheetDialogValidated(a,
            existing != null ? "Edit preset"
                : "Add " + toolName + " preset",
            form, "Save preset", () -> {
                PresetStore.Data data = a.prefs.presetStore();
                String nameText = name.getText().toString();
                String err = PresetStore.nameError(data, toolId,
                    nameText,
                    existing == null ? null : existing.id);
                nameError.setText(err == null ? "" : err);
                nameError.setVisibility(err == null
                    ? View.GONE : View.VISIBLE);
                Map<String, String> values = collect(toolId,
                    inputs, bools, texts);
                Map<String, String> clean = new LinkedHashMap<>();
                String valueErr = PresetStore.validateValues(
                    toolId, values, clean);
                // Inline: point at the first bad field.
                for (TextView e : errors.values()) {
                    e.setText("");
                    e.setVisibility(View.GONE);
                }
                if (valueErr != null) {
                    for (PresetStore.Field f
                            : PresetStore.schema(toolId)) {
                        Map<String, String> one =
                            new LinkedHashMap<>();
                        if (values.containsKey(f.key)) {
                            one.put(f.key, values.get(f.key));
                        }
                        Map<String, String> sink =
                            new LinkedHashMap<>();
                        String oneErr =
                            PresetStore.validateValues(toolId,
                                one, sink);
                        if (oneErr != null) {
                            TextView e = errors.get(f.key);
                            if (e != null) {
                                e.setText(oneErr);
                                e.setVisibility(View.VISIBLE);
                            }
                            break;
                        }
                    }
                }
                if (err != null || valueErr != null) {
                    if (err == null && valueErr != null) {
                        a.toast(valueErr);
                    }
                    return false;
                }
                String saveErr;
                if (existing != null) {
                    saveErr = PresetStore.edit(data, existing.id,
                        nameText, values);
                } else {
                    saveErr = PresetStore.add(data, toolId,
                        nameText, values, null);
                }
                if (saveErr != null) {
                    a.toast(saveErr);
                    return false;
                }
                a.prefs.savePresetStore(data);
                state().expanded.add(toolId);
                state().note = "Preset \""
                    + PresetStore.cleanName(nameText)
                    + "\" saved for " + toolName + ".";
                a.toast("Preset saved.");
                refresh(a);
                return true;
            });
    }

    private static TextView errorText(MainActivity a) {
        TextView error = Ui.text(a, "", 12,
            a.palette.dark ? 0xFFFF8A80 : Ui.ERROR, true);
        error.setVisibility(View.GONE);
        error.setPadding(0, Ui.dp(a, 4), 0, 0);
        return error;
    }

    private static Map<String, String> collect(String toolId,
            Map<String, EditText> inputs,
            Map<String, boolean[]> bools,
            Map<String, String[]> texts) {
        Map<String, String> values = new LinkedHashMap<>();
        for (PresetStore.Field f : PresetStore.schema(toolId)) {
            if (inputs.containsKey(f.key)) {
                values.put(f.key, inputs.get(f.key)
                    .getText().toString().trim());
            } else if (bools.containsKey(f.key)) {
                values.put(f.key,
                    String.valueOf(bools.get(f.key)[0]));
            } else if (texts.containsKey(f.key)) {
                values.put(f.key, texts.get(f.key)[0]);
            }
        }
        return values;
    }

    // -------------------------------------------------- export/import

    private static void exportPresets(MainActivity a) {
        String json = PresetStore.exportJson(
            a.prefs.presetStore());
        a.createPresetDocument("zyro-presets.json", uri -> {
            if (uri == null) return; // cancelled, no-op
            a.thumbExecutor.execute(() -> {
                boolean ok = false;
                try (OutputStream out = a.getContentResolver()
                        .openOutputStream(uri, "wt")) {
                    if (out != null) {
                        out.write(json.getBytes(
                            StandardCharsets.UTF_8));
                        ok = true;
                    }
                } catch (Exception ignored) {}
                final boolean done = ok;
                a.main.post(() -> {
                    state().note = done
                        ? "Presets exported to the file "
                            + "you chose."
                        : "Export failed. Nothing was changed.";
                    refresh(a);
                });
            });
        });
    }

    private static void importPresets(MainActivity a) {
        a.openPresetDocument(uri -> {
            if (uri == null) return; // cancelled, no-op
            a.thumbExecutor.execute(() -> {
                String text = null;
                try (InputStream in = a.getContentResolver()
                        .openInputStream(uri)) {
                    if (in != null) {
                        byte[] buffer = new byte[
                            PresetStore.MAX_IMPORT_BYTES + 1];
                        int total = 0;
                        int read;
                        while ((read = in.read(buffer, total,
                                buffer.length - total)) > 0) {
                            total += read;
                            if (total >= buffer.length) break;
                        }
                        text = new String(buffer, 0, total,
                            StandardCharsets.UTF_8);
                    }
                } catch (Exception ignored) {}
                final String content = text;
                a.main.post(() -> {
                    if (content == null) {
                        state().note = "Could not read that "
                            + "file. Nothing was changed.";
                        refresh(a);
                        return;
                    }
                    PresetStore.ImportResult result =
                        PresetStore.parseImport(content);
                    if (result.error != null) {
                        state().note = result.error
                            + " Nothing was changed.";
                        refresh(a);
                        return;
                    }
                    importPreview(a, result);
                });
            });
        });
    }

    private static void importPreview(MainActivity a,
            PresetStore.ImportResult result) {
        if (result.data.presets.isEmpty()) {
            state().note = "That file has no usable presets. "
                + "Nothing was changed.";
            refresh(a);
            return;
        }
        PresetStore.Data current = a.prefs.presetStore();
        int conflicts = PresetStore.importConflicts(current,
            result.data);
        LinearLayout body = Ui.column(a);
        body.addView(Ui.text(a,
            result.data.presets.size() + " presets found."
                + (conflicts > 0
                    ? " " + conflicts + " already exist with "
                        + "the same tool and name."
                    : " No name conflicts.")
                + (result.skippedUnknownTool > 0
                    ? " " + result.skippedUnknownTool
                        + " for unknown tools will be skipped."
                    : "")
                + (result.skippedInvalid > 0
                    ? " " + result.skippedInvalid
                        + " invalid entries will be skipped."
                    : ""),
            13.5f, a.palette.text, false));
        body.addView(Ui.spacer(a, 14));
        Dialog[] holder = new Dialog[1];
        String[][] choices = {
            {"Skip duplicates",
                String.valueOf(PresetStore.IMPORT_SKIP)},
            {"Replace existing",
                String.valueOf(PresetStore.IMPORT_REPLACE)},
            {"Add as copies",
                String.valueOf(PresetStore.IMPORT_COPIES)},
        };
        for (String[] choice : choices) {
            final int mode = Integer.parseInt(choice[1]);
            TextView button = Ui.tonalButtonFull(a, a.palette,
                choice[0], v -> {
                    if (holder[0] != null) holder[0].dismiss();
                    PresetStore.Data data =
                        a.prefs.presetStore();
                    PresetStore.MergeResult merged =
                        PresetStore.mergeImport(data,
                            result.data, mode);
                    a.prefs.savePresetStore(data);
                    state().note = "Import done: "
                        + merged.added + " added, "
                        + merged.replaced + " replaced, "
                        + merged.skipped + " skipped.";
                    refresh(a);
                });
            body.addView(button);
            body.addView(Ui.spacer(a, 10));
        }
        holder[0] = Screens.sheetDialog(a, "Import presets",
            body, "Cancel", null);
    }

    // -------------------------------------------------- preset bar

    interface Supplier {
        Map<String, String> get();
    }

    interface Applier {
        void apply(PresetStore.Preset preset);
    }

    /** Apply the tool default on a fresh setup open. */
    static boolean applyDefault(MainActivity a, String toolId,
            Applier applier) {
        PresetStore.Preset def =
            a.prefs.presetStore().defaultFor(toolId);
        if (def == null) return false;
        applier.apply(def);
        return true;
    }

    /**
     * The preset row every setup screen shows: chips for the
     * tool presets (tap fills the controls in place), Save
     * current as preset, and Edit opening the Presets screen.
     */
    static View bar(MainActivity a, String toolId,
            Supplier supplier, Applier applier,
            Runnable rebuild) {
        PresetStore.Data data = a.prefs.presetStore();
        List<PresetStore.Preset> list = data.forTool(toolId);
        Map<String, String> current = supplier.get();
        LinearLayout block = Ui.column(a);
        LinearLayout head = Ui.row(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = Ui.text(a, "Preset", 14.5f,
            a.palette.text, true);
        label.setLayoutParams(new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(label);
        TextView edit = Ui.text(a, "Edit", 13,
            Ui.accentText(a.palette), true);
        edit.setGravity(Gravity.CENTER);
        edit.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN));
        edit.setMinimumWidth(Ui.dp(a, Ui.TOUCH_MIN));
        edit.setPadding(Ui.dp(a, 10), 0, Ui.dp(a, 10), 0);
        Ui.pressable(edit);
        edit.setContentDescription("Edit presets");
        edit.setOnClickListener(v ->
            Screens.openPresets(a, rebuild));
        head.addView(edit);
        block.addView(head);

        LinearLayout row = Ui.row(a);
        boolean anySelected = false;
        for (PresetStore.Preset p : list) {
            boolean selected = matches(p, current);
            if (selected) anySelected = true;
            String chipLabel = p.name
                + (data.isDefault(p) ? " · Default" : "");
            TextView chip = Ui.chip(a, a.palette, chipLabel,
                selected, v -> {
                    applier.apply(p);
                    // Only claim applied when the controls now
                    // really match (a locked batch refuses).
                    if (matches(p, supplier.get())) {
                        a.toast("Preset applied: " + p.name);
                    }
                    rebuild.run();
                });
            chip.setContentDescription(p.name + " preset, "
                + p.summary()
                + (data.isDefault(p) ? ", default" : "")
                + (selected ? ", selected" : ""));
            row.addView(chip);
        }
        if (!list.isEmpty() && !anySelected) {
            TextView custom = Ui.chip(a, a.palette, "Custom",
                true, v -> {});
            // A label, not a dead button.
            custom.setOnClickListener(null);
            custom.setClickable(false);
            custom.setContentDescription(
                "Custom settings, no preset selected");
            row.addView(custom);
        }
        TextView save = Ui.chip(a, a.palette,
            "Save current as preset", false, v -> {
                Map<String, String> values = supplier.get();
                saveCurrentSheet(a, toolId, values, rebuild);
            });
        row.addView(save);
        block.addView(Screens.flowOf(a, row));
        return block;
    }

    static boolean matches(PresetStore.Preset p,
            Map<String, String> current) {
        if (current == null) return false;
        for (Map.Entry<String, String> e : p.values.entrySet()) {
            String now = current.get(e.getKey());
            if (now == null) return false;
            // Numeric equality, so 1.50 matches 1.5.
            try {
                double a = Double.parseDouble(now);
                double b = Double.parseDouble(e.getValue());
                if (Math.abs(a - b) > 0.0001) return false;
            } catch (Exception ex) {
                if (!now.equalsIgnoreCase(e.getValue())) {
                    return false;
                }
            }
        }
        return true;
    }

    private static void saveCurrentSheet(MainActivity a,
            String toolId, Map<String, String> values,
            Runnable rebuild) {
        ToolRegistry.ToolDef def = ToolRegistry.byId(toolId);
        String toolName = def == null ? toolId : def.name;
        PresetStore.Data data = a.prefs.presetStore();
        String suggested = PresetStore.copyName(data, toolId,
            toolName + " preset");
        // copyName adds " copy"; for a fresh save prefer the
        // plain name when free.
        if (PresetStore.nameError(data, toolId,
                toolName + " preset", null) == null) {
            suggested = toolName + " preset";
        }
        LinearLayout form = Ui.column(a);
        PresetStore.Preset preview = new PresetStore.Preset();
        preview.toolId = toolId;
        Map<String, String> clean = new LinkedHashMap<>();
        String valueErr = PresetStore.validateValues(toolId,
            values, clean);
        preview.values.putAll(clean);
        form.addView(Ui.text(a, preview.summary(), 12.5f,
            Ui.accentText(a.palette), true));
        form.addView(Ui.spacer(a, 10));
        form.addView(Ui.text(a, "Name", 12.5f,
            a.palette.muted, true));
        form.addView(Ui.spacer(a, 4));
        EditText name = Screens.smallInput(a, suggested,
            "Preset name");
        name.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Ui.dp(a, Ui.TOUCH_MIN)));
        form.addView(name);
        TextView error = errorText(a);
        if (valueErr != null) {
            error.setText(valueErr);
            error.setVisibility(View.VISIBLE);
        }
        form.addView(error);
        Screens.sheetDialogValidated(a,
            "Save current as preset", form, "Save preset",
            () -> {
                if (valueErr != null) return false;
                PresetStore.Data fresh = a.prefs.presetStore();
                String err = PresetStore.add(fresh, toolId,
                    name.getText().toString(), values, null);
                if (err != null) {
                    error.setText(err);
                    error.setVisibility(View.VISIBLE);
                    return false;
                }
                a.prefs.savePresetStore(fresh);
                a.toast("Preset saved.");
                rebuild.run();
                return true;
            });
    }
}
