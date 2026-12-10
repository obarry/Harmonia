package com.harmonia.devicetest.scenarios;

import com.harmonia.devicetest.Console;
import com.harmonia.devicetest.DeviceTest;
import com.harmonia.devicetest.TestContext;
import com.harmonia.devicetest.TestReport;
import com.harmonia.wavestation.model.Dumps;
import com.harmonia.wavestation.model.Performance;
import com.harmonia.wavestation.sysex.WavestationBank;

/**
 * T08 (writes to memory): a performance written through its bank, as Harmonia's Write does. The SR
 * ignores the Write command for a single sound (earlier runs of this test), but stores bank dumps.
 * The whole bank is saved first and sent back at the end.
 */
public class T08WritePatch implements DeviceTest {

    private static final String TEST_NAME = "HARMONIA TEST";

    @Override
    public String id() {
        return "T08";
    }

    @Override
    public String title() {
        return "Écriture d'une performance en mémoire (modifie la RAM)";
    }

    @Override
    public String purpose() {
        return "Sauvegarde une banque RAM de performances, écrit une copie renommée « " + TEST_NAME + " » par envoi "
                + "de la banque (comme Write dans Harmonia), la relit, puis renvoie la banque d'origine.";
    }

    @Override
    public void run(TestContext ctx) {
        ctx.console().step("Ce test écrit dans la mémoire du SR. Memory Protect doit être sur OFF "
                + "(MIDI/GLOBAL › GLOBAL).");
        if (ctx.console().yesNo("Continuer ?") != Console.Answer.YES) {
            ctx.entry().force(TestReport.Status.SKIPPED);
            return;
        }
        String slot = ctx.console().text("Emplacement de performance sans importance (banque RAM:numéro)", "RAM3:49");
        String[] ref = slot.split(":");
        WavestationBank bank = WavestationBank.fromLabel(ref[0].trim().toUpperCase()).orElse(WavestationBank.RAM3);
        int number = Integer.parseInt(ref.length > 1 ? ref[1].trim() : "49");
        if (!bank.isWritable()) {
            ctx.check(bank.label() + " est une banque ROM : écriture impossible", false);
            return;
        }
        String label = bank.label() + ":" + String.format("%02d", number);

        byte[] backup = ctx.await(ctx.device().requestPerformanceBank(bank), "sauvegarde de la banque " + bank.label());
        if (backup == null) {
            return;
        }
        ctx.saveDump(id() + "-backup-" + bank.label() + "-performances.syx", backup,
                "sauvegarde de la banque de performances");
        Performance original = Dumps.decodePerformanceBank(backup).get(number);
        String originalName = original.getName().trim();
        Performance copy = new Performance(original.toBytes());
        copy.setName(TEST_NAME);

        Boolean verified = ctx.await(ctx.library().writePerformance(ctx.device(), bank, number, copy),
                "écriture de " + label + " par la banque (lecture, envoi, relecture)");
        if (verified != null) {
            ctx.check("la performance relue en " + label + " est identique à celle écrite", verified);
            ctx.device().selectPerformance(bank, number);
            ctx.ask("Le SR joue-t-il maintenant la performance " + label + " nommée « " + TEST_NAME + " » ?");
        }

        ctx.console().info("  Restauration de la banque d'origine…");
        if (ctx.succeeds(ctx.device().sendDump(backup), "renvoi de la banque " + bank.label() + " d'origine")) {
            byte[] restored = ctx.await(ctx.device().requestPerformance(bank, number), "relecture après restauration");
            if (restored != null) {
                ctx.check("l'original « " + originalName + " » est restauré",
                        originalName.equals(Dumps.decodePerformance(restored).getName().trim()));
            }
        } else {
            ctx.console().info("  La sauvegarde de la banque est dans le rapport : renvoyez-la au SR.");
        }
    }
}
