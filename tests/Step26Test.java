package com.zyro.compress;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;

/** Step 26 Presets: PresetStore migration, validation,
 *  export/import round trip, operations and wiring. */
public final class Step26Test {
    static int passed = 0;
    static void check(boolean c, String n) {
        if (!c) throw new AssertionError("FAIL: " + n);
        passed++;
    }
    static String read(String p) throws Exception {
        return new String(Files.readAllBytes(Paths.get(p)),
            "UTF-8");
    }
    static Map<String, String> vals(String... kv) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            m.put(kv[i], kv[i + 1]);
        }
        return m;
    }
    static PresetStore.Preset find(PresetStore.Data d,
            String tool, String name) {
        for (PresetStore.Preset p : d.forTool(tool)) {
            if (p.name.equals(name)) return p;
        }
        return null;
    }

    public static void main(String[] args) throws Exception {
        // ---- schema / built-ins
        check(PresetStore.TOOL_IDS.length == 23, "23 preset tools");
        for (String tool : PresetStore.TOOL_IDS) {
            check(PresetStore.isPresetTool(tool), "tool " + tool);
            check(!PresetStore.schema(tool).isEmpty(),
                "schema " + tool);
            check(!PresetStore.migrate(null, null)
                .forTool(tool).isEmpty(), "builtins " + tool);
        }
        check(!PresetStore.isPresetTool("smartScan"), "no scan");
        check(!PresetStore.isPresetTool("resetTone"), "no tone");
        check(!PresetStore.isPresetTool("presets"), "no self");
        check(!PresetStore.isPresetTool("activity"), "no activity");
        for (PresetStore.Preset b : PresetStore.builtins()) {
            Map<String, String> out = new LinkedHashMap<>();
            check(PresetStore.validateValues(b.toolId, b.values,
                out) == null, "builtin valid " + b.id);
            check(out.equals(b.values),
                "builtin normalised " + b.id);
            check(!b.summary().isEmpty(), "summary " + b.id);
        }

        // ---- migration: absent keys seed factory defaults
        PresetStore.Data fresh = PresetStore.migrate(null, null);
        check(find(fresh, "platform", "High") != null, "seed High");
        check(find(fresh, "platform", "Medium") != null,
            "seed Medium");
        check(find(fresh, "custom", "GitHub") != null,
            "seed GitHub");
        check(find(fresh, "custom", "GitHub")
            .getDouble("targetMb", 0) == 10, "seed 10MB");

        // ---- migration: user legacy lists preserved exactly
        String legacyQ = "High|720|24|55|128\n"
            + "My | Pipe|1080|30|40|192\n"
            + "corrupt line\n"
            + "\n"
            + "Medium|1080|30|40|192";
        String legacyT = "GitHub|12.5\n"
            + "My Size|33.25\n"
            + "bad|notanumber\n"
            + "Zero|0";
        PresetStore.Data mig = PresetStore.migrate(legacyQ, legacyT);
        check(mig.forTool("platform").size() == 3,
            "migrated quality count");
        PresetStore.Preset high = find(mig, "platform", "High");
        check(high != null && high.builtin, "edited builtin id");
        check(high.getInt("height", 0) == 720
            && high.getInt("fps", 0) == 24
            && high.getInt("sizePercent", 0) == 55
            && high.getInt("audioKbps", 0) == 128,
            "edited values kept");
        check(find(mig, "platform", "My Pipe") != null,
            "pipe name recovered");
        check(find(mig, "platform", "Low") == null,
            "deleted legacy stays deleted");
        check(mig.forTool("custom").size() == 2,
            "migrated target count");
        check(find(mig, "custom", "GitHub")
            .getDouble("targetMb", 0) == 12.5, "edited target");
        check(find(mig, "custom", "My Size")
            .getDouble("targetMb", 0) == 33.25, "user target");
        check(find(mig, "custom", "Discord") == null,
            "deleted target stays deleted");

        // ---- migration: written empty stays empty
        PresetStore.Data empty = PresetStore.migrate("", "");
        check(empty.forTool("platform").isEmpty(),
            "empty quality stays empty");
        check(empty.forTool("custom").isEmpty(),
            "empty target stays empty");
        check(!empty.forTool("gif").isEmpty(),
            "other builtins still seeded");

        // ---- migration: duplicate legacy names made unique
        PresetStore.Data dup = PresetStore.migrate(
            "Same|720|30|40|128\nsame|1080|30|40|192", null);
        check(dup.forTool("platform").size() == 2, "dup kept both");
        check(!dup.forTool("platform").get(0).name
            .equalsIgnoreCase(dup.forTool("platform").get(1).name),
            "dup names unique");

        // ---- names
        PresetStore.Data d = PresetStore.migrate(null, null);
        check(PresetStore.nameError(d, "gif", "", null) != null,
            "empty name");
        check(PresetStore.nameError(d, "gif", "   ", null) != null,
            "blank name");
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < 41; i++) longName.append('x');
        check(PresetStore.nameError(d, "gif",
            longName.toString(), null) != null, "long name");
        check(PresetStore.nameError(d, "gif", "Small", null)
            != null, "duplicate same tool");
        check(PresetStore.nameError(d, "gif", " small ", null)
            != null, "duplicate case/space");
        check(PresetStore.nameError(d, "image", "Small", null)
            == null, "same name other tool ok");
        check(PresetStore.copyName(d, "gif", "Small")
            .equals("Small copy"), "copy name");
        check(PresetStore.cleanName("  A |  B \n C ")
            .equals("A B C"), "clean name");
        check(PresetStore.cleanName("اردو preset")
            .contains("اردو"), "unicode name");

        // ---- value validation: no silent clamp
        Map<String, String> out = new LinkedHashMap<>();
        check(PresetStore.validateValues("gif",
            vals("fps", "9999"), out) != null, "fps over max");
        check(PresetStore.validateValues("gif",
            vals("fps", "abc"), out) != null, "fps not number");
        check(PresetStore.validateValues("gif",
            vals("fps", "12.5"), out) != null, "fps decimal");
        check(PresetStore.validateValues("gif",
            vals("fps", "-1"), out) != null, "fps negative");
        check(PresetStore.validateValues("videoSpeed",
            vals("speed", "100"), out) != null, "speed over max");
        check(PresetStore.validateValues("videoSpeed",
            vals("speed", "NaN"), out) != null, "speed NaN");
        check(PresetStore.validateValues("custom",
            vals("targetMb", "0"), out) != null, "target zero");
        check(PresetStore.validateValues("compressVideo",
            vals("quality", "Ultra"), out) != null,
            "bad option");
        check(PresetStore.validateValues("compressVideo",
            vals("mute", "maybe"), out) != null, "bad bool");
        check(PresetStore.validateValues("gif",
            vals(), out) != null, "no settings");
        out.clear();
        check(PresetStore.validateValues("gif",
            vals("fps", "12", "unknownKey", "x"), out) == null,
            "unknown key dropped ok");
        check(!out.containsKey("unknownKey"), "unknown not stored");
        check("12".equals(out.get("fps")), "fps stored");

        // ---- operations
        PresetStore.Preset[] created = new PresetStore.Preset[1];
        check(PresetStore.add(d, "gif", "My GIF",
            vals("fps", "10", "width", "320", "colors", "64",
                "ditherMode", "1", "targetMb", "0", "loop", "0",
                "speedTenths", "10"), created) == null, "add");
        check(created[0] != null && !created[0].builtin, "added");
        check(PresetStore.add(d, "gif", "My GIF",
            vals("fps", "10"), null) != null, "add duplicate");
        String myId = created[0].id;
        check(PresetStore.edit(d, myId, "My GIF 2",
            vals("fps", "15", "width", "480", "colors", "128",
                "ditherMode", "2", "targetMb", "2", "loop", "1",
                "speedTenths", "10")) == null, "edit");
        check(d.byId(myId).name.equals("My GIF 2")
            && d.byId(myId).getInt("fps", 0) == 15, "edited");
        check(PresetStore.edit(d, myId, "Small",
            vals("fps", "15")) != null, "edit duplicate refused");
        check(d.byId(myId).name.equals("My GIF 2"),
            "failed edit unchanged");
        PresetStore.Preset copy = PresetStore.duplicate(d, myId);
        check(copy != null && copy.name.equals("My GIF 2 copy")
            && !copy.builtin, "duplicate");
        check(d.presets.indexOf(copy)
            == d.presets.indexOf(d.byId(myId)) + 1,
            "duplicate below original");
        check(PresetStore.setDefault(d, myId), "set default");
        check(d.defaultFor("gif") == d.byId(myId), "default read");
        check(PresetStore.delete(d, myId), "delete default note");
        check(d.defaultFor("gif") == null, "default cleared");
        check(d.byId(myId) == null, "deleted gone");
        check(!PresetStore.delete(d, "missing:id"), "delete missing");

        // ---- restore / reset built-ins
        PresetStore.Data r = PresetStore.migrate(null, null);
        PresetStore.Preset balanced =
            find(r, "compressVideo", "Balanced");
        String balancedId = balanced.id;
        PresetStore.edit(r, balancedId, "Balanced",
            vals("quality", "Smallest", "height", "720",
                "fps", "30", "audioKbps", "96", "h265", "false",
                "mute", "true"));
        PresetStore.Preset smallest =
            find(r, "compressVideo", "Smallest");
        PresetStore.delete(r, smallest.id);
        int restored = PresetStore.restoreBuiltins(r);
        check(restored == 1, "restore missing only");
        check(find(r, "compressVideo", "Smallest") != null,
            "restored present");
        check(r.byId(balancedId).get("quality", "")
            .equals("Smallest"), "edited builtin not overwritten");
        check(PresetStore.resetBuiltin(r, balancedId),
            "reset builtin");
        check(!r.byId(balancedId).get("quality", "")
            .equals("Smallest")
            || r.byId(balancedId).getInt("height", -1) == 0,
            "reset factory values");
        // all deleted -> restore brings built-ins back
        PresetStore.Data gone = PresetStore.migrate("", "");
        while (!gone.presets.isEmpty()) {
            PresetStore.delete(gone, gone.presets.get(0).id);
        }
        check(gone.presets.isEmpty(), "all deleted");
        check(PresetStore.restoreBuiltins(gone)
            == PresetStore.builtins().size(), "restore all");

        // ---- export / import round trip
        PresetStore.Data src = PresetStore.migrate(legacyQ, legacyT);
        PresetStore.add(src, "gif", "اردو GIF",
            vals("fps", "12", "width", "360", "colors", "128",
                "ditherMode", "1", "targetMb", "0", "loop", "0",
                "speedTenths", "10"), created);
        PresetStore.setDefault(src, created[0].id);
        PresetStore.Preset platHigh = find(src, "platform", "High");
        PresetStore.setDefault(src, platHigh.id);
        String json = PresetStore.exportJson(src);
        check(json.contains("\"kind\": \"zyro-presets\""), "kind");
        check(json.contains("\"version\": 1"), "version");
        PresetStore.ImportResult parsed =
            PresetStore.parseImport(json);
        check(parsed.error == null, "roundtrip parses");
        check(parsed.data.presets.size() == src.presets.size(),
            "roundtrip count");
        PresetStore.Preset urdu =
            find(parsed.data, "gif", "اردو GIF");
        check(urdu != null, "unicode roundtrip");
        check(urdu.getInt("fps", 0) == 12
            && urdu.getInt("width", 0) == 360, "values roundtrip");
        check(parsed.data.defaultFor("gif") != null
            && parsed.data.defaultFor("gif").name
                .equals("اردو GIF"), "user default roundtrip");
        check(parsed.data.defaultFor("platform") != null
            && parsed.data.defaultFor("platform").name
                .equals("High"), "builtin default roundtrip");
        for (PresetStore.Preset p : src.presets) {
            PresetStore.Preset q = find(parsed.data, p.toolId,
                p.name);
            check(q != null && q.values.equals(p.values),
                "roundtrip " + p.toolId + "/" + p.name);
        }

        // ---- import refusals: nothing half-applied by parse
        check(PresetStore.parseImport("").error != null, "empty");
        check(PresetStore.parseImport("not json").error != null,
            "malformed");
        check(PresetStore.parseImport(
            "{\"kind\":\"other\",\"version\":1,\"presets\":[]}")
            .error != null, "wrong kind");
        check(PresetStore.parseImport(
            "{\"kind\":\"zyro-presets\",\"version\":99,"
                + "\"presets\":[{\"tool\":\"gif\",\"name\":\"X\","
                + "\"values\":{\"fps\":\"10\"}}]}").error != null,
            "future version refused");
        StringBuilder huge = new StringBuilder();
        for (int i = 0; i < PresetStore.MAX_IMPORT_BYTES + 1; i++) {
            huge.append(' ');
        }
        check(PresetStore.parseImport(huge.toString()).error
            != null, "huge refused");
        check(PresetStore.parseImport(json + " trailing").error
            != null, "trailing refused");

        // ---- import skips unknown tool / invalid values
        String mixed = "{\"kind\":\"zyro-presets\",\"version\":1,"
            + "\"presets\":["
            + "{\"tool\":\"nope\",\"name\":\"X\","
            + "\"values\":{\"fps\":\"10\"}},"
            + "{\"tool\":\"gif\",\"name\":\"Bad\","
            + "\"values\":{\"fps\":\"9999\"}},"
            + "{\"tool\":\"gif\",\"name\":\"Good\","
            + "\"values\":{\"fps\":\"10\",\"width\":\"320\"}}]}";
        PresetStore.ImportResult mixedR =
            PresetStore.parseImport(mixed);
        check(mixedR.error == null, "mixed parses");
        check(mixedR.skippedUnknownTool == 1, "unknown skipped");
        check(mixedR.skippedInvalid == 1, "invalid skipped");
        check(mixedR.data.presets.size() == 1, "good kept");

        // ---- import conflicts: skip / replace / copies
        for (int mode = 0; mode < 3; mode++) {
            PresetStore.Data cur = PresetStore.migrate(null, null);
            PresetStore.Preset curSmall = find(cur, "gif", "Small");
            int before = cur.presets.size();
            String incoming = "{\"kind\":\"zyro-presets\","
                + "\"version\":1,\"presets\":[{\"tool\":\"gif\","
                + "\"name\":\"Small\",\"values\":{\"fps\":\"7\","
                + "\"width\":\"240\",\"colors\":\"64\","
                + "\"ditherMode\":\"0\",\"targetMb\":\"0\","
                + "\"loop\":\"0\",\"speedTenths\":\"10\"}}]}";
            PresetStore.ImportResult in =
                PresetStore.parseImport(incoming);
            check(PresetStore.importConflicts(cur, in.data) == 1,
                "conflict counted mode " + mode);
            PresetStore.MergeResult mr =
                PresetStore.mergeImport(cur, in.data, mode);
            if (mode == PresetStore.IMPORT_SKIP) {
                check(mr.skipped == 1 && mr.added == 0, "skip");
                check(cur.presets.size() == before, "skip size");
                check(curSmall.getInt("fps", 0) != 7, "skip kept");
            } else if (mode == PresetStore.IMPORT_REPLACE) {
                check(mr.replaced == 1, "replace");
                check(cur.presets.size() == before, "replace size");
                check(find(cur, "gif", "Small")
                    .getInt("fps", 0) == 7, "replaced values");
            } else {
                check(mr.added == 1, "copies added");
                check(cur.presets.size() == before + 1,
                    "copies size");
                check(find(cur, "gif", "Small copy") != null,
                    "copy name imported");
                check(curSmall.getInt("fps", 0) != 7,
                    "original kept in copies");
            }
        }
        // import never silently changes an existing default
        PresetStore.Data cur2 = PresetStore.migrate(null, null);
        PresetStore.Preset defSmall = find(cur2, "gif", "Small");
        PresetStore.setDefault(cur2, defSmall.id);
        PresetStore.Data inc2 = PresetStore.migrate(null, null);
        PresetStore.setDefault(inc2,
            find(inc2, "gif", "Sharp").id);
        PresetStore.mergeImport(cur2, inc2,
            PresetStore.IMPORT_SKIP);
        check(cur2.defaultFor("gif") == defSmall,
            "default not silently changed");

        // ---- wiring (source truth)
        String store = read(
            "app/src/main/java/com/zyro/compress/Store.java");
        String screens = read(
            "app/src/main/java/com/zyro/compress/Screens.java");
        String main = read(
            "app/src/main/java/com/zyro/compress/MainActivity.java");
        String presets = read(
            "app/src/main/java/com/zyro/compress/PresetsScreen.java");
        check(store.contains("presetStoreV1"), "versioned store");
        check(store.contains("PresetStore.migrate"), "migration");
        check(store.contains("savePresetStore"), "save store");
        check(screens.contains("PresetsScreen.view(a)"),
            "settings same screen");
        check(screens.contains("Saved settings for each tool"),
            "settings subtitle");
        check(presets.contains("Save current as preset"),
            "save current");
        check(presets.contains("Restore built-ins"), "restore ui");
        check(presets.contains("No presets yet"), "empty ui");
        check(presets.contains("Set as default"), "default ui");
        check(presets.contains("Duplicate"), "duplicate ui");
        check(main.contains("ACTION_CREATE_DOCUMENT"),
            "export picker");
        check(main.contains("openPresetDocument"), "import picker");
        String[] barFiles = {
            "Screens.java", "AudioCompressScreen.java",
            "AudioConvertScreen.java", "AudioMergeScreen.java",
            "AudioSpeedScreen.java", "BatchAudioScreen.java",
            "FadeScreen.java", "GifScreen.java",
            "ImageScreen.java", "RingtoneScreen.java",
            "VideoMergeScreen.java", "VolumeScreen.java",
            "CoverScreen.java", "CompareScreen.java"};
        for (String f : barFiles) {
            String srcText = read(
                "app/src/main/java/com/zyro/compress/" + f);
            check(srcText.contains("PresetsScreen.bar"),
                "preset bar " + f);
            check(srcText.contains("applyDefault"),
                "default apply " + f);
        }
        check(screens.contains("setupToolId(mode)"),
            "setup preset tools");
        check(screens.contains("toolPresetId(toolName)"),
            "video tool presets");
        check(screens.contains("\"batch\""), "batch presets");
        check(screens.contains("\"audioCutter\""),
            "audio cutter presets");
        check(screens.contains("openPresets(a, () -> openPremium"),
            "premium presets row real");
        check(screens.contains("{\"presets\",\"Presets\",0xFF2F7CF6"), "home tile blue");
        check(Logic.CHANGELOG_LINES[10].startsWith("v1.14.73"),
            "changelog first");
        check(Logic.CHANGELOG_LINES[10].contains("Zayed Ali"),
            "developer credit");
        check(read("app/build.gradle").contains("versionCode 163")
            && read("app/build.gradle").contains("1.14.83"),
            "held version");
        check(read("update.json").contains("\"versionCode\": 162"),
            "feed untouched");

        System.out.println("Step26Test PASS " + passed + " checks");
    }
}
