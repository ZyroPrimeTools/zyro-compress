package com.zyro.compress;
/** v1.7.2: light theme surface contrast, dark untouched. */
public final class Ui172Test {
    static int passed = 0;
    static void check(boolean c, String n){ if(!c) throw new AssertionError("FAIL: "+n); passed++; }
    public static void main(String[] a) throws Exception {
        String ui = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("app/src/main/java/com/zyro/compress/Ui.java")), java.nio.charset.StandardCharsets.UTF_8);
        check(ui.contains("0xFFFFFFFF, 0x3814142E"), "light card opaque white strong border");
        check(ui.contains("0xFFECEEF9"), "light bg deeper for card contrast");
        check(ui.contains("0x382F7BFF"), "light icon tile saturated");
        check(ui.contains("0xFF173FA8"), "hero gradient deep");
        check(ui.contains("0x14FFFFFF, 0x2BFFFFFF"), "dark palette untouched");
        System.out.println("Ui172Test: " + passed + " passed");
    }
}
