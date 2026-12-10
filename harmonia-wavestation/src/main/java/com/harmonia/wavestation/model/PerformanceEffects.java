package com.harmonia.wavestation.model;

import java.util.Arrays;
import java.util.List;

import com.harmonia.wavestation.param.Parameter;

/**
 * The effects of a performance: the 21-byte effects block (Fx_Perf_Block), decoded and edited.
 * <p>
 * Layout (Reference Guide appendix 4 and Korg's Effects.txt, as corrected by Edisyn):
 * <ul>
 * <li>byte 0: bit 7 series (1) / parallel (0), bit 6 sign of mod 3 amount, bits 5-0 effect 1 + 2</li>
 * <li>byte 1: bit 7 extended effects, bit 6 sign of mod 4 amount, bits 5-0 effect 2 + 2</li>
 * <li>byte 2: mix 3 (low nibble), mix 4 (high nibble)</li>
 * <li>byte 3: mod 3 source (low nibble), mod 4 source (high nibble)</li>
 * <li>byte 4: mod 3 amount (low nibble), mod 4 amount (high nibble), magnitudes</li>
 * <li>bytes 5-12: parameters of effect 1, bytes 13-20: parameters of effect 2, packed as described
 * by the PCL list of the effect's group ({@link EffectCatalog#PCL}); the low nibble of bytes 5 and
 * 13 also holds the extended effect (47 + n) when the effect type is 0</li>
 * </ul>
 * The object works on its own copy of the block: {@link Performance#setEffects} stores it back.
 */
public final class PerformanceEffects {

    /** Effect names, in the order of the effect numbers (0 = no effect). */
    public static final List<String> EFFECTS = List.of("No effect", "Small Hall", "Medium Hall", "Large Hall",
            "Small Room", "Large Room", "Live Stage", "Wet Plate", "Dry Plate", "Spring Reverb",
            "Early Reflections 1", "Early Reflections 2", "Early Reflections 3", "Gated Reverb", "Reverse Gate",
            "Stereo Delay", "Ping-Pong Delay", "Dual Mono Delay", "Multi-Tap Delay 1", "Multi-Tap Delay 2",
            "Multi-Tap Delay 3", "Stereo Chorus", "Quadrature Chorus", "Crossover Chorus", "Harmonic Chorus",
            "Stereo Flanger 1", "Stereo Flanger 2", "Crossover Flanger", "Enhancer/Exciter", "Distortion-Filter",
            "Overdrive-Filter", "Stereo Phaser 1", "Stereo Phaser 2", "Rotary Speaker", "Stereo Mod-Pan",
            "Quadrature Mod-Pan", "Stereo Parametric EQ", "Chorus-Stereo Delay", "Flanger-Stereo Delay",
            "Dual Mono Delay/Hall", "Dual Mono Delay/Room", "Dual Mono Delay/Chorus", "Dual Mono Delay/Flanger",
            "Dual Mono Delay/Distortion", "Dual Mono Delay/Overdrive", "Dual Mono Delay/Phaser",
            "Dual Mono Delay/Rotary", "Stereo Pitch Shifter", "Mod Pitch Shifter-Delay",
            "Stereo Compressor-Limiter/Gate", "Small Vocoder 1", "Small Vocoder 2", "Small Vocoder 3",
            "Small Vocoder 4", "Stereo Vocoder 1", "Stereo Vocoder 2");

    /** Modulation sources of the mixes and of the effect parameters. */
    public static final List<String> SOURCES = List.of("None", "Mod wheel", "Aftertouch", "Last velocity",
            "High velocity", "Amp envelopes", "Key down gate", "FX switch", "FX toggle", "MIDI mod pedal", "MIDI 1",
            "MIDI 2", "AT + mod wheel", "Joystick AC", "Joystick BD");

    /** Mix 3 / mix 4 levels in series: 0 off, 1 dry ... 11 wet. */
    public static final List<String> SERIES_MIX = List.of("Off", "Dry", "9/1", "8/2", "7/3", "6/4", "5/5", "4/6",
            "3/7", "2/8", "1/9", "Wet");
    /** Mix 3 / mix 4 levels in parallel: 0 off, 1 left ... 11 right. */
    public static final List<String> PARALLEL_MIX = List.of("Off", "Left", "9/1", "8/2", "7/3", "6/4", "5/5",
            "4/6", "3/7", "2/8", "1/9", "Right");

