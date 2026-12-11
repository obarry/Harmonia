package com.harmonia.wavestation.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PatchDerivedTest {

    @Test
    void slopesFollowThePointsAndTheTimes() {
        Patch p = new Patch(new Struct(Layouts.PATCH));
        for (int i = 0; i < 5; i++) {
            p.setMixPoint(i, 0, 0);
        }
        p.struct().set("Mix_Rate1", 9);           // RATE_TAB[9] = 10
        p.setMixPoint(1, 100, -50);
        PatchDerived.recompute(p.struct());
        assertEquals(10, p.struct().get("Mix_Count1"));
        assertEquals(10, p.struct().get("Mix_Count1B"));
        assertEquals(0x1000000 * 100 / 10, p.struct().get("Mix_XSlope1"));
        assertEquals(-(0x1000000 * 50 / 10), p.struct().get("Mix_YSlope1"));
        assertEquals(-(0x1000000 * 100 / p.struct().get("Mix_Count2")), p.struct().get("Mix_XSlope2"));
    }

    @Test
    void aCountThatFitsItsTimeIsKept() {
        Patch p = new Patch(new Struct(Layouts.PATCH));
        p.struct().set("Mix_Rate2", 10);          // RATE_TAB[10] = 11; the SR sometimes stores 12
        p.struct().set("Mix_Count2", 12);
        PatchDerived.recompute(p.struct());
        assertEquals(12, p.struct().get("Mix_Count2"));
        p.struct().set("Mix_Count2", 40);
        PatchDerived.recompute(p.struct());
        assertEquals(11, p.struct().get("Mix_Count2"));
    }

    @Test
    void lfoIncrements() {
        Patch p = new Patch(new Struct(Layouts.PATCH));
        p.struct().set("B.Lfo1_Amt", 127);
        p.struct().set("B.Lfo1_Fade", 0);
        p.struct().set("C.Lfo2_Amt", 50);
        p.struct().set("C.Lfo2_Fade", 4);         // RATE_TAB[4] = 5
        PatchDerived.recompute(p.struct());
        assertEquals(0x7FFFFF, p.struct().get("B.Lfo1_Inc"));
        assertEquals((int) (0x7FFFFFL * 50 / (5 * 127)), p.struct().get("C.Lfo2_Inc"));
    }
}
