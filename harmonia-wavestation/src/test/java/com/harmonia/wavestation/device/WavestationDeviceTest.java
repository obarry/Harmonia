package com.harmonia.wavestation.device;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.harmonia.midi.DeviceIdentity;
import com.harmonia.midi.MidiSendQueue;
import com.harmonia.midi.SysexRequests;
import com.harmonia.wavestation.param.Parameter;
import com.harmonia.wavestation.sysex.MessageType;
import com.harmonia.wavestation.sysex.TestDumps;
import com.harmonia.wavestation.sysex.WavestationBank;
import com.harmonia.wavestation.sysex.WavestationSysex;

/** Talks to a simulated device: the test plays the role of the Wavestation SR. */
class WavestationDeviceTest {

    private final List<byte[]> sent = Collections.synchronizedList(new ArrayList<>());
    private final MidiSendQueue queue = new MidiSendQueue(sent::add, 0);
    private final SysexRequests requests = new SysexRequests();
    private final WavestationDevice device = new WavestationDevice(queue, requests, 0);

    @AfterEach
    void close() {
        queue.close();
    }

    private static byte[] status(MessageType type) {
        return WavestationSysex.message(0, type);
    }

    @Test
    void requestPatchSendsTheRequestAndReturnsTheDump() throws Exception {
        CompletableFuture<byte[]> f = device.requestPatch(WavestationBank.RAM1, 12);
        assertTrue(queue.awaitEmpty(1000));
        assertArrayEquals(WavestationSysex.patchRequest(0, WavestationBank.RAM1, 12), sent.get(0));

        device.onSysex(TestDumps.patch(0, WavestationBank.RAM1, 11)); // not the one we asked for
        byte[] answer = TestDumps.patch(0, WavestationBank.RAM1, 12);
        assertTrue(device.onSysex(answer));
        assertArrayEquals(answer, f.get(1, TimeUnit.SECONDS));
    }

    @Test
    void corruptedAnswerFailsTheRequest() {
        CompletableFuture<byte[]> f = device.requestPatch(WavestationBank.RAM2, 0);
        byte[] answer = TestDumps.patch(0, WavestationBank.RAM2, 0);
        answer[50] ^= 0x01;
        device.onSysex(answer);
        ExecutionException e = assertThrows(ExecutionException.class, () -> f.get(1, TimeUnit.SECONDS));
        assertInstanceOf(WavestationDevice.DeviceException.class, e.getCause());
    }

    @Test
    void sendDumpRewritesTheChannelAndWaitsForTheAcknowledgement() throws Exception {
        device.setChannel(4);
        byte[] dump = TestDumps.patch(0, WavestationBank.RAM1, 3);
        CompletableFuture<Void> f = device.sendDump(dump);
        assertTrue(queue.awaitEmpty(2000));
        assertEquals(0x34, sent.get(0)[2]);
        device.onSysex(WavestationSysex.message(4, MessageType.DATA_LOAD_COMPLETE));
        f.get(1, TimeUnit.SECONDS);
    }

    @Test
    void dataLoadErrorFailsTheDump() {
        CompletableFuture<Void> f = device.sendDump(TestDumps.patch(0, WavestationBank.RAM1, 3));
        device.onSysex(status(MessageType.DATA_LOAD_ERROR));
        ExecutionException e = assertThrows(ExecutionException.class, () -> f.get(1, TimeUnit.SECONDS));
        assertInstanceOf(WavestationDevice.DeviceException.class, e.getCause());
    }

    @Test
    void writeToRomIsRefusedWithoutSendingAnything() throws Exception {
        CompletableFuture<WavestationDevice.WriteAck> f = device.writePatch(WavestationBank.ROM4, 0);
        assertTrue(f.isCompletedExceptionally());
        Thread.sleep(50);
        assertEquals(0, sent.size());
    }

    @Test
    void writeWaitsForWriteComplete() throws Exception {
        CompletableFuture<WavestationDevice.WriteAck> f = device.writePatch(WavestationBank.RAM1, 5);
        device.onSysex(status(MessageType.WRITE_COMPLETE));
        assertEquals(WavestationDevice.WriteAck.CONFIRMED, f.get(1, TimeUnit.SECONDS));
        assertTrue(queue.awaitEmpty(2000));
        assertArrayEquals(WavestationSysex.patchWrite(0, WavestationBank.RAM1, 5), sent.get(0));
    }

    @Test
    void writeWithoutAnswerIsNotAnError() throws Exception {
        CompletableFuture<WavestationDevice.WriteAck> f = device.writePerformance(WavestationBank.RAM2, 7);
        assertEquals(WavestationDevice.WriteAck.NO_ANSWER,
                f.get(WavestationDevice.WRITE_ACK_TIMEOUT_MS + 1000, TimeUnit.MILLISECONDS));
    }

    @Test
    void writeErrorFails() {
        CompletableFuture<WavestationDevice.WriteAck> f = device.writePatch(WavestationBank.RAM1, 5);
        device.onSysex(status(MessageType.WRITE_ERROR));
        ExecutionException e = assertThrows(ExecutionException.class, () -> f.get(1, TimeUnit.SECONDS));
        assertInstanceOf(WavestationDevice.DeviceException.class, e.getCause());
    }

    @Test
    void identifyFindsTheSr() throws Exception {
        CompletableFuture<DeviceIdentity> f = device.identify();
        byte[] reply = { (byte) 0xF0, 0x7E, 0x02, 0x06, 0x02, 0x42, 0x28, 0x00, 0x02, 0x00, 0x05, 0x00, 0x01, 0x00,
                (byte) 0xF7 };
        device.onSysex(reply);
        DeviceIdentity id = f.get(1, TimeUnit.SECONDS);
        assertEquals(2, id.channel());
        assertEquals(WavestationSysex.MEMBER_SR, id.member());
    }