    /** First extended effect: effects from this number are coded as "no effect" + extended number. */
    static final int FIRST_EXTENDED = 48;
    private static final int SIZE = 21;
    private static final int HEADER = 5;
    private static final int EFFECT_BYTES = 8;

    private final byte[] block;

    public PerformanceEffects(byte[] block) {
        if (block.length < SIZE) {
            throw new IllegalArgumentException("effects block too short: " + block.length);
        }
        this.block = Arrays.copyOf(block, SIZE);
    }

    /** Copy of the block, for {@link Performance#setEffects}. */
    public byte[] toBlock() {
        return block.clone();
    }

    private int u(int i) {
        return block[i] & 0xFF;
    }

    private void bits(int i, int shift, int width, int value) {
        int mask = ((1 << width) - 1) << shift;
        block[i] = (byte) ((u(i) & ~mask) | ((value << shift) & mask));
    }

    private static void checkFx(int fx) {
        if (fx != 1 && fx != 2) {
            throw new IllegalArgumentException("effect must be 1 or 2: " + fx);
        }
    }

    private static void checkMix(int mix) {
        if (mix != 3 && mix != 4) {
            throw new IllegalArgumentException("mix must be 3 or 4: " + mix);
        }
    }

    // ------------------------------------------------------------------ header

    /** Effect number (index in {@link #EFFECTS}) of effect 1 or 2. */
    public int effect(int fx) {
        checkFx(fx);
        int type = Math.max(0, (u(fx - 1) & 0x3F) - 2);
        int extended = u(fx == 1 ? 5 : 13) & 0x0F;
        if (isExtended() && type == 0 && extended > 0) {
            type = FIRST_EXTENDED - 1 + extended;
        }
        return type < EFFECTS.size() ? type : 0;
    }

    public String effectName(int fx) {
        return EFFECTS.get(effect(fx));
    }

    /**
     * Chooses another effect: its parameters take the preset values of that effect, as the SR does
     * when an effect is selected on its front panel.
     */
    public void setEffect(int fx, int type) {
        checkFx(fx);
        if (type < 0 || type >= EFFECTS.size()) {
            throw new IllegalArgumentException("no effect " + type);
        }
        int start = HEADER + EFFECT_BYTES * (fx - 1);
        Arrays.fill(block, start, start + EFFECT_BYTES, (byte) 0);
        bits(1, 7, 1, 1);                       // extended effects always allowed, as Edisyn writes
        if (type >= FIRST_EXTENDED) {
            bits(fx - 1, 0, 6, 2);              // "no effect" ...
            bits(start, 0, 4, type - FIRST_EXTENDED + 1);   // ... + extended number
        } else {
            bits(fx - 1, 0, 6, type + 2);
        }
        if (type != 0) {
            int[] values = new int[parameters(fx).size()];
            int[][] pcl = EffectCatalog.PCL[group(type)];
            for (int i = 0; i < pcl.length; i++) {
                int index = indexOf(type, pcl[i][3]);
                if (index >= 0) {
                    values[index] |= EffectCatalog.PRESETS[type][i] << pcl[i][4];
                }
            }
            encode(fx, values);
        }
    }

    /** True for series (effect 1 into effect 2), false for parallel. */
    public boolean isSeries() {
        return (u(0) & 0x80) != 0;
    }

    public void setSeries(boolean series) {
        bits(0, 7, 1, series ? 1 : 0);
    }

    /** True if the extended effects (48 and above) are enabled in this block. */
    public boolean isExtended() {
        return (u(1) & 0x80) != 0;
    }

    /** Mix 3 or 4 level, 0-11 (see {@link #SERIES_MIX} and {@link #PARALLEL_MIX}). */
    public int mix(int mix) {
        checkMix(mix);
        return mix == 3 ? u(2) & 0x0F : u(2) >> 4;
    }

    public void setMix(int mix, int value) {
        checkMix(mix);
        bits(2, mix == 3 ? 0 : 4, 4, Math.max(0, Math.min(11, value)));
    }

