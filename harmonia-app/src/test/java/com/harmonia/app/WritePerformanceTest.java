package com.harmonia.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.harmonia.midi.MidiSendQueue;
import com.harmonia.midi.SysexRequests;
import com.harmonia.wavestation.device.WavestationDevice;
import com.harmonia.wavestation.model.Dumps;
import com.harmonia.wavestation.model.Performance;
import com.harmonia.wavestation.sysex.MessageType;
import com.harmonia.wavestation.sysex.WavestationBank;
import com.harmonia.wavestation.sysex.WavestationSysex;

/** Writing a performance through its bank, with a simulated SR that stores bank dumps. */
class WritePerformanceTest {

    private List<Performance> memory = new ArrayList<>(LibraryStoreTest.performances("Mem "));
    private final List<String> received = new ArrayList<>();
    private WavestationDevice device;
    private final MidiSendQueue queue = new MidiSendQueue(this::answer, 0);
    private final SoundLibrary library = new SoundLibrary();

    @AfterEach
    void close() {
        queue.close();
    }

    private void answer(byte[] m) {
        MessageType type = WavestationSysex.type(m).orElseThrow();
        received.add(type.name());
        WavestationBank bank = WavestationBank.fromSysex(m[5] & 0x7F).orElse(WavestationBank.RAM1);
        byte[] reply = switch (type) {
            case PERFORMANCE_BANK_REQUEST -> Dumps.encodePerformanceBank(memory, 0, bank);
            case PERFORMANCE_REQUEST -> Dumps.encodePerformance(memory.get(m[6]), 0, bank, m[6]);
            case PERFORMANCE_BANK_DUMP -> {
                memory = new ArrayList<>(Dumps.decodePerformanceBank(m));    // the SR stores the bank
                yield WavestationSysex.message(0, MessageType.DATA_LOAD_COMPLETE);
            }
            default -> null;
        };
        if (reply != null) {
            Thread.startVirtualThread(() -> device.onSysex(reply));
        }
    }

    @Test
    void theBankIsReadWrittenAndChecked() throws Exception {
        device = new WavestationDevice(queue, new SysexRequests(), 0);
        Performance edited = new Performance(memory.get(7).toBytes());
        edited.setName("Edited");
        boolean verified = library.writePerformance(device, WavestationBank.RAM3, 7, edited).get(10, TimeUnit.SECONDS);
        assertTrue(verified);
        assertEquals(List.of("PERFORMANCE_BANK_REQUEST", "PERFORMANCE_BANK_DUMP", "PERFORMANCE_REQUEST"), received);
        assertEquals("Edited", memory.get(7).getName());
        assertEquals("Mem 8", memory.get(8).getName());                 // the rest of the bank is unchanged
        assertEquals("Edited", library.performance(WavestationBank.RAM3, 7).orElseThrow().getName());
        assertTrue(library.isComplete(WavestationBank.RAM3) || library.performanceNames(WavestationBank.RAM3).isPresent());
    }

    @Test
    void romBanksAreRefused() {
        device = new WavestationDevice(queue, new SysexRequests(), 0);
        ExecutionException e = org.junit.jupiter.api.Assertions.assertThrows(ExecutionException.class,
                () -> library.writePerformance(device, WavestationBank.ROM4, 0, memory.get(0)).get(1, TimeUnit.SECONDS));
        assertTrue(e.getCause() instanceof WavestationDevice.DeviceException);
        assertTrue(received.isEmpty());
    }
}
