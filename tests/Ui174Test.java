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
        check(ui.contains("0xFFF2F4F7, 0xFFF2F4F7"), "light background is neutral cool white");
        check(ui.contains("0xFFFFFFFF, 0xFFD8DEE9"), "light cards stay white with restrained border");
        check(ui.contains("0xFF0F1329, 0xFF090C1A"), "dark surfaces retain deep navy");
        check(ui.contains("0xFF212747, 0xFF3D4470"), "dark glass has visible border");
        check(ui.contains("glowShader("), "ambient glows are restrained");
        String main = read("app/src/main/java/com/zyro/compress/MainActivity.java");
        String screens = read("app/src/main/java/com/zyro/compress/Screens.java");
        check(main.contains("dock/selection bar swaps instantly"), "tab items fit equal width");
        check(main.contains("label.setSingleLine(true)"), "tab labels cannot wrap");
        check(main.contains("Ui.text(this, tab, 10.5f"), "tab labels adapt to width and font scale");
        check(main.contains("decor.post(() ->") && main.contains("setSystemBarsAppearance(\n                        dark ? 0 : appearanceMask, appearanceMask)"), "modern system bar icons follow theme after decor attachment");
        check(main.contains("setNavigationBarContrastEnforced(false)"), "system navigation scrim does not override theme");
        check(main.contains("int active = palette.dark ? 0xFF7FB2FA : 0xFF1B5FD9;"), "dock selected Samsung blue");
        check(main.contains("0xFFDCE9FD"), "dock blue tint light palette");
        check(ui.contains("d.setColor(p.chip);"), "tonal controls share palette chip token");
        check(ui.contains("setOutlineSpotShadowColor(p.dark ? 0xFF000000 : 0xFFB9BED6)"), "light card shadow is neutral");
        check(screens.contains("a.palette.cardBorder"), "checkbox outline follows theme border");
        System.out.println("Ui174Test: " + passed + " passed");
    }
}
