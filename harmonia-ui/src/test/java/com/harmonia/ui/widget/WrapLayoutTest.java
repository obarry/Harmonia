package com.harmonia.ui.widget;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.awt.FlowLayout;

import javax.swing.JPanel;
import javax.swing.JScrollPane;

import org.junit.jupiter.api.Test;

class WrapLayoutTest {

    private static JPanel row(int count) {
        JPanel panel = new JPanel(new WrapLayout(FlowLayout.LEFT, 0, 0));
        for (int i = 0; i < count; i++) {
            JPanel box = new JPanel();
            box.setPreferredSize(new Dimension(100, 20));
            panel.add(box);
        }
        return panel;
    }

    @Test
    void preferredHeightCountsTheWrappedRows() {
        JPanel panel = row(6);
        panel.setSize(1000, 10);
        assertEquals(20, panel.getPreferredSize().height);     // one row
        panel.setSize(250, 10);
        assertEquals(60, panel.getPreferredSize().height);     // 2 per row: three rows
    }

    @Test
    void scrollableAreaStretchesOnlyWhenThereIsRoom() {
        JPanel content = new JPanel();
        content.setPreferredSize(new Dimension(400, 500));
        JScrollPane scroll = ScrollableArea.wrap(content);
        ScrollableArea area = (ScrollableArea) scroll.getViewport().getView();
        scroll.getViewport().setSize(400, 800);
        assertTrue(area.getScrollableTracksViewportHeight());
        scroll.getViewport().setSize(400, 300);
        assertFalse(area.getScrollableTracksViewportHeight());
        assertTrue(area.getScrollableTracksViewportWidth());
    }
}
