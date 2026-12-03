package io.github.tanay7.tasks.ui;

import android.content.Context;
import android.content.res.Configuration;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Prefs;

/**
 * The look, taken from Budget Tracker: the same backgrounds (by the same numbers), accent colours,
 * fonts ({@link Typo}), text sizes and the muted "printed ink" colours on paper backgrounds.
 */
final class Appearance {

    private Appearance() {}

    /** The backgrounds, by the number stored in the settings (never reordered: new ones go at the end). */
    static final int[] THEME_NAMES = {R.string.theme_system, R.string.theme_light, R.string.theme_dark,
            R.string.theme_black, R.string.theme_midnight, R.string.theme_sepia, R.string.theme_off_white,
            R.string.theme_sage, R.string.theme_mist, R.string.theme_parchment, R.string.theme_old_paper,
            R.string.theme_walnut, R.string.theme_blush, R.string.theme_peach, R.string.theme_clay,
            R.string.theme_butter, R.string.theme_moss, R.string.theme_mint, R.string.theme_seafoam,
            R.string.theme_powder_blue, R.string.theme_lavender, R.string.theme_orchid, R.string.theme_stone,
            R.string.theme_dove, R.string.theme_forest, R.string.theme_deep_sea, R.string.theme_plum,
            R.string.theme_burgundy, R.string.theme_olive_night, R.string.theme_graphite, R.string.theme_seashell,
            R.string.theme_pistachio, R.string.theme_adobe, R.string.theme_glacier, R.string.theme_periwinkle,
            R.string.theme_wisteria, R.string.theme_rose_quartz, R.string.theme_fog, R.string.theme_twilight,
            R.string.theme_pine, R.string.theme_ember, R.string.theme_aubergine, R.string.theme_storm, R.string.theme_fern,
            R.string.theme_navy,
            R.string.theme_aged_paper, R.string.theme_antique_paper, R.string.theme_kraft_paper,
            R.string.theme_rose_clay, R.string.theme_apricot, R.string.theme_celadon, R.string.theme_sea_mist,
            R.string.theme_khaki, R.string.theme_sage_leaf, R.string.theme_lilac, R.string.theme_dusty_rose,
            R.string.theme_cornflower, R.string.theme_iris, R.string.theme_high_contrast};

    /** Their styles (0, System, follows the phone: Light or Dark). */
    private static final int[] THEME_STYLES = {0, R.style.Theme_Tasks_Light, R.style.Theme_Tasks_Dark,
            R.style.Theme_Tasks_Black, R.style.Theme_Tasks_Midnight, R.style.Theme_Tasks_Sepia,
            R.style.Theme_Tasks_OffWhite, R.style.Theme_Tasks_Sage, R.style.Theme_Tasks_Mist,
            R.style.Theme_Tasks_Parchment, R.style.Theme_Tasks_OldPaper, R.style.Theme_Tasks_Walnut,
            R.style.Theme_Tasks_Blush, R.style.Theme_Tasks_Peach, R.style.Theme_Tasks_Clay,
            R.style.Theme_Tasks_Butter, R.style.Theme_Tasks_Moss, R.style.Theme_Tasks_Mint,
            R.style.Theme_Tasks_Seafoam, R.style.Theme_Tasks_PowderBlue, R.style.Theme_Tasks_Lavender,
            R.style.Theme_Tasks_Orchid, R.style.Theme_Tasks_Stone, R.style.Theme_Tasks_Dove,
            R.style.Theme_Tasks_Forest, R.style.Theme_Tasks_DeepSea, R.style.Theme_Tasks_Plum,
            R.style.Theme_Tasks_Burgundy, R.style.Theme_Tasks_OliveNight, R.style.Theme_Tasks_Graphite,
            R.style.Theme_Tasks_Seashell, R.style.Theme_Tasks_Pistachio, R.style.Theme_Tasks_Adobe,
            R.style.Theme_Tasks_Glacier, R.style.Theme_Tasks_Periwinkle, R.style.Theme_Tasks_Wisteria,
            R.style.Theme_Tasks_RoseQuartz, R.style.Theme_Tasks_Fog, R.style.Theme_Tasks_Twilight,
            R.style.Theme_Tasks_Pine, R.style.Theme_Tasks_Ember, R.style.Theme_Tasks_Aubergine,
            R.style.Theme_Tasks_Storm, R.style.Theme_Tasks_Fern, R.style.Theme_Tasks_Navy,
            R.style.Theme_Tasks_AgedPaper, R.style.Theme_Tasks_AntiquePaper, R.style.Theme_Tasks_KraftPaper,
            R.style.Theme_Tasks_RoseClay, R.style.Theme_Tasks_Apricot, R.style.Theme_Tasks_Celadon,
            R.style.Theme_Tasks_SeaMist, R.style.Theme_Tasks_Khaki, R.style.Theme_Tasks_SageLeaf,
            R.style.Theme_Tasks_Lilac, R.style.Theme_Tasks_DustyRose, R.style.Theme_Tasks_Cornflower,
            R.style.Theme_Tasks_Iris, R.style.Theme_Tasks_HighContrast};

