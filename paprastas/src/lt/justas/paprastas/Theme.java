package lt.justas.paprastas;

/** Colours for her screens. "dark" (default) or "light", chosen in the helper screen. */
final class Theme {
    static boolean dark = true;
    static int bgTop, bgBottom, surface, surface2, border, text, text2, chip;

    static {
        apply("dark");
    }

    private Theme() {}

    static void apply(String name) {
        dark = !"light".equals(name);
        if (dark) {
            bgTop = 0xFF1C2333;
            bgBottom = 0xFF0B0E14;
            surface = 0xFF232A38;
            surface2 = 0xFF2E3647;
            border = 0x1FFFFFFF;
            text = 0xFFFFFFFF;
            text2 = 0xFFAAB3C2;
            chip = 0x24FFFFFF;
        } else {
            bgTop = 0xFFF5F7FB;
            bgBottom = 0xFFE2E7EF;
            surface = 0xFFFFFFFF;
            surface2 = 0xFFDCE2EB;
            border = 0x1F000000;
            text = 0xFF141821;
            text2 = 0xFF5A6476;
            chip = 0x14000000;
        }
        Ui.GREY = surface2;
    }
}
