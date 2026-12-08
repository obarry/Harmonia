package com.harmonia.ui.widget;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JComponent;

import com.harmonia.ui.theme.HarmoniaColors;

/**
 * Keyboard map of the parts of a performance: a strip of the 128 MIDI notes, and for each part a
 * bar from its lowest to its highest key, so that splits and layers are seen at a glance.
 * <p>
 * Clicking a bar selects its part; dragging the start or the end of the bar changes the key
 * zone; the {@link Listener} is told at each step of the drag, so that the device follows. The
 * velocity zone is written next to the bar when it is not the full range (the bar is then paler).
 */
public class ZoneMap extends JComponent {

    /** One bar: a part and its zones. */
    public record Zone(int part, String name, int lowKey, int highKey, int lowVelocity, int highVelocity) {
    }

    /** Receives the user's actions. */
    public interface Listener {
        void partClicked(int part);

        void keyZoneChanged(int part, int lowKey, int highKey);
    }

    /** One colour per part, 1-8. */
    public static final Color[] PART_COLORS = { new Color(0x2EC4B6), new Color(0x5D9CFF), new Color(0xFFB020),
            new Color(0xE0569B), new Color(0x8BD346), new Color(0xB07CFF), new Color(0xFF7A45), new Color(0x4FD1E8) };

    private static final int KEYBOARD_HEIGHT = 16;
    private static final int ROW = 17;
    private static final int LEFT = 150;
    private static final int RIGHT = 70;
    private static final int GRAB = 5;

    private List<Zone> zones = List.of();
    private int selectedPart = -1;
    private Listener listener;
    private final List<Integer> activeNotes = new ArrayList<>();

    // drag state
    private int dragPart = -1;
    private boolean dragLow;