    /** The dark backgrounds (System: when the phone is in dark mode). */
    private static final int[] DARK_THEMES = {Prefs.THEME_DARK, Prefs.THEME_BLACK, Prefs.THEME_MIDNIGHT,
            Prefs.THEME_WALNUT, 24, 25, 26, 27, 28, 29, 38, 39, 40, 41, 42, 43, 44, Prefs.THEME_HIGH_CONTRAST};

    /** How the picker groups them: the classic six, light and pastel, dark. */
    static final int[][] THEME_GROUPS = {
            {0, 1, 2, 3, 4, 5},
            {6, 7, 8, 9, 10, 45, 46, 47, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 30, 31, 32, 33, 34, 35, 36,
                    37, 48, 49, 50, 51, 52, 53, 54, 55, 56, 57},
            {11, 24, 25, 26, 27, 28, 29, 38, 39, 40, 41, 42, 43, 44, 58}};
    static final int[] THEME_GROUP_NAMES = {R.string.theme_group_classic, R.string.theme_group_light,
            R.string.theme_group_dark};

    /** Accent colours (same order as the Accent.* styles). */
    static final int[] ACCENTS = {
            0xFF2F6BFF, 0xFF4F46E5, 0xFF7C3AED, 0xFF9333EA, 0xFFDB2777, 0xFFE11D48, 0xFFDC2626,
            0xFFEA580C, 0xFFB45309, 0xFFA16207, 0xFF4D7C0F, 0xFF16A34A, 0xFF059669, 0xFF0D9488,
            0xFF0891B2, 0xFF0284C7, 0xFF1D4ED8, 0xFF475569, 0xFF92400E, 0xFFBE185D,
            0xFFA44C2E, 0xFFA0680C, 0xFF4C6D52, 0xFF2A6A6C, 0xFF2F4A6E,
            0xFF9C3B54, 0xFF2E7D62, 0xFFB9503E, 0xFF1F7889, 0xFF8656B0,
            0xFFA8183F, 0xFF7A1F45, 0xFF7D3426, 0xFF6E4B38, 0xFF7E5A12, 0xFF5F6A1C, 0xFF2E6040, 0xFF1E5A5A,
            0xFF1773B8, 0xFF3A3F9E, 0xFF5B2D8E, 0xFF7442A8, 0xFFBC20B4, 0xFF925E82, 0xFF33363D,
            0xFF2A386E, 0xFF5A2E2F, 0xFF623C27, 0xFF6B2F55, 0xFF362E95, 0xFF511F5A, 0xFF1F63E0,
    };

    static final String[] ACCENT_NAMES = {
            "Blue", "Indigo", "Violet", "Purple", "Pink", "Rose", "Red", "Orange", "Amber", "Gold",
            "Lime", "Green", "Emerald", "Teal", "Cyan", "Sky", "Ocean", "Slate", "Coffee", "Berry",
            "Terracotta", "Ochre", "Sage", "Peacock", "Ink", "Rosewood", "Jade", "Coral", "Lagoon", "Lilac",
            "Ruby", "Wine", "Mahogany", "Cocoa", "Bronze", "Olive", "Evergreen", "Spruce", "Cerulean", "Royal",
            "Grape", "Amethyst", "Fuchsia", "Mauve", "Onyx",
            "Navy ink", "Oxblood", "Walnut", "Plum", "Deep indigo", "Deep plum", "Signal blue",
    };

    private static final int A_INDIGO = 1, A_AMBER = 8, A_GOLD = 9, A_LIME = 10, A_OCEAN = 16, A_SLATE = 17,
            A_COFFEE = 18, A_BERRY = 19, A_TERRACOTTA = 20, A_OCHRE = 21, A_SAGE = 22, A_PEACOCK = 23, A_INK = 24,
            A_ROSEWOOD = 25, A_JADE = 26, A_CORAL = 27, A_LAGOON = 28, A_LILAC = 29, A_RUBY = 30, A_WINE = 31,
            A_MAHOGANY = 32, A_OLIVE = 35, A_SPRUCE = 37, A_CERULEAN = 38, A_ROYAL = 39, A_GRAPE = 40,
            A_FUCHSIA = 42, A_MAUVE = 43, A_NAVY_INK = 45, A_OXBLOOD = 46, A_WALNUT = 47, A_PLUM = 48,
            A_DEEP_INDIGO = 49, A_DEEP_PLUM = 50, A_SIGNAL_BLUE = 51;

