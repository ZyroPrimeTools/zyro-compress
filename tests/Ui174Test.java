package com.zyro.compress;

/** v1.7.4: balanced light/dark surfaces and responsive bottom navigation. */
public final class Ui174Test {
    static int passed = 0;
    static void check(boolean c, String n) {
        if (!c) throw new AssertionError("FAIL: " + n);
        passed++;
    }
    static String read(String p) throws Exception {
        return new String(java.nio.file.Files.readAllBytes(
            java.nio.file.Paths.get(p)), java.nio.charset.StandardCharsets.UTF_8);
    }
    public static void main(String[] args) throws Exception {
        String ui = read("app/src/main/java/com/zyro/compress/Ui.java");
        check(ui.contains("0xFFF4F6FC, 0xFFE9EDF8"), "light background is neutral cool white");
        check(ui.contains("0xFFFFFFFF, 0x3D465B78"), "light cards stay white with restrained border");
        check(ui.contains("0xFF11182A, 0xFF090F1D"), "dark surfaces retain deep navy");
        check(ui.contains("0x20FFFFFF, 0x55FFFFFF"), "dark glass has visible border");
        check(ui.contains("float a = 0.035f + 0.025f * darkMix"), "ambient glows are restrained");
        String main = read("app/src/main/java/com/zyro/compress/MainActivity.java");
        String screens = read("app/src/main/java/com/zyro/compress/Screens.java");
        check(main.contains("item.setPadding(Ui.dp(this, 6), Ui.dp(this, 8)"), "tab items fit equal width");
        check(main.contains("label.setSingleLine(true)"), "tab labels cannot wrap");
        check(main.contains("setAutoSizeTextTypeUniformWithConfiguration(9, 11, 1"), "tab labels adapt to width and font scale");
        check(main.contains("decor.post(() ->") && main.contains("setSystemBarsAppearance(\n                        dark ? 0 : appearanceMask, appearanceMask)"), "modern system bar icons follow theme after decor attachment");
        check(main.contains("setNavigationBarContrastEnforced(false)"), "system navigation scrim does not override theme");
        check(main.contains("0x6A2F7BFF"), "light selected tab has balanced gradient");
        check(main.contains("0xFFF7F9FE"), "tab bar surface matches light palette");
        check(ui.contains("d.setColor(p.chip);"), "tonal controls share palette chip token");
        check(ui.contains("setOutlineSpotShadowColor(p.dark ? 0xFF000000 : 0xFF52627A)"), "light card shadow is neutral");
        check(screens.contains("a.palette.cardBorder"), "checkbox outline follows theme border");
        System.out.println("Ui174Test: " + passed + " passed");
    }
}