    public ZoneMap() {
        setOpaque(false);
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                int row = rowAt(e.getY());
                if (row < 0) {
                    return;
                }
                Zone z = zones.get(row);
                if (listener != null) {
                    listener.partClicked(z.part());
                }
                int xl = x(z.lowKey());
                int xh = x(z.highKey() + 1);
                if (Math.abs(e.getX() - xl) <= GRAB) {
                    dragPart = row;
                    dragLow = true;
                } else if (Math.abs(e.getX() - xh) <= GRAB) {
                    dragPart = row;
                    dragLow = false;
                }
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (dragPart < 0) {
                    return;
                }
                Zone z = zones.get(dragPart);
                int note = noteAt(e.getX());
                int low = z.lowKey();
                int high = z.highKey();
                if (dragLow) {
                    low = Math.min(note, high);
                } else {
                    high = Math.max(note - 1, low);
                }
                if (low != z.lowKey() || high != z.highKey()) {
                    Zone changed = new Zone(z.part(), z.name(), low, high, z.lowVelocity(), z.highVelocity());
                    List<Zone> copy = new ArrayList<>(zones);
                    copy.set(dragPart, changed);
                    zones = copy;
                    repaint();
                    if (listener != null) {
                        listener.keyZoneChanged(z.part(), low, high);
                    }
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                dragPart = -1;
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                int row = rowAt(e.getY());
                boolean edge = false;
                if (row >= 0) {
                    Zone z = zones.get(row);
                    edge = Math.abs(e.getX() - x(z.lowKey())) <= GRAB || Math.abs(e.getX() - x(z.highKey() + 1)) <= GRAB;
                }
                setCursor(Cursor.getPredefinedCursor(edge ? Cursor.E_RESIZE_CURSOR : Cursor.DEFAULT_CURSOR));
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        setToolTipText("Zones clavier des parts : cliquez une barre pour choisir la part, tirez ses extrémités "
                + "pour changer la note la plus basse ou la plus haute");
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Parts to show (the used ones), in order. */
    public void setZones(List<Zone> zones) {
        this.zones = List.copyOf(zones);
        revalidate();
        repaint();
    }

    public List<Zone> getZones() {
        return zones;
    }

    public void setSelectedPart(int part) {
        selectedPart = part;
        repaint();
    }

    /** Notes being played (master keyboard), shown on the strip. */
    public void setNoteActive(int note, boolean on) {
        if (on && !activeNotes.contains(note)) {
            activeNotes.add(note);
        } else if (!on) {
            activeNotes.remove(Integer.valueOf(note));
        }
        repaint();
    }

    // ------------------------------------------------------------------ geometry

    private int width() {
        return Math.max(128, getWidth() - LEFT - RIGHT);
    }

    /** X of the left edge of a note (0-128). */
    int x(int note) {
        return LEFT + note * width() / 128;
    }

    int noteAt(int x) {
        return Math.max(0, Math.min(128, Math.round((x - LEFT) * 128f / width())));
    }

    private int rowAt(int y) {
        int row = (y - KEYBOARD_HEIGHT - 4) / ROW;
        return y > KEYBOARD_HEIGHT + 4 && row >= 0 && row < zones.size() ? row : -1;
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(700, KEYBOARD_HEIGHT + 18 + Math.max(1, zones.size()) * ROW);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Font small = getFont().deriveFont(10f);
        g2.setFont(small);

        // keyboard strip: white and black notes, octave labels
        for (int n = 0; n < 128; n++) {
            boolean black = switch (n % 12) {
                case 1, 3, 6, 8, 10 -> true;
                default -> false;
            };
            int x0 = x(n);
            int x1 = x(n + 1);
            g2.setColor(activeNotes.contains(n) ? HarmoniaColors.ACCENT : black ? HarmoniaColors.PANEL_SUNKEN
                    : new Color(0xC9CBD0));
            g2.fillRect(x0, black ? 0 : 0, Math.max(1, x1 - x0 - (black ? 0 : 1)), black ? KEYBOARD_HEIGHT - 5
                    : KEYBOARD_HEIGHT);
        }
        g2.setColor(HarmoniaColors.TEXT_FAINT);
        for (int c = 0; c <= 120; c += 12) {
            g2.drawString("C" + (c / 12 - 1), x(c) + 1, KEYBOARD_HEIGHT + 15 + zones.size() * ROW);
        }

        int y = KEYBOARD_HEIGHT + 4;
        for (Zone z : zones) {
            Color color = PART_COLORS[(z.part() - 1) % PART_COLORS.length];
            boolean selected = z.part() == selectedPart;
            if (selected) {
                g2.setColor(HarmoniaColors.ACCENT_DARK);
                g2.fillRect(0, y, getWidth(), ROW - 1);
            }
            g2.setColor(selected ? Color.WHITE : HarmoniaColors.TEXT);
            g2.drawString("P" + z.part() + "  " + ellipsis(z.name(), 20), 4, y + ROW - 5);
            // grid of octaves
            g2.setColor(HarmoniaColors.BORDER);
            for (int c = 0; c <= 120; c += 12) {
                g2.drawLine(x(c), y, x(c), y + ROW - 2);
            }
            int x0 = x(z.lowKey());
            int x1 = x(z.highKey() + 1);
            boolean fullVelocity = z.lowVelocity() <= 1 && z.highVelocity() >= 127;
            g2.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), fullVelocity ? 200 : 120));
            g2.fillRoundRect(x0, y + 3, Math.max(3, x1 - x0), ROW - 7, 5, 5);
            if (selected) {
                g2.setColor(Color.WHITE);
                g2.setStroke(new BasicStroke(1.2f));
                g2.drawRoundRect(x0, y + 3, Math.max(3, x1 - x0), ROW - 7, 5, 5);
            }
            if (!fullVelocity) {
                g2.setColor(HarmoniaColors.TEXT_DIM);
                g2.drawString("vél " + z.lowVelocity() + "–" + z.highVelocity(), getWidth() - RIGHT + 6, y + ROW - 5);
            }
            y += ROW;
        }
        g2.dispose();
    }

    private static String ellipsis(String s, int max) {
        String t = s == null ? "" : s.trim();
        return t.length() <= max ? t : t.substring(0, max - 1) + "…";
    }
}
