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
        assertFalse(setup.isParamReceived());
        assertEquals(4, setup.getMidiBase());
        setup.setParamEnable(SystemSetup.PARAM_TRANSMIT);       // transmits only: still ignores what it receives
        assertFalse(setup.isParamReceived());
        setup.setParamEnable(SystemSetup.PARAM_RECEIVE);
        assertTrue(setup.isParamReceived());
        setup.setParamEnable(SystemSetup.PARAM_RECEIVE_AND_TRANSMIT);
        assertTrue(setup.isParamReceived());
        assertEquals(3, setup.toBytes()[10]);
        assertEquals("RECV&TRANS", SystemSetup.paramName(3));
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
