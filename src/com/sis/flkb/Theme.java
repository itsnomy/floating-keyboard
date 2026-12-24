package com.sis.flkb;

/** Palette for the floating keyboard overlay. */
public final class Theme {
    public static final int DARK = 0, LIGHT = 1, BLUE = 2, TEAL = 3, PURPLE = 4, ORANGE = 5;
    public static final int COUNT = 6;

    public final String name;
    public final int bg;
    public final int buttonBg;
    public final int buttonStroke;
    public final int buttonText;
    public final int titleText;
    public final int closeText;
    public final int ballFill;

    private Theme(String name, int bg, int buttonBg, int buttonStroke,
                  int buttonText, int titleText, int closeText, int ballFill) {
        this.name = name;
        this.bg = bg;
        this.buttonBg = buttonBg;
        this.buttonStroke = buttonStroke;
        this.buttonText = buttonText;
        this.titleText = titleText;
        this.closeText = closeText;
        this.ballFill = ballFill;
    }

    private static final Theme[] ALL = {
        // Dark: white panel, black keys with a gray edge and white gutters
        new Theme("Dark",   0xFFFFFFFF, 0xFF000000, 0xFF6B7280,
                0xFFFFFFFF, 0xFF1D4ED8, 0xFFDC2626, 0xFF2563EB),
        // Light: black panel, white keys with a gray edge and black gutters
        new Theme("Light",  0xFF000000, 0xFFFFFFFF, 0xFF6B7280,
                0xFF000000, 0xFF93C5FD, 0xFFFCA5A5, 0xFF3B82F6),
        new Theme("Blue",   0xEE0F2A5E, 0xFF2563EB, 0xFF93C5FD,
                0xFFFFFFFF, 0xFFBFDBFE, 0xFFFDE68A, 0xFF1D4ED8),
        new Theme("Teal",   0xEE0B3B3A, 0xFF0D9488, 0xFF5EEAD4,
                0xFFFFFFFF, 0xFF99F6E4, 0xFFFDE68A, 0xFF0D9488),
        new Theme("Purple", 0xEE2E1065, 0xFF7C3AED, 0xFFD8B4FE,
                0xFFFFFFFF, 0xFFE9D5FF, 0xFFFDE68A, 0xFF7C3AED),
        new Theme("Orange", 0xEE431407, 0xFFEA580C, 0xFFFDBA74,
                0xFFFFFFFF, 0xFFFED7AA, 0xFFFFFFFF, 0xFFEA580C)
    };

    public static Theme get(int id) {
        if (id < 0 || id >= COUNT) id = DARK;
        return ALL[id];
    }

    public static Theme[] all() { return ALL; }
}