    /** The accent each background is designed with, or -1 to keep the chosen one. */
    static final int[] MATCHING_ACCENT = {-1, -1, -1, -1, -1, -1, A_INK, A_SAGE, A_PEACOCK, A_TERRACOTTA, A_COFFEE,
            A_OCHRE, A_ROSEWOOD, A_TERRACOTTA, A_COFFEE, A_INK, A_SAGE, A_JADE, A_PEACOCK, A_OCEAN, A_LILAC, A_BERRY,
            A_SLATE, A_INDIGO, A_JADE, A_LAGOON, A_LILAC, A_CORAL, A_OCHRE, A_CORAL,
            A_RUBY, A_OLIVE, A_MAHOGANY, A_CERULEAN, A_ROYAL, A_GRAPE, A_WINE, A_SPRUCE, A_FUCHSIA, A_CORAL, A_AMBER,
            A_MAUVE, A_LAGOON, A_LIME, A_GOLD,
            A_COFFEE, A_COFFEE, A_COFFEE,
            A_NAVY_INK, A_NAVY_INK, A_OXBLOOD, A_WALNUT, A_PLUM, A_COFFEE, A_WINE, A_WINE, A_DEEP_INDIGO, A_DEEP_PLUM,
            A_SIGNAL_BLUE};

    static final int[] ACCENT_STYLES = {R.style.Accent_Blue, R.style.Accent_Indigo, R.style.Accent_Violet,
            R.style.Accent_Purple, R.style.Accent_Pink, R.style.Accent_Rose, R.style.Accent_Red,
            R.style.Accent_Orange, R.style.Accent_Amber, R.style.Accent_Gold, R.style.Accent_Lime,
            R.style.Accent_Green, R.style.Accent_Emerald, R.style.Accent_Teal, R.style.Accent_Cyan,
            R.style.Accent_Sky, R.style.Accent_Ocean, R.style.Accent_Slate, R.style.Accent_Coffee,
            R.style.Accent_Berry, R.style.Accent_Terracotta, R.style.Accent_Ochre, R.style.Accent_Sage,
            R.style.Accent_Peacock, R.style.Accent_Ink, R.style.Accent_Rosewood, R.style.Accent_Jade,
            R.style.Accent_Coral, R.style.Accent_Lagoon, R.style.Accent_Lilac, R.style.Accent_Ruby, R.style.Accent_Wine,
            R.style.Accent_Mahogany, R.style.Accent_Cocoa, R.style.Accent_Bronze, R.style.Accent_Olive,
            R.style.Accent_Evergreen, R.style.Accent_Spruce, R.style.Accent_Cerulean, R.style.Accent_Royal,
            R.style.Accent_Grape, R.style.Accent_Amethyst, R.style.Accent_Fuchsia, R.style.Accent_Mauve,
            R.style.Accent_Onyx, R.style.Accent_NavyInk, R.style.Accent_Oxblood, R.style.Accent_Walnut,
            R.style.Accent_Plum, R.style.Accent_DeepIndigo, R.style.Accent_DeepPlum, R.style.Accent_SignalBlue};

    static final float[] SCALES = {0.85f, 1f, 1.15f, 1.3f, 1.5f};
    static final int[] SCALE_NAMES = {R.string.size_small, R.string.size_default, R.string.size_large,
            R.string.size_xl, R.string.size_huge};

    static final float MAX_FONT_SCALE = 2f;

    static int themeStyle(Context c, int theme) {
        if (theme > Prefs.THEME_SYSTEM && theme < THEME_STYLES.length) return THEME_STYLES[theme];
        return systemNight(c) ? R.style.Theme_Tasks_Dark : R.style.Theme_Tasks_Light;
    }

    static boolean isDark(Context c, int theme) {
        if (theme <= Prefs.THEME_SYSTEM || theme >= THEME_STYLES.length) return systemNight(c);
        for (int t : DARK_THEMES) if (t == theme) return true;
        return false;
    }

    /** The newer backgrounds show project, tag and status colours in muted, printed-ink tones. */
    static boolean isPaper(int theme) {
        return theme >= Prefs.THEME_OFF_WHITE && theme < THEME_STYLES.length && theme != Prefs.THEME_HIGH_CONTRAST;
    }

    private static boolean paper;
    private static int inkTint;
    private static int[] themeColors = new int[0];

