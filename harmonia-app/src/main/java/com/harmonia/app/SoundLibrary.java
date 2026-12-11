package com.harmonia.app;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import com.harmonia.wavestation.device.WavestationDevice;
import com.harmonia.wavestation.model.Dumps;
import com.harmonia.wavestation.model.Patch;
import com.harmonia.wavestation.model.PatchDerived;
import com.harmonia.wavestation.model.Performance;
import com.harmonia.wavestation.model.WaveSequenceBank;
import com.harmonia.wavestation.sysex.MessageType;
import com.harmonia.wavestation.sysex.WavestationBank;
import com.harmonia.wavestation.sysex.WavestationSysex;

/**
 * The sounds read from the device, bank by bank: performances, patches and wave sequences.
 * <p>
 * A bank can be read at once ({@link #readBank}: three dumps, about 20 seconds at MIDI speed),
 * or sound by sound when needed ({@link #loadPatch}, {@link #loadPerformance}). Listeners are told
 * which bank changed; they are called on MIDI threads.
 */
public class SoundLibrary {

    private final Map<WavestationBank, Performance[]> performances = new EnumMap<>(WavestationBank.class);
    private final Map<WavestationBank, Patch[]> patches = new EnumMap<>(WavestationBank.class);
    private final Map<WavestationBank, WaveSequenceBank> waveSequences = new EnumMap<>(WavestationBank.class);
    private final List<Consumer<WavestationBank>> listeners = new CopyOnWriteArrayList<>();

    /** Called with the bank whose content changed. */
    public void addListener(Consumer<WavestationBank> l) {
        listeners.add(l);
    }

    public synchronized Optional<Performance> performance(WavestationBank bank, int number) {
        Performance[] list = performances.get(bank);
        return list == null ? Optional.empty() : Optional.ofNullable(list[number]);
    }

    public synchronized Optional<Patch> patch(WavestationBank bank, int number) {
        Patch[] list = patches.get(bank);
        return list == null ? Optional.empty() : Optional.ofNullable(list[number]);
    }

    public synchronized Optional<WaveSequenceBank> waveSequences(WavestationBank bank) {
        return Optional.ofNullable(waveSequences.get(bank));
    }

    /** Performance names of a bank, null where unknown; empty if nothing is known. */
    public synchronized Optional<List<String>> performanceNames(WavestationBank bank) {
        Performance[] list = performances.get(bank);
        return list == null ? Optional.empty()
                : Optional.of(Arrays.stream(list).map(p -> p == null ? null : p.getName()).toList());
    }

    public synchronized Optional<List<String>> patchNames(WavestationBank bank) {
        Patch[] list = patches.get(bank);
        return list == null ? Optional.empty()
                : Optional.of(Arrays.stream(list).map(p -> p == null ? null : p.getName()).toList());
    }

    public synchronized Optional<List<String>> waveSequenceNames(WavestationBank bank) {
        return Optional.ofNullable(waveSequences.get(bank)).map(WaveSequenceBank::getNames);
    }

    // ------------------------------------------------------------------ filling

    public void putPerformances(WavestationBank bank, List<Performance> list) {
        synchronized (this) {
            performances.put(bank, list.toArray(new Performance[WavestationBank.PERFORMANCES]));
        }
        fire(bank);
    }

    public void putPatches(WavestationBank bank, List<Patch> list) {
        synchronized (this) {
            patches.put(bank, list.toArray(new Patch[WavestationBank.PATCHES]));
        }
        fire(bank);
    }

    public void putWaveSequences(WavestationBank bank, WaveSequenceBank sequences) {
        synchronized (this) {
            waveSequences.put(bank, sequences);
        }
        fire(bank);
    }

    public void putPatch(WavestationBank bank, int number, Patch patch) {
        synchronized (this) {
            patches.computeIfAbsent(bank, b -> new Patch[WavestationBank.PATCHES])[number] = patch;
        }
        fire(bank);
    }

    public void putPerformance(WavestationBank bank, int number, Performance performance) {
        synchronized (this) {
            performances.computeIfAbsent(bank, b -> new Performance[WavestationBank.PERFORMANCES])[number] = performance;
        }
        fire(bank);
    }

    private void fire(WavestationBank bank) {
        listeners.forEach(l -> l.accept(bank));
    }

    /** True if the performances, patches and wave sequences of the bank are all known. */
    public synchronized boolean isComplete(WavestationBank bank) {
        return full(performances.get(bank)) && full(patches.get(bank)) && waveSequences.containsKey(bank);
    }

