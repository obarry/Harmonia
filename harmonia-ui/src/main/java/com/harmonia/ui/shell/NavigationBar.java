package com.harmonia.ui.shell;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JToggleButton;

import com.harmonia.ui.EditorSection;
import com.harmonia.ui.theme.HarmoniaColors;

/**
 * Tab bar: one tab per {@link EditorSection}, the device actions (Get, Send, Compare, Write) and
 * the "Live edit" switch.
 */
public class NavigationBar extends JPanel {

    /** Actions on the device, at the right of the tabs. */
    public enum Action {
        CONNECT, GET, SEND, COMPARE, WRITE
    }

    private final Map<EditorSection, JToggleButton> tabs = new EnumMap<>(EditorSection.class);
    private final JToggleButton liveEdit = new JToggleButton("●  Live edit");
    /** Left indent of the tabs, to line them up with the editor area when the window is wide enough. */
    private static final int TAB_INDENT = 300;
    private final JPanel tabPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 0));
    private final JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 7));
    private boolean compactTabs;

    public NavigationBar(Consumer<EditorSection> onSection, Consumer<Action> onAction) {
        super(new BorderLayout());
        setBackground(new java.awt.Color(0x141518));
        setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, new java.awt.Color(0x0A0B0C)));

        tabPanel.setOpaque(false);
        tabPanel.setBorder(BorderFactory.createEmptyBorder(4, TAB_INDENT, 0, 0)); // aligned with the editor area
        ButtonGroup group = new ButtonGroup();
        for (EditorSection section : EditorSection.values()) {
            JToggleButton tab = new JToggleButton(section.title());
            tab.putClientProperty("JButton.buttonType", "tab");
            tab.putClientProperty("FlatLaf.style", "margin: 8,16,8,16");
            tab.setFont(tab.getFont().deriveFont(Font.PLAIN, 13f));
            tab.setFocusable(false);
            tab.addActionListener(e -> onSection.accept(section));
            group.add(tab);
            tabs.put(section, tab);
            tabPanel.add(tab);
        }

        actions.setOpaque(false);
        actions.add(actionButton("MIDI\u2026", "Connexion à l'appareil : ports, canal, clavier maître", Action.CONNECT,
                onAction));
        actions.add(actionButton("⟲ Get", "Lire le son depuis l'appareil", Action.GET, onAction));
        actions.add(actionButton("Send ⟶", "Renvoyer le dernier son lu dans le tampon d'édition de l'appareil", Action.SEND, onAction));
        actions.add(actionButton("A/B", "Comparer avec l'original (WRITE/COMPARE)", Action.COMPARE, onAction));
        JButton write = actionButton("Write", "Écrire le son dans la mémoire de l'appareil", Action.WRITE, onAction);
        write.setForeground(HarmoniaColors.WRITE);
        actions.add(write);

        liveEdit.setSelected(true);
        liveEdit.setFocusable(false);
        liveEdit.setToolTipText("Envoyer chaque modification à l'appareil en temps réel");
        liveEdit.putClientProperty("FlatLaf.style",
                "arc: 999; margin: 3,12,3,12; selectedBackground: #10261f; selectedForeground: #7fe8ae");
        actions.add(liveEdit);

        add(tabPanel, BorderLayout.WEST);
        add(actions, BorderLayout.EAST);
    }

    /**
     * On narrow windows the tabs lose their indent, then their padding, so that they never run
     * under the action buttons.
     */
    @Override
    public void doLayout() {
        int tabsWidth = 0;
        for (JToggleButton tab : tabs.values()) {
            tabsWidth += tab.getPreferredSize().width + 2;
        }
        int free = getWidth() - actions.getPreferredSize().width - tabsWidth - 8;
        boolean compact = free < 0 && !compactTabs ? true : compactTabs && free < 16 * tabs.size();
        if (compact != compactTabs) {
            compactTabs = compact;
            for (JToggleButton tab : tabs.values()) {
                tab.putClientProperty("FlatLaf.style", compact ? "margin: 8,8,8,8" : "margin: 8,16,8,16");
            }
            tabsWidth = 0;
            for (JToggleButton tab : tabs.values()) {
                tabsWidth += tab.getPreferredSize().width + 2;
            }
            free = getWidth() - actions.getPreferredSize().width - tabsWidth - 8;
        }
        int indent = Math.max(0, Math.min(TAB_INDENT, free));
        if (((javax.swing.border.EmptyBorder) tabPanel.getBorder()).getBorderInsets().left != indent) {
            tabPanel.setBorder(BorderFactory.createEmptyBorder(4, indent, 0, 0));
        }
        super.doLayout();
    }

    private static JButton actionButton(String text, String tooltip, Action action, Consumer<Action> onAction) {
        JButton b = new JButton(text);
        b.setToolTipText(tooltip);
        b.setFocusable(false);
        b.putClientProperty("FlatLaf.style", "margin: 3,10,3,10");
        b.addActionListener(e -> onAction.accept(action));
        return b;
    }

    /** Selects the tab without firing the listener (the window drives the navigation). */
    public void select(EditorSection section) {
        tabs.get(section).setSelected(true);
    }

    public boolean isLiveEdit() {
        return liveEdit.isSelected();
    }
}
