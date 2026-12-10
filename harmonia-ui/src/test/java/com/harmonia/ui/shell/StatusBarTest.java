package com.harmonia.ui.shell;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class StatusBarTest {

    @Test
    void latestActivityIsShownUntilItEnds() {
        StatusBar bar = new StatusBar();
        assertEquals("", bar.activityText());
        bar.startActivity("sync", "Lecture du SR : RAM1");
        bar.startActivity("read", "Lecture du patch RAM2:03");
        assertEquals("Lecture du patch RAM2:03", bar.activityText());
        bar.startActivity("sync", "Lecture du SR : RAM2");
        assertEquals("Lecture du SR : RAM2", bar.activityText());
        bar.endActivity("sync");
        assertEquals("Lecture du patch RAM2:03", bar.activityText());
        bar.endActivity("read");
        assertEquals("", bar.activityText());
    }

    @Test
    void warningIsShownAndCleared() {
        StatusBar bar = new StatusBar();
        int[] clicks = new int[1];
        bar.setWarning("Param désactivé", "tip", () -> clicks[0]++);
        assertEquals("\u26A0 Param désactivé", bar.warningText());
        bar.setWarning(null, null, null);
        assertEquals(null, bar.warningText());
    }
}
