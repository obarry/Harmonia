package com.harmonia.wavestation.model;

/**
 * Values of a patch that the device does not let the user set but computes from the others, and
 * that a patch sent to the device must carry: the counts and slopes of the mix envelope segments
 * and the increments of the LFO fade-in. Formulas of Korg's Developer FAQ, as corrected by Edisyn
 * (Copyright 2017 Sean Luke, Apache License 2.0).
 * <p>
 * Must be called after any change of the mix envelope (points, times) or of an LFO amount or
 * fade-in, before the patch is sent to the device. Checked against real banks: slopes and LFO
 * increments are reproduced exactly.
 */
public final class PatchDerived {

    /** Duration of each time value (0-99) of the mix envelope and of the LFO fade-in. */
    static final int[] RATE_TAB = { 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22,
            23, 24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37, 38, 39, 40, 41, 42, 43, 44, 45, 46, 47, 48, 49,
            50, 51, 52, 53, 54, 55, 56, 57, 58, 59, 60, 61, 62, 63, 64, 65, 66, 67, 68, 69, 70, 71, 72, 73, 74, 75, 76,
            77, 78, 79, 80, 81, 83, 85, 90, 95, 100, 110, 120, 130, 140, 150, 180, 210, 240, 270, 300, 400, 500, 600,
            700 };

    private PatchDerived() {
    }

    private static int rate(int value) {
        return RATE_TAB[Math.max(0, Math.min(RATE_TAB.length - 1, value))];
    }

    /** Slope of one coordinate between two points, 8.24 fixed point, stored as 32 bits. */
    static int slope(int from, int to, int rate) {
        long s = to >= from ? 0x1000000L * (to - from) / rate : -(0x1000000L * (from - to) / rate);
        return (int) s;
    }

    /** Recomputes the derived values of the patch structure. */
    public static void recompute(Struct patch) {
        for (int seg = 1; seg <= 4; seg++) {
            int r = rate(patch.get("Mix_Rate" + seg));
            // Patches made by the device store the formula's count or one more (both seen in real
            // banks): a count that already fits its time is kept, so an unchanged patch stays identical
            int count = patch.get("Mix_Count" + seg);
            if (count != r && count != r + 1) {
                patch.set("Mix_Count" + seg, r);
                if (seg < 4) {
                    patch.set("Mix_Count" + seg + "B", r);
                }
            }
            patch.set("Mix_XSlope" + seg, slope(patch.get("Mix_X" + (seg - 1)), patch.get("Mix_X" + seg), r));
            patch.set("Mix_YSlope" + seg, slope(patch.get("Mix_Y" + (seg - 1)), patch.get("Mix_Y" + seg), r));
        }
        for (String w : new String[] { "A", "B", "C", "D" }) {
            for (int lfo = 1; lfo <= 2; lfo++) {
                int amount = patch.get(w + ".Lfo" + lfo + "_Amt");
                int fade = patch.get(w + ".Lfo" + lfo + "_Fade");
                long inc = fade == 0 ? 0x7FFFFFL * amount / 127 : 0x7FFFFFL * amount / (rate(fade) * 127L);
                patch.set(w + ".Lfo" + lfo + "_Inc", (int) inc);
            }
        }
    }
}
