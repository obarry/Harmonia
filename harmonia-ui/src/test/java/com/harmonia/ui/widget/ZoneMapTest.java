package com.harmonia.ui.widget;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ZoneMapTest {

    @Test
    void notesAndPositionsMatch() {
        ZoneMap map = new ZoneMap();
        map.setSize(150 + 512 + 70, 100);     // 4 pixels per note
        assertEquals(150, map.x(0));
        assertEquals(150 + 4 * 60, map.x(60));
        assertEquals(60, map.noteAt(map.x(60)));
        assertEquals(0, map.noteAt(10));
        assertEquals(128, map.noteAt(5000));
    }
}
