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
import com.harmonia.wavestation.model.Patch;
import com.harmonia.wavestation.model.Performance;
import com.harmonia.wavestation.sysex.MessageType;
import com.harmonia.wavestation.sysex.WavestationBank;
import com.harmonia.wavestation.sysex.WavestationSysex;

/** Writing a performance through its bank, with a simulated SR that stores bank dumps. */
class WritePerformanceTest {

    private List<Performance> memory = new ArrayList<>(LibraryStoreTest.performances("Mem "));
    private List<Patch> patchMemory = new ArrayList<>(LibraryStoreTest.patches("Pat "));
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
            case PATCH_BANK_REQUEST -> Dumps.encodePatchBank(patchMemory, 0, bank);
            case PATCH_REQUEST -> Dumps.encodePatch(patchMemory.get(m[6]), 0, bank, m[6]);
            case PATCH_BANK_DUMP -> {
                patchMemory = new ArrayList<>(Dumps.decodePatchBank(m));
                yield WavestationSysex.message(0, MessageType.DATA_LOAD_COMPLETE);
            }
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

    @Test
    void aPatchIsWrittenWithItsComputedValues() throws Exception {
        device = new WavestationDevice(queue, new SysexRequests(), 0);
        Patch edited = new Patch(patchMemory.get(4).toBytes());
        edited.setName("Edited patch");
        edited.setMixPoint(1, 100, -50);          // moved point: the slopes must follow
        boolean verified = library.writePatch(device, WavestationBank.RAM2, 4, edited).get(15, TimeUnit.SECONDS);
        assertTrue(verified);
        assertEquals(List.of("PATCH_BANK_REQUEST", "PATCH_BANK_DUMP", "PATCH_REQUEST"), received);
        Patch stored = patchMemory.get(4);
        assertEquals("Edited patch", stored.getName());
        assertEquals(100, stored.getMixAc(1));
        assertTrue(stored.struct().get("Mix_XSlope1") != 0, "slope recomputed");
        assertEquals("Pat 5", patchMemory.get(5).getName());
    }
}
