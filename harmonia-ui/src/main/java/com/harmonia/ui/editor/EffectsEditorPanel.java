package com.harmonia.ui.editor;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.SwingConstants;

import com.harmonia.ui.theme.HarmoniaColors;
import com.harmonia.ui.widget.Knob;
import com.harmonia.ui.widget.SectionPanel;
import com.harmonia.ui.widget.WrapLayout;
import com.harmonia.wavestation.model.EffectParameter;
import com.harmonia.wavestation.model.Performance;
import com.harmonia.wavestation.model.PerformanceEffects;
import com.harmonia.wavestation.param.Parameter;

/**
 * Effects of the current performance: placement of the two effects (series or parallel), mix 3
 * and mix 4 with their modulation, then for each effect its type and its parameters. Every change
 * is applied to the performance and reported to the {@link Listener}, which sends it to the device
 * in real time.
 */
public class EffectsEditorPanel extends JPanel implements EditorView {

    /** Receives the changes, already applied to the performance. */
    public interface Listener {
        /** A global setting: FX_PLACEMENT, FX_MIX_3/4, FX_MOD_3/4, FX_MOD_AMT_3/4. */
        void globalChanged(Parameter parameter, int value, String text);

        /** Another effect chosen for effect 1 or 2 (FX1_PROG / FX2_PROG). */
        void effectChanged(int fx, int type);

        /** A parameter of effect 1 or 2 (sent after CURRENT_FX). */
        void effectParameterChanged(int fx, Parameter parameter, int value, String text);
    }

    private final SectionPanel section = new SectionPanel("Effets");
    private final JLabel title = new JLabel();
    private final JLabel empty = new JLabel();
    private final JPanel content = new JPanel(new BorderLayout(0, 10));
    private final JToggleButton series = new JToggleButton("Série  FX1 → FX2");
    private final JToggleButton parallel = new JToggleButton("Parallèle  FX1 ‖ FX2");
    private final Knob[] mix = new Knob[2];
    private final Knob[] modAmount = new Knob[2];
    @SuppressWarnings("unchecked")
    private final JComboBox<String>[] modSource = new JComboBox[2];
    private final EffectBlock[] blocks = { new EffectBlock(1), new EffectBlock(2) };
    private Listener listener = new Listener() {
        @Override
        public void globalChanged(Parameter parameter, int value, String text) {
        }

        @Override
        public void effectChanged(int fx, int type) {
        }

        @Override
        public void effectParameterChanged(int fx, Parameter parameter, int value, String text) {
        }
    };
    private Performance performance;
    /** True while the controls are being set from the performance: no change is reported. */
    private boolean updating;

