package com.harmonia.wavestation.model;

/**
 * A parameter of an effect, as shown to the user: name, range and how a value is displayed.
 * Names and ranges come from Edisyn (see {@link EffectCatalog}).
 *
 * @param name   name shown under the control
 * @param min    lowest value
 * @param max    highest value
 * @param format how a value is displayed
 */
public record EffectParameter(String name, int min, int max, Format format) {

    /** How a value is displayed. */
    public enum Format {
        NUMBER, ON_OFF,
        /** 0 dry, 100 wet, otherwise "70/30". */
        DRY_WET,
        /** 1 dry, 11 wet, otherwise "7/3". */
        DRY_WET_SMALL,
        /** -10..10: dry/wet, negative for an inverted wet signal. */
        SIGNED_DRY_WET,
        /** Modulation source (see {@link PerformanceEffects#SOURCES}). */
        SOURCE, VOCODER_BUS, FACTOR, CONTROL_SOURCE,
        /** LFO rate in Hz, from a table (1-100). */
        LFO_RATE,
        /** Like LFO_RATE, 0 meaning a fixed (not modulated) delay. */
        LFO_RATE_OR_FIXED, LFO_SHAPE, SPLIT_POINT, FREQUENCY,
        /** 0 means manual. */
        MANUAL_AT_ZERO, PERCENT
    }

    public int clamp(int value) {
        return Math.max(min, Math.min(max, value));
    }

    /** True if the values are a list of names (shown in a drop-down list rather than a knob). */
    public boolean isChoice() {
        return format == Format.SOURCE || format == Format.VOCODER_BUS || format == Format.FACTOR
                || format == Format.CONTROL_SOURCE || format == Format.ON_OFF;
    }

    /** Text shown for a value. */
    public String format(int value) {
        int v = clamp(value);
        return switch (format) {
            case NUMBER -> min < 0 && v > 0 ? "+" + v : Integer.toString(v);
            case ON_OFF -> v != 0 ? "On" : "Off";
            case DRY_WET -> v == 0 ? "Dry" : v == 100 ? "Wet" : (100 - v) + "/" + v;
            case DRY_WET_SMALL -> v == 1 ? "Dry" : v == 11 ? "Wet" : (11 - v) + "/" + (v - 1);
            case SIGNED_DRY_WET -> v == 0 ? "Dry" : v == 10 ? "Wet" : v == -10 ? "-Wet"
                    : v > 0 ? (10 - v) + "/" + v : "-" + (10 + v) + "/" + (-v);
            case SOURCE -> PerformanceEffects.SOURCES.get(v);
            case VOCODER_BUS -> EffectCatalog.VOCODER_BUSSES[v];
            case FACTOR -> EffectCatalog.FACTORS[v];
            case CONTROL_SOURCE -> EffectCatalog.CONTROL_SOURCES[v];
            case LFO_RATE -> EffectCatalog.CHORUS_LFO_RATE[Math.max(1, v) - 1] + " Hz";
            case LFO_RATE_OR_FIXED -> v == 0 ? "Fixed" : EffectCatalog.CHORUS_LFO_RATE[v - 1] + " Hz";
            case LFO_SHAPE -> EffectCatalog.LFO_SHAPES[v + 21];
            case SPLIT_POINT -> EffectCatalog.SPLIT_POINTS[v];
            case FREQUENCY -> EffectCatalog.FREQUENCIES[v];
            case MANUAL_AT_ZERO -> v == 0 ? "Manual" : Integer.toString(v);
            case PERCENT -> v + "%";
        };
    }
}