    /** Remembers whether the theme just applied is a paper one, and its own colours (never muted). */
    static void capture(Context c, int theme) {
        paper = isPaper(theme);
        int[] roles = {R.color.primary, R.color.primary_container, R.color.on_primary, R.color.on_primary_container,
                R.color.danger, R.color.success, R.color.warning, R.color.info, R.color.text, R.color.text2,
                R.color.text3, R.color.hero_start, R.color.hero_end, R.color.track, R.color.outline, R.color.surface,
                R.color.surface2, R.color.bg, R.color.ripple};
        int[] colors = new int[roles.length];
        for (int i = 0; i < roles.length; i++) colors[i] = c.getColor(roles[i]);
        themeColors = colors;
        inkTint = c.getColor(R.color.text2);
    }

    /**
     * A project, tag or status colour as a paper background shows it: less saturated and blended a
     * little with the paper's ink. Greys, the theme's own colours and every colour on the other
     * backgrounds stay as they are. The alpha is kept.
     */
    static int ink(int color) {
        if (!paper) return color;
        int rgb = color | 0xFF000000;
        for (int t : themeColors) if ((t | 0xFF000000) == rgb) return color;
        float[] hsl = new float[3];
        rgbToHsl(rgb, hsl);
        if (hsl[1] < 0.15f) return color;
        hsl[1] *= 0.6f;
        int muted = hslToRgb(hsl);
        int r = mix((muted >> 16) & 0xFF, (inkTint >> 16) & 0xFF), g = mix((muted >> 8) & 0xFF, (inkTint >> 8) & 0xFF),
                b = mix(muted & 0xFF, inkTint & 0xFF);
        return (color & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    private static int mix(int a, int b) {
        return Math.round(a * 0.82f + b * 0.18f);
    }

    static void rgbToHsl(int rgb, float[] out) {
        float r = ((rgb >> 16) & 0xFF) / 255f, g = ((rgb >> 8) & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        float l = (max + min) / 2f, h = 0f, s = 0f;
        if (max != min) {
            float d = max - min;
            s = l > 0.5f ? d / (2f - max - min) : d / (max + min);
            if (max == r) h = (g - b) / d + (g < b ? 6f : 0f);
            else if (max == g) h = (b - r) / d + 2f;
            else h = (r - g) / d + 4f;
            h /= 6f;
        }
        out[0] = h;
        out[1] = s;
        out[2] = l;
    }

    static int hslToRgb(float[] hsl) {
        float h = hsl[0], s = hsl[1], l = hsl[2];
        float r, g, b;
        if (s == 0f) {
            r = g = b = l;
        } else {
            float q = l < 0.5f ? l * (1f + s) : l + s - l * s, p = 2f * l - q;
            r = hue(p, q, h + 1f / 3f);
            g = hue(p, q, h);
            b = hue(p, q, h - 1f / 3f);
        }
        return 0xFF000000 | (Math.round(r * 255f) << 16) | (Math.round(g * 255f) << 8) | Math.round(b * 255f);
    }

    private static float hue(float p, float q, float t) {
        if (t < 0f) t += 1f;
        if (t > 1f) t -= 1f;
        if (t < 1f / 6f) return p + (q - p) * 6f * t;
        if (t < 1f / 2f) return q;
        if (t < 2f / 3f) return p + (q - p) * (2f / 3f - t) * 6f;
        return p;
    }

    private static boolean systemNight(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    static int accentStyle(int accent) {
        return ACCENT_STYLES[accent >= 0 && accent < ACCENT_STYLES.length ? accent : 0];
    }

    static float scale(int step) {
        return SCALES[step >= 0 && step < SCALES.length ? step : Prefs.SIZE_DEFAULT];
    }

    /** Applies the chosen text size on top of the system font size. */
    static Context wrap(Context base) {
        float factor = scale(new Prefs(base).textSize());
        if (factor == 1f) return base;
        Configuration c = new Configuration(base.getResources().getConfiguration());
        // a big phone setting times "Huge" would make screens unusable: cap the result
        c.fontScale = Math.min(MAX_FONT_SCALE, c.fontScale * factor);
        return base.createConfigurationContext(c);
    }

    /** A background's own swatch colours {bg, surface, text, accent} for the theme picker. */
    static int[] swatch(Context c, int theme) {
        int style = themeStyle(c, theme);
        android.content.res.Resources.Theme t = c.getResources().newTheme();
        t.applyStyle(style, true);
        int accent = MATCHING_ACCENT[theme] >= 0 ? MATCHING_ACCENT[theme] : new Prefs(c).accent();
        t.applyStyle(accentStyle(accent), true);
        int[] attrs = {R.attr.cBg, R.attr.cSurface, R.attr.cText, R.attr.cPrimary};
        int[] out = new int[attrs.length];
        android.util.TypedValue tv = new android.util.TypedValue();
        for (int i = 0; i < attrs.length; i++) {
            if (t.resolveAttribute(attrs[i], tv, true)) out[i] = tv.data;
        }
        return out;
    }
}