    @Test
    void parameterChangesAreSentWithTheDeviceChannel() throws Exception {
        device.setChannel(1);
        device.setParameter(93, 72);
        assertTrue(queue.awaitEmpty(1000));
        assertArrayEquals(WavestationSysex.parameterChange(1, 93, "+72"), sent.get(0));
    }

    @Test
    void selectPerformanceSendsBankSelectAndProgramChange() throws Exception {
        device.setChannel(2);
        device.selectPerformance(WavestationBank.ROM4, 12);
        assertTrue(queue.awaitEmpty(2000));
        assertArrayEquals(new byte[] { (byte) 0xB2, 0x00, 0x00 }, sent.get(0));
        assertArrayEquals(new byte[] { (byte) 0xB2, 0x20, 0x02 }, sent.get(1));
        assertArrayEquals(new byte[] { (byte) 0xC2, 62 }, sent.get(2));
    }

    @Test
    void answerTimeoutsFollowTheDumpSize() {
        assertEquals(2 * 9545 + WavestationDevice.ANSWER_MARGIN_MS,
                WavestationDevice.timeoutFor(MessageType.PATCH_BANK_DUMP));
        assertEquals(WavestationDevice.DEFAULT_TIMEOUT_MS, WavestationDevice.timeoutFor(MessageType.SYSTEM_SETUP_DUMP));
    }

    /** "56=+2" for a parameter change: number and value text. */
    private static String param(byte[] m) {
        int number = m[5] | m[6] << 7;
        StringBuilder text = new StringBuilder();
        for (int i = 7; m[i] != 0; i++) {
            text.append(m[i] == 0x7F ? ' ' : (char) m[i]);
        }
        return number + "=" + text;
    }

    @Test
    void partParametersSelectThePartFirstAndOnlyWhenItChanges() throws Exception {
        device.setPartParameter(1, Parameter.PART_VOLUME, 50);
        device.setPartParameter(1, Parameter.PART_TRANSPOSE, -12);
        device.setPartParameter(2, Parameter.PART_VOLUME, 60);
        device.setPartParameter(2, Parameter.FILTER_MOD_CUTOFF, 0);
        assertTrue(queue.awaitEmpty(1000));
        List<String> params = sent.stream().map(WavestationDeviceTest::param).toList();
        assertEquals(List.of("56=+1", "61=+50", "67=-12", "56=+2", "61=+60", "93=0"), params);
    }

    @Test
    void waveParametersSelectPartAndWave() throws Exception {
        device.setWaveParameter(3, 1, Parameter.WAVE_LEVEL, 80);
        device.setWaveParameter(3, 1, Parameter.WAVE_TUNE_FINE, -5);
        device.setWaveParameter(3, 2, Parameter.WAVE_LEVEL, 70);
        assertTrue(queue.awaitEmpty(1000));
        List<String> params = sent.stream().map(WavestationDeviceTest::param).toList();
        assertEquals(List.of("56=+3", "79=+1", "413=+80", "415=-5", "79=+2", "413=+70"), params);
    }

    @Test
    void contextIsSentAgainAfterAPerformanceChange() throws Exception {
        device.setPartParameter(1, Parameter.PART_VOLUME, 50);
        device.selectPerformance(WavestationBank.RAM1, 0);
        device.setPartParameter(1, Parameter.PART_VOLUME, 40);
        assertTrue(queue.awaitEmpty(2000));
        List<String> params = sent.stream().filter(m -> (m[0] & 0xFF) == 0xF0).map(WavestationDeviceTest::param)
                .toList();
        assertEquals(List.of("56=+1", "61=+50", "56=+1", "61=+40"), params);
    }

    @Test
    void scopeIsChecked() {
        assertThrows(IllegalArgumentException.class, () -> device.setPartParameter(1, Parameter.MASTER_TUNE, 0));
        assertThrows(IllegalArgumentException.class, () -> device.setParameter(Parameter.PART_VOLUME, 0));
        assertThrows(IllegalArgumentException.class, () -> device.setPartParameter(9, Parameter.PART_VOLUME, 0));
        assertThrows(IllegalArgumentException.class, () -> device.setPartParameter(1, Parameter.PART_PATCH_NAME, 0));
    }

    @Test
    void performanceNameIsSentAsText() throws Exception {
        device.setPerformanceName("Ski Jam");
        assertTrue(queue.awaitEmpty(1000));
        assertEquals("3=Ski Jam", param(sent.get(0)));
    }

    @Test
    void effectParametersSelectTheEffectFirst() throws Exception {
        device.setEffectParameter(2, Parameter.FX_PARAM2, -5);
        device.setEffectParameter(2, Parameter.FX_UPARAM3, 40);
        device.setEffectParameter(1, Parameter.FX_PARAM2, 7);
        device.setParameter(Parameter.FX_MIX_3, 6);
        assertTrue(queue.awaitEmpty(1000));
        List<String> params = sent.stream().map(WavestationDeviceTest::param).toList();
        assertEquals(List.of("266=+2", "318=-5", "305=+40", "266=+1", "318=+7", "260=+6"), params);
        assertThrows(IllegalArgumentException.class, () -> device.setEffectParameter(3, Parameter.FX_PARAM2, 0));
        assertThrows(IllegalArgumentException.class, () -> device.setEffectParameter(1, Parameter.FX_MIX_3, 0));
    }
}
