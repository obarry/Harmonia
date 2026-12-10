package com.harmonia.devicetest.scenarios;

import com.harmonia.devicetest.DeviceTest;
import com.harmonia.devicetest.TestContext;
import com.harmonia.wavestation.model.Dumps;
import com.harmonia.wavestation.model.SystemSetup;

/**
 * T12: the System Setup dump and the {@code system} structure (appendix 4, 5.8): basic channel,
 * and the values of MIDI › Param, so that Harmonia can warn when the SR ignores parameter changes.
 */
public class T12SystemSetup implements DeviceTest {

    @Override
    public String id() {
        return "T12";
    }

    @Override
    public String title() {
        return "Réglages système (MIDI › Param)";
    }

    @Override
    public String purpose() {
        return "Lit les réglages système du SR, vérifie le canal de base et relève la valeur de MIDI › Param pour "
                + "chacun de ses choix (Harmonia avertit quand Param est désactivé).";
    }

    @Override
    public void run(TestContext ctx) {
        SystemSetup setup = read(ctx, "lecture des réglages système");
        if (setup == null) {
            return;
        }
        ctx.check("le canal de base lu (" + (setup.getMidiBase() + 1) + ") est celui de la connexion ("
                + (ctx.device().getChannel() + 1) + ")", setup.getMidiBase() == ctx.device().getChannel());

        ctx.console().step("Sur le SR : MIDI/GLOBAL › page MIDI. Nous allons relever la valeur de Param pour chacun "
                + "de ses choix. Notez son réglage actuel pour le remettre à la fin.");
        StringBuilder table = new StringBuilder("Choix affiché par le SR    param_enable\n");
        while (true) {
            String shown = ctx.console().text("Choix de Param affiché sur le SR (Entrée quand tous ont été relevés) :");
            if (shown.isEmpty()) {
                break;
            }
            SystemSetup s = read(ctx, "lecture avec Param = " + shown);
            if (s != null) {
                table.append(String.format("%-26s %d%n", shown, s.getParamEnable()));
                ctx.console().info("  param_enable = " + s.getParamEnable());
            }
            ctx.console().step("Choisissez maintenant un autre réglage de Param sur le SR.");
        }
        ctx.show(table.toString());
        ctx.ask("Pour « Disabled », la valeur relevée est-elle 0 (et différente de 0 pour les autres choix) ?");
        ctx.console().step("Remettez Param sur le réglage de réception et d'émission.");
    }

    private SystemSetup read(TestContext ctx, String what) {
        byte[] dump = ctx.await(ctx.device().requestSystemSetup(), what);
        if (dump == null) {
            return null;
        }
        ctx.saveDump(id() + "-system.syx", dump, "réglages système (" + dump.length + " octets)");
        SystemSetup setup = Dumps.decodeSystemSetup(dump);
        ctx.entry().note(what + " : " + setup);
        return setup;
    }
}
