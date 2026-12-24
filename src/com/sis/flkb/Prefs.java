package com.sis.flkb;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public final class Prefs {
    public static final String PREFS = "floating_kb_prefs";
    public static final String KEY_ROW1 = "row1_keys";
    public static final String KEY_ROW2 = "row2_keys";
    public static final String KEY_LETTERS = "letters"; // legacy
    public static final String KEY_SIZE = "kb_size";       // 60..160 overall scale
    public static final String KEY_WIDTH = "kb_width";    // 40..100 % of screen width
    public static final String KEY_HEIGHT = "kb_height";  // 50..160 % key row height
    public static final String KEY_THEME = "kb_theme";    // Theme.DARK..ORANGE
    public static final String KEY_LOCK = "kb_lock";        // lock drag/swipe position
    public static final String KEY_POS_X = "kb_pos_x";      // saved overlay position
    public static final String KEY_POS_Y = "kb_pos_y";
    public static final String KEY_VOICE_CONTINUOUS = "kb_voice_cont";
    public static final String KEY_VOICE_ONLINE = "kb_voice_online";
    public static final String KEY_LAYOUT = "layout";       // 0=full,1=row1+nav,2=nav only
    public static final String KEY_NAV = "nav_vis";         // 8 flags: tab,up,down,left,right,space,del,enter

    // nav visibility order
    public static final int N_TAB = 0, N_UP = 1, N_DOWN = 2, N_LEFT = 3,
            N_RIGHT = 4, N_SPACE = 5, N_DEL = 6, N_ENTER = 7, N_COUNT = 8;

    public static final String DEFAULT_ROW1 = "1234567890";
    public static final String DEFAULT_ROW2 = "QWERTY";
    public static final int DEFAULT_SIZE = 100;
    public static final int LAYOUT_FULL = 0;
    public static final int LAYOUT_ROW1_NAV = 1;
    public static final int LAYOUT_NAV_ONLY = 2;

    private Prefs() {}

    public static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String getRow1(Context c) {
        String s = sanitizeDigits(sp(c).getString(KEY_ROW1, null));
        if (s == null) s = DEFAULT_ROW1;
        return s;
    }

    public static void setRow1(Context c, String v) {
        sp(c).edit().putString(KEY_ROW1, v).apply();
    }

    public static String getRow2(Context c) {
        SharedPreferences p = sp(c);
        String s = sanitizeRow2(p.getString(KEY_ROW2, null));
        if (s == null) {
            // migrate legacy letters
            String legacy = sanitizeRow2(p.getString(KEY_LETTERS, null));
            if (legacy != null) {
                s = legacy;
                p.edit().putString(KEY_ROW2, s).apply();
            }
        }
        if (s == null) s = DEFAULT_ROW2;
        return s;
    }

    public static void setRow2(Context c, String v) {
        sp(c).edit().putString(KEY_ROW2, v).apply();
    }

    public static int getSize(Context c) {
        int v = sp(c).getInt(KEY_SIZE, DEFAULT_SIZE);
        if (v < 60) v = 60; if (v > 160) v = 160; return v;
    }

    public static void setSize(Context c, int v) {
        if (v < 60) v = 60; if (v > 160) v = 160;
        sp(c).edit().putInt(KEY_SIZE, v).apply();
    }

    public static int getWidth(Context c) {
        int v = sp(c).getInt(KEY_WIDTH, 100);
        if (v < 40) v = 40; if (v > 100) v = 100; return v;
    }

    public static void setWidth(Context c, int v) {
        if (v < 40) v = 40; if (v > 100) v = 100;
        sp(c).edit().putInt(KEY_WIDTH, v).apply();
    }

    public static int getHeight(Context c) {
        int v = sp(c).getInt(KEY_HEIGHT, 100);
        if (v < 50) v = 50; if (v > 160) v = 160; return v;
    }

    public static void setHeight(Context c, int v) {
        if (v < 50) v = 50; if (v > 160) v = 160;
        sp(c).edit().putInt(KEY_HEIGHT, v).apply();
    }

    public static int getLayout(Context c) {
        int v = sp(c).getInt(KEY_LAYOUT, LAYOUT_FULL);
        if (v < 0 || v > 2) v = LAYOUT_FULL; return v;
    }

    public static void setLayout(Context c, int v) {
        if (v < 0 || v > 2) v = LAYOUT_FULL;
        sp(c).edit().putInt(KEY_LAYOUT, v).apply();
    }

    public static boolean[] getNav(Context c) {
        String s = sp(c).getString(KEY_NAV, null);
        boolean[] out = new boolean[N_COUNT];
        for (int i = 0; i < N_COUNT; i++) out[i] = true;
        if (s == null || s.length() != N_COUNT) return out;
        for (int i = 0; i < N_COUNT; i++) out[i] = s.charAt(i) == '1';
        return out;
    }

    public static void setNav(Context c, boolean[] v) {
        if (v == null || v.length != N_COUNT) return;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < N_COUNT; i++) sb.append(v[i] ? '1' : '0');
        sp(c).edit().putString(KEY_NAV, sb.toString()).apply();
    }

    public static int getTheme(Context c) {
        int v = sp(c).getInt(KEY_THEME, Theme.DARK);
        if (v < 0 || v >= Theme.COUNT) v = Theme.DARK;
        return v;
    }

    public static void setTheme(Context c, int v) {
        if (v < 0 || v >= Theme.COUNT) v = Theme.DARK;
        sp(c).edit().putInt(KEY_THEME, v).apply();
    }

    public static boolean isLocked(Context c) {
        return sp(c).getBoolean(KEY_LOCK, false);
    }

    public static boolean getLocked(Context c) { return isLocked(c); }

    public static void setLocked(Context c, boolean v) {
        sp(c).edit().putBoolean(KEY_LOCK, v).apply();
    }

    public static int getPosX(Context c) { return sp(c).getInt(KEY_POS_X, 0); }
    public static int getPosY(Context c) { return sp(c).getInt(KEY_POS_Y, 0); }
    public static void setPos(Context c, int x, int y) {
        sp(c).edit().putInt(KEY_POS_X, x).putInt(KEY_POS_Y, y).apply();
    }

    public static boolean isVoiceContinuous(Context c) {
        return sp(c).getBoolean(KEY_VOICE_CONTINUOUS, false);
    }

    public static void setVoiceContinuous(Context c, boolean v) {
        sp(c).edit().putBoolean(KEY_VOICE_CONTINUOUS, v).apply();
    }

    public static boolean isVoiceOnline(Context c) {
        return sp(c).getBoolean(KEY_VOICE_ONLINE, false);
    }

    public static void setVoiceOnline(Context c, boolean v) {
        sp(c).edit().putBoolean(KEY_VOICE_ONLINE, v).apply();
    }

    public static String sanitizeDigits(String v) {
        if (v == null) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < v.length() && sb.length() < 12; i++) {
            char c = v.charAt(i);
            if (c >= '0' && c <= '9' && sb.indexOf(String.valueOf(c)) < 0) sb.append(c);
        }
        return sb.length() > 0 ? sb.toString() : null;
    }

    // Row 2 allows letters, numbers, symbols (any printable non-space except control). Space via space key.
    public static String sanitizeRow2(String v) {
        if (v == null) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < v.length() && sb.length() < 60; i++) {
            char c = v.charAt(i);
            if (c < 32 || c == 127) continue;
            // allow letters, digits, punctuation/symbols
            if (Character.isLetterOrDigit(c) || isSymbol(c)) {
                sb.append(c);
            }
        }
        return sb.length() > 0 ? sb.toString() : null;
    }

    private static boolean isSymbol(char c) {
        return "!@#$%^&*()-_=+[]{};:'\",.<>/?\\|`~".indexOf(c) >= 0;
    }

    public static String randomLetters(int count) {
        if (count < 0) count = 0;
        if (count > 10) count = 10;
        List<Character> all = new ArrayList<Character>();
        for (char c = 'A'; c <= 'Z'; c++) all.add(Character.valueOf(c));
        Collections.shuffle(all, new Random());
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count && i < all.size(); i++) sb.append(all.get(i).charValue());
        return sb.toString();
    }
}