    /** Modulation source of mix 3 or 4 (index in {@link #SOURCES}). */
    public int modSource(int mix) {
        checkMix(mix);
        return mix == 3 ? u(3) & 0x0F : u(3) >> 4;
    }

    public void setModSource(int mix, int source) {
        checkMix(mix);
        bits(3, mix == 3 ? 0 : 4, 4, Math.max(0, Math.min(SOURCES.size() - 1, source)));
    }

    /** Modulation amount of mix 3 or 4, signed (-15..15). */
    public int modAmount(int mix) {
        checkMix(mix);
        int magnitude = mix == 3 ? u(4) & 0x0F : u(4) >> 4;
        boolean negative = (u(mix == 3 ? 0 : 1) & 0x40) != 0;
        return negative ? -magnitude : magnitude;
    }

    public void setModAmount(int mix, int amount) {
        checkMix(mix);
        int a = Math.max(-15, Math.min(15, amount));
        bits(4, mix == 3 ? 0 : 4, 4, Math.abs(a));
        bits(mix == 3 ? 0 : 1, 6, 1, a < 0 ? 1 : 0);
    }

    /** Name of a mix 3 / mix 4 level in the current placement. */
    public String mixName(int value) {
        return (isSeries() ? SERIES_MIX : PARALLEL_MIX).get(Math.max(0, Math.min(11, value)));
    }

    /** "Small Hall → Stereo Chorus" (series) or "Small Hall ‖ Stereo Chorus" (parallel). */
    public String summary() {
        return effectName(1) + (isSeries() ? "  →  " : "  ‖  ") + effectName(2);
    }

    // ------------------------------------------------------------------ effect parameters

    private static int group(int type) {
        return EffectCatalog.GROUP[type];
    }

    private static int indexOf(int type, int pclNumber) {
        int[] index = EffectCatalog.INDEX[group(type)];
        for (int i = 0; i < index.length; i++) {
            if (index[i] == pclNumber) {
                return i;
            }
        }
        return -1;    // "reserved for future use"
    }

    /** Parameters of the current effect 1 or 2 (empty for no effect). */
    public List<EffectParameter> parameters(int fx) {
        return List.of(EffectCatalog.PARAMETERS[group(effect(fx))]);
    }

    /** Parameter number that changes parameter {@code index} of effect 1 or 2 in real time (scope FX). */
    public Parameter liveParameter(int fx, int index) {
        return EffectCatalog.LIVE[group(effect(fx))][index];
    }

    /** All the parameter values of effect 1 or 2, decoded from its 8 bytes. */
    public int[] values(int fx) {
        checkFx(fx);
        int type = effect(fx);
        int[] values = new int[EffectCatalog.PARAMETERS[group(type)].length];
        int start = HEADER + EFFECT_BYTES * (fx - 1);
        for (int[] e : EffectCatalog.PCL[group(type)]) {
            int index = indexOf(type, e[3]);
            if (index < 0) {
                continue;
            }
            int length = Math.abs(e[2]);
            int piece = u(start + e[0]) >>> e[1];
            piece <<= 32 - length;
            piece = e[2] < 0 ? piece >> (32 - length) : piece >>> (32 - length);   // sign or zero extension
            values[index] |= piece << e[4];
        }
        return values;
    }

    public int value(int fx, int index) {
        return values(fx)[index];
    }

    /** Changes one parameter of effect 1 or 2 (clamped to its range); the others are kept. */
    public void setValue(int fx, int index, int value) {
        int[] values = values(fx);
        values[index] = parameters(fx).get(index).clamp(value);
        encode(fx, values);
    }

    /** Writes the values of effect 1 or 2 into its bytes; bits that no parameter uses are kept. */
    private void encode(int fx, int[] values) {
        int type = effect(fx);
        int start = HEADER + EFFECT_BYTES * (fx - 1);
        for (int[] e : EffectCatalog.PCL[group(type)]) {
            int index = indexOf(type, e[3]);
            if (index < 0) {
                continue;
            }
            int length = Math.abs(e[2]);
            int piece = (values[index] >>> e[4]) & ((1 << length) - 1);
            bits(start + e[0], e[1], length, piece);
        }
    }
}
