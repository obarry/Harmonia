package com.harmonia.ui.widget;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Rectangle;

import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.Scrollable;

/**
 * Holds an editor so that it fills the space it is given when there is enough room, and scrolls
 * vertically when there is not (small screens): no control is ever out of reach. The width always
 * follows the window; there is no horizontal scrolling.
 */
public final class ScrollableArea extends JPanel implements Scrollable {

    private static final long serialVersionUID = 1L;

    private ScrollableArea(Component content) {
        super(new BorderLayout());
        setOpaque(false);
        add(content, BorderLayout.CENTER);
    }

    /** A scroll pane, without border or background, showing the component as described above. */
    public static JScrollPane wrap(Component content) {
        JScrollPane scroll = new JScrollPane(new ScrollableArea(content), JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        return scroll;
    }

    @Override
    public Dimension getPreferredScrollableViewportSize() {
        return getPreferredSize();
    }

    @Override
    public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
        return 24;
    }

    @Override
    public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
        return Math.max(24, visibleRect.height - 48);
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return true;
    }

    /** Stretched to the viewport when it is tall enough; otherwise kept at its preferred height. */
    @Override
    public boolean getScrollableTracksViewportHeight() {
        Container parent = getParent();
        return parent instanceof JViewport viewport && viewport.getHeight() >= getPreferredSize().height;
    }
}
