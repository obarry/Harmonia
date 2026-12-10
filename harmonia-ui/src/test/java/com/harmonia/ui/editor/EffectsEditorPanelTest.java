package com.harmonia.ui.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.harmonia.wavestation.model.Layouts;
import com.harmonia.wavestation.model.Performance;
import com.harmonia.wavestation.model.PerformanceEffects;
import com.harmonia.wavestation.model.Struct;
import com.harmonia.wavestation.param.Parameter;

class EffectsEditorPanelTest {

    private final List<String> sent = new ArrayList<>();

    private EffectsEditorPanel panel() {
        EffectsEditorPanel panel = new EffectsEditorPanel();
        panel.setListener(new EffectsEditorPanel.Listener() {
            @Override
            public void globalChanged(Parameter parameter, int value, String text) {
                sent.add(parameter + "=" + value);
            }

            @Override
            public void effectChanged(int fx, int type) {
                sent.add("FX" + fx + "=" + PerformanceEffects.EFFECTS.get(type));
            }

            @Override
            public void effectParameterChanged(int fx, Parameter parameter, int value, String text) {
                sent.add("FX" + fx + ":" + parameter + "=" + value);
            }
        });
        return panel;
    }

    private static Performance performance() {
        Performance perf = new Performance(new Struct(Layouts.PERFORMANCE));
        PerformanceEffects fx = perf.getEffects();
        fx.setEffect(1, 21);     // Stereo Chorus
        fx.setEffect(2, 3);      // Large Hall
        perf.setEffects(fx);
        return perf;
    }

    @Test
    void showingAPerformanceSendsNothing() {
        EffectsEditorPanel panel = panel();
        panel.showPerformance("RAM1:00", performance());
        assertTrue(sent.isEmpty(), sent.toString());
        assertEquals(performance().getEffects().parameters(1).size(), panel.controlCount(1));
    }

    @Test
    void changesAreAppliedToThePerformanceAndReported() {
        EffectsEditorPanel panel = panel();
        Performance perf = performance();
        panel.showPerformance("RAM1:00", perf);
        panel.setPlacement(true);
        panel.setMix(3, 8);
        panel.editParameter(2, 3, 50);                   // Large Hall: decay time
        panel.chooseEffect(1, 15);                      // Stereo Delay
        assertEquals(List.of("FX_PLACEMENT=1", "FX_MIX_3=8", "FX2:FX_UPARAM5=50", "FX1=Stereo Delay"), sent);

        PerformanceEffects fx = new Performance(perf.toBytes()).getEffects();
        assertTrue(fx.isSeries());
        assertEquals(8, fx.mix(3));
        assertEquals(50, fx.value(2, 3));
        assertEquals("Stereo Delay", fx.effectName(1));
        assertEquals(fx.parameters(1).size(), panel.controlCount(1));
    }
}
