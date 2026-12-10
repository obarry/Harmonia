package com.harmonia.wavestation.model;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.harmonia.wavestation.param.Parameter;

class PerformanceEffectsTest {

    @Test
    void decodesTheHeader() {
        byte[] b = new byte[21];
        b[0] = (byte) (0x80 | 0x40 | (1 + 2));      // series, mod 3 negative, Small Hall
        b[1] = (byte) (21 + 2);                       // Stereo Chorus
        b[2] = (byte) (0xB << 4 | 0x1);              // mix 4 = 11, mix 3 = 1
        b[3] = (byte) (13 << 4 | 1);                 // mod 4 Joystick AC, mod 3 mod wheel
        b[4] = (byte) (5 << 4 | 9);
        PerformanceEffects fx = new PerformanceEffects(b);
        assertEquals("Small Hall", fx.effectName(1));
        assertEquals("Stereo Chorus", fx.effectName(2));
        assertTrue(fx.isSeries());
        assertEquals(1, fx.mix(3));
        assertEquals(11, fx.mix(4));
        assertEquals("Mod wheel", PerformanceEffects.SOURCES.get(fx.modSource(3)));
        assertEquals("Joystick AC", PerformanceEffects.SOURCES.get(fx.modSource(4)));
        assertEquals(-9, fx.modAmount(3));
        assertEquals(5, fx.modAmount(4));
        assertEquals("Small Hall  →  Stereo Chorus", fx.summary());
    }

    @Test
    void extendedEffects() {
        byte[] b = new byte[21];
        b[0] = 2;                     // "no effect" ...
        b[1] = (byte) (0x80 | 2);     // extended effects on
        b[5] = 1;                     // ... effect 1 is extended effect 1 = 48
        b[13] = 8;                    // effect 2 = 55
        PerformanceEffects fx = new PerformanceEffects(b);
        assertFalse(fx.isSeries());
        assertEquals(48, fx.effect(1));
        assertEquals("Mod Pitch Shifter-Delay", fx.effectName(1));
        assertEquals("Stereo Vocoder 2", fx.effectName(2));
        assertEquals(PerformanceEffects.EFFECTS.size() - 1, fx.effect(2));
    }

    @Test
    void emptyBlockMeansNoEffect() {
        PerformanceEffects fx = new PerformanceEffects(new byte[21]);
        assertEquals("No effect", fx.effectName(1));
        assertEquals("No effect", fx.effectName(2));
    }

    @Test
    void everyEffectCanBeChosenAndItsParametersRoundTrip() {
        for (int fx = 1; fx <= 2; fx++) {
            for (int type = 1; type < PerformanceEffects.EFFECTS.size(); type++) {
                PerformanceEffects e = new PerformanceEffects(new byte[21]);
                e.setEffect(fx, type);
                assertEquals(type, e.effect(fx), PerformanceEffects.EFFECTS.get(type));
                List<EffectParameter> params = e.parameters(fx);
                int[] presets = e.values(fx);
                java.util.Random random = new java.util.Random(type * 7 + fx);
                int[] wanted = new int[params.size()];
                for (int i = 0; i < params.size(); i++) {
                    EffectParameter p = params.get(i);
                    String what = PerformanceEffects.EFFECTS.get(type) + " / " + p.name();
                    assertTrue(presets[i] >= p.min() && presets[i] <= p.max(), what + " preset " + presets[i]);
                    assertEquals(Parameter.Scope.FX, e.liveParameter(fx, i).scope(), what);
                    p.format(p.min());
                    p.format(p.max());
                    wanted[i] = p.min() + random.nextInt(p.max() - p.min() + 1);
                    e.setValue(fx, i, wanted[i]);
                }
                assertArrayEquals(wanted, e.values(fx), PerformanceEffects.EFFECTS.get(type));
                assertEquals(type, e.effect(fx), "type kept after editing " + PerformanceEffects.EFFECTS.get(type));
            }
        }
    }

    @Test
    void effectsAreIndependentAndTheHeaderIsKept() {
        PerformanceEffects e = new PerformanceEffects(new byte[21]);
        e.setSeries(true);
        e.setMix(3, 7);
        e.setModAmount(4, -12);
        e.setEffect(1, 15);                                // Stereo Delay
        e.setEffect(2, 54);                                // Stereo Vocoder 1 (extended)
        int[] delay = e.values(1);
        e.setValue(2, 0, e.parameters(2).get(0).max());
        assertArrayEquals(delay, e.values(1));
        assertEquals("Stereo Delay", e.effectName(1));
        assertEquals("Stereo Vocoder 1", e.effectName(2));
        assertTrue(e.isSeries());
        assertEquals(7, e.mix(3));
        assertEquals(-12, e.modAmount(4));
        assertEquals("4/6", e.mixName(7));
    }

    @Test
    void effectsAreStoredInThePerformance() {
        Performance perf = new Performance(new Struct(Layouts.PERFORMANCE));
        PerformanceEffects e = perf.getEffects();
        e.setEffect(1, 21);                                // Stereo Chorus
        e.setValue(1, 0, 40);
        perf.setEffects(e);
        Performance copy = new Performance(perf.toBytes());
        assertEquals("Stereo Chorus", copy.getEffects().effectName(1));
        assertEquals(40, copy.getEffects().value(1, 0));
    }

    @Test
    void formats() {
        assertEquals("70/30", new EffectParameter("Mix", 0, 100, EffectParameter.Format.DRY_WET).format(30));
        assertEquals("Wet", new EffectParameter("Mix", 1, 11, EffectParameter.Format.DRY_WET_SMALL).format(11));
        assertEquals("Sin 10", new EffectParameter("Shape", -21, 20, EffectParameter.Format.LFO_SHAPE).format(20));
        assertEquals("Mod wheel", new EffectParameter("Src", 0, 14, EffectParameter.Format.SOURCE).format(1));
    }
}
