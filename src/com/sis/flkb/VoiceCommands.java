package com.sis.flkb;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Deterministic offline parser for voice commands and dictation.
 * Turns a speech transcript into an ordered list of typing and navigation steps.
 */
public final class VoiceCommands {

    public static final int STEP_TYPE = 0;
    public static final int STEP_ACTION = 1;
    public static final int STEP_STOP = 2;

    public static final class Step {
        public final int kind;
        public final String text;      // STEP_TYPE
        public final int action;       // STEP_ACTION (FloatingKeyboardService.A_*)

        private Step(int kind, String text, int action) {
            this.kind = kind;
            this.text = text;
            this.action = action;
        }

        public static Step type(String text) { return new Step(STEP_TYPE, text, 0); }
        public static Step action(int action) { return new Step(STEP_ACTION, null, action); }
        public static Step stop() { return new Step(STEP_STOP, null, 0); }
    }

    private static final Map<String, Integer> SMALL = new HashMap<String, Integer>();
    private static final Map<String, Integer> TENS = new HashMap<String, Integer>();
    private static final Map<String, Integer> COMMAND = new HashMap<String, Integer>();

    static {
        SMALL.put("zero", 0); SMALL.put("oh", 0); SMALL.put("o", 0);
        SMALL.put("one", 1); SMALL.put("two", 2); SMALL.put("three", 3);
        SMALL.put("four", 4); SMALL.put("five", 5); SMALL.put("six", 6);
        SMALL.put("seven", 7); SMALL.put("eight", 8); SMALL.put("nine", 9);
        SMALL.put("ten", 10); SMALL.put("eleven", 11); SMALL.put("twelve", 12);
        SMALL.put("thirteen", 13); SMALL.put("fourteen", 14); SMALL.put("fifteen", 15);
        SMALL.put("sixteen", 16); SMALL.put("seventeen", 17); SMALL.put("eighteen", 18);
        SMALL.put("nineteen", 19);

        TENS.put("twenty", 20); TENS.put("thirty", 30); TENS.put("forty", 40);
        TENS.put("fifty", 50); TENS.put("sixty", 60); TENS.put("seventy", 70);
        TENS.put("eighty", 80); TENS.put("ninety", 90);

        COMMAND.put("down", FloatingKeyboardService.A_DOWN);
        COMMAND.put("up", FloatingKeyboardService.A_UP);
        COMMAND.put("left", FloatingKeyboardService.A_LEFT);
        COMMAND.put("right", FloatingKeyboardService.A_RIGHT);
        COMMAND.put("tab", FloatingKeyboardService.A_TAB);
        COMMAND.put("next", FloatingKeyboardService.A_TAB);
        COMMAND.put("enter", FloatingKeyboardService.A_ENTER);
        COMMAND.put("go", FloatingKeyboardService.A_ENTER);
        COMMAND.put("submit", FloatingKeyboardService.A_ENTER);
        COMMAND.put("done", FloatingKeyboardService.A_ENTER);
        COMMAND.put("backspace", FloatingKeyboardService.A_DEL);
        COMMAND.put("delete", FloatingKeyboardService.A_DEL);
        COMMAND.put("erase", FloatingKeyboardService.A_DEL);
        COMMAND.put("space", FloatingKeyboardService.A_SPACE);
    }

    private VoiceCommands() {}