    public EffectsEditorPanel() {
        super(new BorderLayout());
        setOpaque(false);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 18f));
        title.setForeground(Color.WHITE);

        empty.setForeground(HarmoniaColors.TEXT_DIM);
        empty.setHorizontalAlignment(SwingConstants.CENTER);
        empty.setText("<html><center>Sélectionnez une performance dans le Librarian :<br>"
                + "ses effets s'affichent ici.</center></html>");

        content.setOpaque(false);
        content.add(title, BorderLayout.NORTH);
        // natural heights, from the top: placement and mixes, then the two effects side by side
        JPanel body = new JPanel(new BorderLayout());
        body.setOpaque(false);
        body.add(createGlobal(), BorderLayout.NORTH);
        JPanel effects = new JPanel(new GridLayout(1, 2, 10, 0));
        effects.setOpaque(false);
        effects.add(blocks[0].panel);
        effects.add(blocks[1].panel);
        body.add(effects, BorderLayout.CENTER);
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(body, BorderLayout.NORTH);
        content.add(top, BorderLayout.CENTER);

        section.getContent().add(empty, BorderLayout.CENTER);
        add(section, BorderLayout.CENTER);
    }

    private JComponent createGlobal() {
        SectionPanel global = new SectionPanel("Placement et mixages");
        JPanel row = new JPanel(new WrapLayout(FlowLayout.LEFT, 12, 4));
        row.setOpaque(false);

        ButtonGroup placement = new ButtonGroup();
        JPanel buttons = new JPanel(new GridLayout(2, 1, 0, 4));
        buttons.setOpaque(false);
        for (JToggleButton b : List.of(series, parallel)) {
            b.setFocusable(false);
            b.putClientProperty("FlatLaf.style", "arc: 6; selectedBackground: #1f3b38; selectedForeground: #bff7ef");
            placement.add(b);
            buttons.add(b);
        }
        series.setToolTipText("L'effet 1 passe dans l'effet 2 (FX_PLACEMENT)");
        parallel.setToolTipText("Les deux effets traitent chacun leurs bus (FX_PLACEMENT)");
        series.addActionListener(e -> placementChanged(true));
        parallel.addActionListener(e -> placementChanged(false));
        row.add(buttons);

        for (int i = 0; i < 2; i++) {
            int m = i + 3;
            Knob level = new Knob("Mix " + m, 0, 11, 6);
            level.setFormatter(v -> effects() != null ? effects().mixName(v) : Integer.toString(v));
            level.setToolTipText("Mixage " + m + " (FX_MIX_" + m + ")");
            level.addChangeListener(e -> mixChanged(m, level.getValue()));
            mix[i] = level;

            JComboBox<String> source = new JComboBox<>(PerformanceEffects.SOURCES.toArray(String[]::new));
            source.setToolTipText("Source de modulation du mixage " + m + " (FX_MOD_" + m + ")");
            source.addActionListener(e -> modSourceChanged(m, source.getSelectedIndex()));
            modSource[i] = source;

            Knob amount = new Knob("Mod " + m, -15, 15, 0);
            amount.setToolTipText("Quantité de modulation du mixage " + m + " (FX_MOD_AMT_" + m + ")");
            amount.addChangeListener(e -> modAmountChanged(m, amount.getValue()));
            modAmount[i] = amount;

            row.add(level);
            row.add(labelled("Source mod " + m, source));
            row.add(amount);
        }
        global.getContent().add(row, BorderLayout.CENTER);
        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));
        wrap.add(global);
        return wrap;
    }

    private static JComponent labelled(String text, JComponent c) {
        JPanel box = new JPanel(new BorderLayout(0, 2));
        box.setOpaque(false);
        JLabel label = new JLabel(text);
        label.setForeground(HarmoniaColors.TEXT_DIM);
        label.setFont(label.getFont().deriveFont(11f));
        box.add(label, BorderLayout.NORTH);
        box.add(c, BorderLayout.CENTER);
        return box;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    @Override
    public JComponent component() {
        return this;
    }

    /**
     * Shows the effects of a performance (null: back to the empty state). The editor changes this
     * performance directly: give it the same copy as the performance editor.
     */
    public void showPerformance(String reference, Performance perf) {
        this.performance = perf;
        section.getContent().removeAll();
        if (perf == null) {
            section.getContent().add(empty, BorderLayout.CENTER);
        } else {
            title.setText(reference + "  " + perf.getName());
            refresh();
            section.getContent().add(content, BorderLayout.CENTER);
        }
        section.revalidate();
        section.repaint();
    }

    private PerformanceEffects effects() {
        return performance == null ? null : performance.getEffects();
    }

    /** Sets every control from the performance. */
    private void refresh() {
        PerformanceEffects fx = effects();
        if (fx == null) {
            return;
        }
        updating = true;
        try {
            (fx.isSeries() ? series : parallel).setSelected(true);
            for (int i = 0; i < 2; i++) {
                mix[i].setValue(fx.mix(i + 3));
                mix[i].repaint();
                modSource[i].setSelectedIndex(fx.modSource(i + 3));
                modAmount[i].setValue(fx.modAmount(i + 3));
            }
            blocks[0].show(fx);
            blocks[1].show(fx);
        } finally {
            updating = false;
        }
    }

    /** Applies a change to the performance's effects. */
    private PerformanceEffects edit(java.util.function.Consumer<PerformanceEffects> change) {
        PerformanceEffects fx = effects();
        change.accept(fx);
        performance.setEffects(fx);
        return fx;
    }

    private void placementChanged(boolean isSeries) {
        if (updating || performance == null || effects().isSeries() == isSeries) {
            return;
        }
        edit(fx -> fx.setSeries(isSeries));
        mix[0].repaint();     // the mix names change: dry/wet in series, left/right in parallel
        mix[1].repaint();
        listener.globalChanged(Parameter.FX_PLACEMENT, isSeries ? 1 : 0, isSeries ? "Série" : "Parallèle");
    }

    private void mixChanged(int m, int value) {
        if (updating || performance == null || effects().mix(m) == value) {
            return;
        }
        PerformanceEffects fx = edit(f -> f.setMix(m, value));
        listener.globalChanged(m == 3 ? Parameter.FX_MIX_3 : Parameter.FX_MIX_4, value, fx.mixName(value));
    }

    private void modSourceChanged(int m, int source) {
        if (updating || performance == null || source < 0 || effects().modSource(m) == source) {
            return;
        }
        edit(f -> f.setModSource(m, source));
        listener.globalChanged(m == 3 ? Parameter.FX_MOD_3 : Parameter.FX_MOD_4, source,
                PerformanceEffects.SOURCES.get(source));
    }

    private void modAmountChanged(int m, int amount) {
        if (updating || performance == null || effects().modAmount(m) == amount) {
            return;
        }
        edit(f -> f.setModAmount(m, amount));
        listener.globalChanged(m == 3 ? Parameter.FX_MOD_AMT_3 : Parameter.FX_MOD_AMT_4, amount,
                (amount > 0 ? "+" : "") + amount);
    }

    // ------------------------------------------------------------------ for tests

    /** Chooses an effect as the user would. */
    void chooseEffect(int fx, int type) {
        blocks[fx - 1].type.setSelectedIndex(type);
    }

    /** Changes a parameter of an effect as the user would. */
    void editParameter(int fx, int index, int value) {
        JComponent c = blocks[fx - 1].controls.get(index);
        if (c instanceof Knob k) {
            k.setValue(value);
        } else if (c instanceof JComboBox<?> combo) {
            EffectParameter p = effects().parameters(fx).get(index);
            combo.setSelectedIndex(value - p.min());
        }
    }

    int controlCount(int fx) {
        return blocks[fx - 1].controls.size();
    }

    void setPlacement(boolean isSeries) {
        (isSeries ? series : parallel).doClick();
    }

    void setMix(int m, int value) {
        mix[m - 3].setValue(value);
    }

    /** Type and parameters of one effect. */
    private final class EffectBlock {
        final int fx;
        final SectionPanel panel;
        final JComboBox<String> type = new JComboBox<>(PerformanceEffects.EFFECTS.toArray(String[]::new));
        final JPanel params = new JPanel(new WrapLayout(FlowLayout.LEFT, 10, 4));
        final java.util.List<JComponent> controls = new java.util.ArrayList<>();
        final JLabel none = new JLabel("Pas d'effet");

        EffectBlock(int fx) {
            this.fx = fx;
            panel = new SectionPanel("Effet " + fx);
            type.setMaximumRowCount(20);
            type.setToolTipText("Effet " + fx + " (FX" + fx + "_PROG) : en changeant d'effet, ses réglages prennent "
                    + "les valeurs d'usine de l'effet");
            type.addActionListener(e -> typeChanged(type.getSelectedIndex()));
            params.setOpaque(false);
            none.setForeground(HarmoniaColors.TEXT_FAINT);
            JPanel head = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
            head.setOpaque(false);
            head.add(type);
            JPanel inner = new JPanel(new BorderLayout(0, 8));
            inner.setOpaque(false);
            inner.add(head, BorderLayout.NORTH);
            inner.add(params, BorderLayout.CENTER);
            panel.getContent().add(inner, BorderLayout.CENTER);
        }

        /** Builds the controls of the current effect and sets their values. */
        void show(PerformanceEffects fx) {
            type.setSelectedIndex(fx.effect(this.fx));
            params.removeAll();
            controls.clear();
            List<EffectParameter> list = fx.parameters(this.fx);
            int[] values = fx.values(this.fx);
            if (list.isEmpty()) {
                params.add(none);
            }
            for (int i = 0; i < list.size(); i++) {
                EffectParameter p = list.get(i);
                int index = i;
                Parameter live = fx.liveParameter(this.fx, i);
                JComponent c;
                if (p.isChoice()) {
                    JComboBox<String> combo = new JComboBox<>();
                    for (int v = p.min(); v <= p.max(); v++) {
                        combo.addItem(p.format(v));
                    }
                    combo.setSelectedIndex(p.clamp(values[i]) - p.min());
                    combo.addActionListener(e -> parameterChanged(index, p.min() + combo.getSelectedIndex()));
                    combo.setToolTipText(p.name() + " (" + live.officialName() + ")");
                    c = labelled(p.name(), combo);
                    controls.add(combo);
                } else {
                    Knob k = new Knob(p.name(), p.min(), p.max(), p.clamp(values[i]));
                    k.setValue(p.clamp(values[i]));
                    k.setFormatter(p::format);
                    k.setToolTipText(p.name() + " (" + live.officialName() + ")");
                    k.addChangeListener(e -> parameterChanged(index, k.getValue()));
                    c = k;
                    controls.add(k);
                }
                params.add(c);
            }
            params.revalidate();
            params.repaint();
        }

        private void typeChanged(int newType) {
            if (updating || performance == null || newType < 0 || effects().effect(fx) == newType) {
                return;
            }
            PerformanceEffects changed = edit(f -> f.setEffect(fx, newType));
            updating = true;
            try {
                show(changed);
            } finally {
                updating = false;
            }
            listener.effectChanged(fx, newType);
        }

        private void parameterChanged(int index, int value) {
            if (updating || performance == null) {
                return;
            }
            PerformanceEffects current = effects();
            if (current.value(fx, index) == value) {
                return;
            }
            PerformanceEffects changed = edit(f -> f.setValue(fx, index, value));
            EffectParameter p = changed.parameters(fx).get(index);
            listener.effectParameterChanged(fx, changed.liveParameter(fx, index), value,
                    p.name() + ":" + p.format(value));
        }
    }
}
