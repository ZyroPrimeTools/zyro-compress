package com.zyro.compress;
/** v1.7.2: light theme surface contrast, dark untouched. */
public final class Ui172Test {
    static int passed = 0;
    static void check(boolean c, String n){ if(!c) throw new AssertionError("FAIL: "+n); passed++; }
    public static void main(String[] a) throws Exception {
        String ui = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("app/src/main/java/com/zyro/compress/Ui.java")), java.nio.charset.StandardCharsets.UTF_8);
        check(ui.contains("0xFFFFFFFF, 0x5C14142E"), "light card opaque white strong border");
        check(ui.contains("0xFFF4F6FC, 0xFFE9EDF8"), "neutral light background");
        check(ui.contains("0x592F7BFF"), "light icon tile saturated");
        check(ui.contains("0xFF173FA8"), "hero gradient deep");
        check(ui.contains("0x20FFFFFF, 0x55FFFFFF"), "dark glass contrast tokens");
        System.out.println("Ui172Test: " + passed + " passed");
    }
}
