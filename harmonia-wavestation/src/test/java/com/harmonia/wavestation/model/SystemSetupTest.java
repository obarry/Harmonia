package com.harmonia.wavestation.model;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.harmonia.wavestation.sysex.MessageType;
import com.harmonia.wavestation.sysex.WavestationSysex;

class SystemSetupTest {

    @Test
    void structureSizes() {
        assertEquals(34, Layouts.SYSTEM.size());
        assertEquals(20, Layouts.SYSTEM_EXT.size());
        assertEquals(9, Layouts.SYSTEM_EXT_SR.size());
    }

    @Test
    void paramEnableIsTheEleventhByte() {
        byte[] data = new byte[34];
        data[7] = 4;              // midi_base: channel 5
        data[10] = 0;             // param_enable: disabled
        SystemSetup setup = new SystemSetup(data);
        assertFalse(setup.isParamEnabled());
        assertEquals(4, setup.getMidiBase());
        setup.setParamEnable(1);
        assertTrue(setup.isParamEnabled());
        assertEquals(1, setup.toBytes()[10]);
    }

    @Test
    void dumpRoundTripKeepsTheBytesAfterTheSystemStructure() {
        byte[] data = new byte[34 + 20 + 9];
        for (int i = 0; i < data.length; i++) {
            data[i] = (byte) (i % 7);
        }
        byte[] dump = Dumps.encodeSystemSetup(new SystemSetup(data), 2);
        assertTrue(WavestationSysex.isType(dump, MessageType.SYSTEM_SETUP_DUMP));
        assertTrue(WavestationSysex.isValidDump(dump));
        assertEquals(5 + 2 * data.length + 2, dump.length);
        SystemSetup decoded = Dumps.decodeSystemSetup(dump);
        assertArrayEquals(data, decoded.toBytes());
        assertEquals(data[10], decoded.getParamEnable());
    }
}