    public static List<Step> parse(String transcript) {
        List<Step> steps = new ArrayList<Step>();
        if (transcript == null) return steps;
        String s = transcript.toLowerCase(Locale.US)
                .replaceAll("[^a-z0-9 ]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (s.length() == 0) return steps;
        String[] t = s.split(" ");
        int i = 0;
        while (i < t.length) {
            String w = t[i];

            int multi = multiWordCommand(t, i);
            if (multi > 0) {
                int act = actionFor(t, i);
                if (act == FloatingKeyboardService.A_STOP_VOICE) steps.add(Step.stop());
                else if (act != 0) steps.add(Step.action(act));
                i += multi;
                continue;
            }
            if (isDictationMarker(w)) {
                i++;
                int start = i;
                while (i < t.length && !COMMAND.containsKey(t[i]) && !isDictationMarker(t[i])
                        && !isNumberToken(t[i]) && multiWordCommand(t, i) == 0
                        && !t[i].equals("stop") && !t[i].equals("cancel") && !t[i].equals("pause")) {
                    i++;
                }
                if (i > start) steps.add(Step.type(numbersToDigits(slice(t, start, i))));
                continue;
            }
            if (w.equals("stop") || w.equals("cancel") || w.equals("pause")) {
                steps.add(Step.stop());
                i++;
                continue;
            }
            if (COMMAND.containsKey(w)) {
                steps.add(Step.action(COMMAND.get(w).intValue()));
                i++;
                continue;
            }
            if (isNumberToken(w)) {
                int start = i;
                while (i < t.length && isNumberToken(t[i])) i++;
                String[] run = slice(t, start, i);
                steps.add(Step.type(numbersToDigits(run)));
                continue;
            }
            // Free dictation: take words until the next recognized command or marker.
            int start = i;
            while (i < t.length && !COMMAND.containsKey(t[i])
                    && !isDictationMarker(t[i]) && !isNumberToken(t[i])
                    && multiWordCommand(t, i) == 0
                    && !t[i].equals("stop") && !t[i].equals("cancel")) {
                i++;
            }
            if (i == start) i++; // safety
            steps.add(Step.type(numbersToDigits(slice(t, start, i))));
        }
        return steps;
    }

    private static boolean isDictationMarker(String w) {
        return w.equals("type") || w.equals("write") || w.equals("say")
                || w.equals("dictate") || w.equals("insert");
    }

    private static boolean isNumberToken(String w) {
        if (SMALL.containsKey(w) || TENS.containsKey(w)) return true;
        if (w.equals("hundred") || w.equals("point") || w.equals("minus") || w.equals("negative")) return true;
        return w.matches("[0-9]+(\\.[0-9]+)?");
    }

    /** Returns number of tokens consumed by a multi-word command, or 0. */
    private static int multiWordCommand(String[] t, int i) {
        if (i + 1 >= t.length) return 0;
        String a = t[i], b = t[i + 1];
        if (a.equals("stop") && b.equals("listening")) return 2;
        if (a.equals("next") && (b.equals("row") || b.equals("field") || b.equals("cell") || b.equals("line"))) return 2;
        if (a.equals("previous") && (b.equals("row") || b.equals("field") || b.equals("cell") || b.equals("line"))) return 2;
        if (a.equals("row") && b.equals("down")) return 2;
        if (a.equals("row") && b.equals("up")) return 2;
        if (a.equals("scroll") && b.equals("down")) return 2;
        if (a.equals("scroll") && b.equals("up")) return 2;
        if (a.equals("go") && b.equals("down")) return 2;
        if (a.equals("go") && b.equals("up")) return 2;
        if (a.equals("go") && b.equals("left")) return 2;
        if (a.equals("go") && b.equals("right")) return 2;
        return 0;
    }

    private static int actionFor(String[] t, int i) {
        String a = t[i], b = t[i + 1];
        if (a.equals("stop")) return FloatingKeyboardService.A_STOP_VOICE;
        if (a.equals("next")) return FloatingKeyboardService.A_DOWN;
        if (a.equals("previous")) return FloatingKeyboardService.A_UP;
        if (a.equals("row") || a.equals("scroll") || a.equals("go")) {
            if (b.equals("down")) return FloatingKeyboardService.A_DOWN;
            if (b.equals("up")) return FloatingKeyboardService.A_UP;
            if (b.equals("left")) return FloatingKeyboardService.A_LEFT;
            if (b.equals("right")) return FloatingKeyboardService.A_RIGHT;
        }
        return 0;
    }

    /** Converts spoken number words and digit tokens into a compact string. */
    public static String numbersToDigits(String[] t) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < t.length) {
            String w = t[i];
            if (w.equals("minus") || w.equals("negative")) { out.append('-'); i++; continue; }
            if (w.equals("point")) { out.append('.'); i++; continue; }
            if (w.matches("[0-9]+(\\.[0-9]+)?")) { out.append(w); i++; continue; }

            Integer small = SMALL.get(w);
            Integer ten = TENS.get(w);
            if (small != null) {
                if (i + 1 < t.length && t[i + 1].equals("hundred")) {
                    int v = small.intValue() * 100;
                    i += 2;
                    if (i < t.length && TENS.containsKey(t[i])) {
                        v += TENS.get(t[i]).intValue();
                        i++;
                        if (i < t.length && SMALL.containsKey(t[i]) && SMALL.get(t[i]).intValue() < 10) {
                            v += SMALL.get(t[i]).intValue();
                            i++;
                        }
                    } else if (i < t.length && SMALL.containsKey(t[i]) && SMALL.get(t[i]).intValue() < 10) {
                        v += SMALL.get(t[i]).intValue();
                        i++;
                    }
                    out.append(v);
                } else {
                    // Consecutive small digits ("one two three") become "123".
                    out.append(small.intValue());
                    i++;
                }
            } else if (ten != null) {
                int v = ten.intValue();
                i++;
                if (i < t.length && SMALL.containsKey(t[i]) && SMALL.get(t[i]).intValue() < 10) {
                    v += SMALL.get(t[i]).intValue();
                    i++;
                }
                out.append(v);
            } else {
                if (out.length() > 0 && out.charAt(out.length() - 1) != ' ') out.append(' ');
                out.append(w);
                i++;
            }
        }
        return out.toString().trim();
    }

    private static String[] slice(String[] t, int from, int to) {
        String[] r = new String[Math.max(0, to - from)];
        for (int i = from; i < to; i++) r[i - from] = t[i];
        return r;
    }

    private static String join(String[] t, int from) {
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < t.length; i++) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(t[i]);
        }
        return sb.toString();
    }
}