    /** True if something is known about the bank. */
    public synchronized boolean hasAny(WavestationBank bank) {
        return performances.containsKey(bank) || patches.containsKey(bank) || waveSequences.containsKey(bank);
    }

    private static boolean full(Object[] list) {
        return list != null && Arrays.stream(list).allMatch(e -> e != null);
    }

    // ------------------------------------------------------------------ .syx export / import

    /**
     * Everything known about a bank as SysEx messages (a .syx file): a bank dump for each kind
     * that is complete, single dumps otherwise. Sending the file to the device restores the bank.
     */
    public synchronized byte[] exportBank(WavestationBank bank) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Performance[] perfs = performances.get(bank);
        if (full(perfs)) {
            out.writeBytes(Dumps.encodePerformanceBank(Arrays.asList(perfs), 0, bank));
        } else if (perfs != null) {
            for (int i = 0; i < perfs.length; i++) {
                if (perfs[i] != null) {
                    out.writeBytes(Dumps.encodePerformance(perfs[i], 0, bank, i));
                }
            }
        }
        Patch[] list = patches.get(bank);
        if (full(list)) {
            out.writeBytes(Dumps.encodePatchBank(Arrays.asList(list), 0, bank));
        } else if (list != null) {
            for (int i = 0; i < list.length; i++) {
                if (list[i] != null) {
                    out.writeBytes(Dumps.encodePatch(list[i], 0, bank, i));
                }
            }
        }
        WaveSequenceBank ws = waveSequences.get(bank);
        if (ws != null) {
            out.writeBytes(Dumps.encodeWaveSequenceBank(ws, 0, bank));
        }
        return out.toByteArray();
    }

    /**
     * Reads the Wavestation dumps contained in SysEx data (a .syx file): bank dumps and single
     * dumps of patches and performances. Invalid or unknown messages are ignored.
     *
     * @return the number of dumps imported
     */
    public int importSyx(byte[] data) {
        int count = 0;
        for (byte[] m : splitSysex(data)) {
            if (!WavestationSysex.isValidDump(m)) {
                continue;
            }
            Optional<MessageType> type = WavestationSysex.type(m);
            Optional<WavestationBank> bank = WavestationSysex.bank(m);
            if (type.isEmpty() || bank.isEmpty()) {
                continue;
            }
            WavestationBank b = bank.get();
            try {
                switch (type.get()) {
                    case PERFORMANCE_BANK_DUMP -> putPerformances(b, Dumps.decodePerformanceBank(m));
                    case PATCH_BANK_DUMP -> putPatches(b, Dumps.decodePatchBank(m));
                    case WAVE_SEQUENCE_BANK_DUMP -> putWaveSequences(b, Dumps.decodeWaveSequenceBank(m));
                    case PERFORMANCE_DUMP -> putPerformance(b, WavestationSysex.number(m), Dumps.decodePerformance(m));
                    case PATCH_DUMP -> putPatch(b, WavestationSysex.number(m), Dumps.decodePatch(m));
                    default -> {
                        continue;
                    }
                }
                count++;
            } catch (RuntimeException e) {
                // a damaged message: ignored, the bank will be read again from the device
            }
        }
        return count;
    }

    /** Splits a byte stream into the SysEx messages it contains (F0 ... F7). */
    static List<byte[]> splitSysex(byte[] data) {
        List<byte[]> messages = new ArrayList<>();
        int start = -1;
        for (int i = 0; i < data.length; i++) {
            int b = data[i] & 0xFF;
            if (b == 0xF0) {
                start = i;
            } else if (b == 0xF7 && start >= 0) {
                messages.add(Arrays.copyOfRange(data, start, i + 1));
                start = -1;
            }
        }
        return messages;
    }

    // ------------------------------------------------------------------ reading from the device

    /** Reads the performances, patches and wave sequences of a bank, one dump after the other. */
    public CompletableFuture<Void> readBank(WavestationDevice device, WavestationBank bank) {
        return device.requestPerformanceBank(bank)
                .thenAccept(dump -> putPerformances(bank, Dumps.decodePerformanceBank(dump)))
                .thenCompose(v -> device.requestPatchBank(bank))
                .thenAccept(dump -> putPatches(bank, Dumps.decodePatchBank(dump)))
                .thenCompose(v -> device.requestWaveSequenceBank(bank))
                .thenAccept(dump -> putWaveSequences(bank, Dumps.decodeWaveSequenceBank(dump)));
    }

    /**
     * Writes a performance into the memory of the device, through its whole bank: the SR does not
     * store a single performance or patch sent with a Write command (tests T08, Edisyn), but it
     * stores a bank dump. To change nothing else, the bank is first read again from the device;
     * the performance replaces its slot, the bank is sent back, and the slot is read again to check.
     *
     * @return true if the performance read back is identical to the one written; fails with a
     *         {@link BankNotStoredException} if the SR does not acknowledge the bank (Memory Protect)
     */
    public CompletableFuture<Boolean> writePerformance(WavestationDevice device, WavestationBank bank, int number,
            Performance performance) {
        if (!bank.isWritable()) {
            return CompletableFuture.failedFuture(
                    new WavestationDevice.DeviceException(bank.label() + " is a ROM bank"));
        }
        byte[] wanted = performance.toBytes();
        return device.requestPerformanceBank(bank).thenCompose(dump -> {
            List<Performance> list = new ArrayList<>(Dumps.decodePerformanceBank(dump));
            list.set(number, new Performance(wanted.clone()));
            return stored(device.sendDump(Dumps.encodePerformanceBank(list, device.getChannel(), bank)), bank)
                    .thenApply(v -> list);
        }).thenCompose(list -> device.requestPerformance(bank, number).thenApply(d -> {
            Performance read = Dumps.decodePerformance(d);
            list.set(number, read);
            putPerformances(bank, list);
            return Arrays.equals(wanted, read.toBytes());
        }));
    }

    /**
     * Writes a patch into the memory of the device through its whole bank, like
     * {@link #writePerformance}. The values the device computes (mix envelope slopes, LFO fade-in)
     * are recomputed first.
     */
    public CompletableFuture<Boolean> writePatch(WavestationDevice device, WavestationBank bank, int number,
            Patch patch) {
        if (!bank.isWritable()) {
            return CompletableFuture.failedFuture(
                    new WavestationDevice.DeviceException(bank.label() + " is a ROM bank"));
        }
        Patch copy = new Patch(patch.toBytes());
        PatchDerived.recompute(copy.struct());
        byte[] wanted = copy.toBytes();
        return device.requestPatchBank(bank).thenCompose(dump -> {
            List<Patch> list = new ArrayList<>(Dumps.decodePatchBank(dump));
            list.set(number, new Patch(wanted.clone()));
            return stored(device.sendDump(Dumps.encodePatchBank(list, device.getChannel(), bank)), bank)
                    .thenApply(v -> list);
        }).thenCompose(list -> device.requestPatch(bank, number).thenApply(d -> {
            Patch read = Dumps.decodePatch(d);
            list.set(number, read);
            putPatches(bank, list);
            return Arrays.equals(wanted, read.toBytes());
        }));
    }

    /** A bank sent without acknowledgement was not stored: reported as such. */
    private static CompletableFuture<Void> stored(CompletableFuture<Void> sent, WavestationBank bank) {
        return sent.exceptionallyCompose(error -> {
            Throwable cause = error instanceof java.util.concurrent.CompletionException && error.getCause() != null
                    ? error.getCause() : error;
            if (cause instanceof java.util.concurrent.TimeoutException) {
                return CompletableFuture.failedFuture(new BankNotStoredException(
                        "the SR did not acknowledge bank " + bank.label() + " (Memory Protect on?)", cause));
            }
            return CompletableFuture.failedFuture(cause);
        });
    }

    /** The patch from the library, or read from the device (and kept) if unknown. */
    public CompletableFuture<Patch> loadPatch(WavestationDevice device, WavestationBank bank, int number) {
        Optional<Patch> known = patch(bank, number);
        if (known.isPresent()) {
            return CompletableFuture.completedFuture(known.get());
        }
        return device.requestPatch(bank, number).thenApply(dump -> {
            Patch p = Dumps.decodePatch(dump);
            putPatch(bank, number, p);
            return p;
        });
    }

    /** The performance from the library, or read from the device (and kept) if unknown. */
    public CompletableFuture<Performance> loadPerformance(WavestationDevice device, WavestationBank bank, int number) {
        Optional<Performance> known = performance(bank, number);
        if (known.isPresent()) {
            return CompletableFuture.completedFuture(known.get());
        }
        return device.requestPerformance(bank, number).thenApply(dump -> {
            Performance p = Dumps.decodePerformance(dump);
            putPerformance(bank, number, p);
            return p;
        });
    }
}
