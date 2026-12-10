package com.harmonia.ui.widget;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Insets;

import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;

/**
 * A {@link FlowLayout} whose preferred size accounts for the rows it wraps onto. A plain
 * FlowLayout wraps its components when the width is short, but still asks for a single row: the
 * components that do not fit are then hidden. With WrapLayout the container grows in height and
 * every component stays visible.
 */
public class WrapLayout extends FlowLayout {

    private static final long serialVersionUID = 1L;

    public WrapLayout(int align, int hgap, int vgap) {
        super(align, hgap, vgap);
    }

    @Override
    public Dimension preferredLayoutSize(Container target) {
        return layoutSize(target, true);
    }

    /**
     * The preferred height depends on the width, which is only known once the container has been
     * laid out: if the number of rows changes, the container asks for a new layout.
     */
    @Override
    public void layoutContainer(Container target) {
        super.layoutContainer(target);
        if (target.getWidth() > 0) {
            int height = layoutSize(target, true).height;
            Object last = ((javax.swing.JComponent) target).getClientProperty(WrapLayout.class);
            if (!Integer.valueOf(height).equals(last)) {
                ((javax.swing.JComponent) target).putClientProperty(WrapLayout.class, height);
                if (height != target.getHeight()) {
                    SwingUtilities.invokeLater(target::revalidate);
                }
            }
        }
    }

    @Override
    public Dimension minimumLayoutSize(Container target) {
        Dimension d = layoutSize(target, false);
        d.width -= getHgap() + 1;
        return d;
    }

    private Dimension layoutSize(Container target, boolean preferred) {
        synchronized (target.getTreeLock()) {
            // the width available: the container's own, or its parent's if it has not been laid out yet
            int targetWidth = target.getSize().width;
            Container c = target;
            while (targetWidth == 0 && c.getParent() != null) {
                c = c.getParent();
                targetWidth = c.getSize().width;
            }
            if (targetWidth == 0) {
                targetWidth = Integer.MAX_VALUE;
            }
            Insets insets = target.getInsets();
            int maxWidth = targetWidth - (insets.left + insets.right + getHgap() * 2);

            Dimension dim = new Dimension(0, 0);
            int rowWidth = 0;
            int rowHeight = 0;
            for (Component m : target.getComponents()) {
                if (!m.isVisible()) {
                    continue;
                }
                Dimension d = preferred ? m.getPreferredSize() : m.getMinimumSize();
                if (rowWidth + d.width > maxWidth) {
                    addRow(dim, rowWidth, rowHeight);
                    rowWidth = 0;
                    rowHeight = 0;
                }
                if (rowWidth != 0) {
                    rowWidth += getHgap();
                }
                rowWidth += d.width;
                rowHeight = Math.max(rowHeight, d.height);
            }
            addRow(dim, rowWidth, rowHeight);
            dim.width += insets.left + insets.right + getHgap() * 2;
            dim.height += insets.top + insets.bottom + getVgap() * 2;

            // inside a scroll pane, do not ask for more width than the viewport
            if (SwingUtilities.getAncestorOfClass(JScrollPane.class, target) != null && target.isValid()) {
                dim.width -= getHgap() + 1;
            }
            return dim;
        }
    }

    private void addRow(Dimension dim, int rowWidth, int rowHeight) {
        dim.width = Math.max(dim.width, rowWidth);
        if (dim.height > 0) {
            dim.height += getVgap();
        }
        dim.height += rowHeight;
    }
}
