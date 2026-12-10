package com.harmonia.devicetest.scenarios;

import java.util.List;

import com.harmonia.devicetest.DeviceTest;
import com.harmonia.devicetest.TestContext;
import com.harmonia.wavestation.param.Parameter;

/**
 * T11: part parameters sent in real time, after selecting the part with CURRENT_PART. Checks the
 * numbering of CURRENT_PART (1-8 as on the device, or 0-7) and of CURRENT_WAVE (0-3 or 1-4).
 */
public class T11PartParameters implements DeviceTest {

    @Override
    public String id() {
        return "T11";
    }

    @Override
    public String title() {
        return "Paramètres d'une part (CURRENT_PART)";
    }

    @Override
    public String purpose() {
        return "Change le niveau et la transposition d'une part précise en envoyant d'abord CURRENT_PART, "
                + "comme l'éditeur de performance de Harmonia, et vérifie la numérotation des parts et des ondes.";
    }

    @Override
    public void run(TestContext ctx) throws InterruptedException {
        ctx.console().step("Sur le SR : MIDI/GLOBAL › page MIDI, Param sur RECEIVE ou RECV & TRANS.");
        ctx.console().step("Choisissez une performance qui a au moins 2 parts (par exemple une performance en split "
                + "ou en layer), puis allez sur la page EDIT PERF qui montre les niveaux (LEVEL) des parts.");
        ctx.console().waitEnter("Prêt");

        ctx.device().forgetEditContext();
        ctx.device().setPartParameter(2, Parameter.PART_VOLUME, 20);
        Thread.sleep(400);
        List<String> options = List.of("La part 1", "La part 2", "La part 3", "Aucune", "Je ne sais pas");
        int changed = ctx.console().choose("Niveau 20 envoyé après CURRENT_PART = 2. Quelle part a maintenant "
                + "le niveau 20 ?", options, 1);
        ctx.entry().note("CURRENT_PART = 2, PART_VOLUME = 20 → " + options.get(changed));
        switch (changed) {
            case 1 -> ctx.check("CURRENT_PART est numéroté 1-8, comme sur l'appareil", true);
            case 2 -> ctx.check("CURRENT_PART est numéroté 0-7 (Harmonia doit envoyer part - 1)", false);
            case 3 -> ctx.check("Le SR applique PART_VOLUME après CURRENT_PART", false);
            default -> ctx.entry().note("Numérotation de CURRENT_PART non déterminée");
        }
        if (changed == 0) {
            ctx.check("Le SR applique CURRENT_PART (seule la part courante a changé)", false);
        }

        ctx.device().setPartParameter(1, Parameter.PART_TRANSPOSE, 12);
        Thread.sleep(400);
        ctx.ask("Transposition +12 envoyée à la part 1 : la part 1 joue-t-elle une octave plus haut "
                + "(et la page TRANSPOSE de la part 1 affiche-t-elle +12) ?");
        ctx.device().setPartParameter(1, Parameter.PART_TRANSPOSE, 0);

        ctx.console().step("Ouvrez maintenant le patch de la part 1 (EDIT). Il doit avoir 4 ondes (page PATCH : "
                + "structure à 4 ondes) ; sinon choisissez d'abord une performance dont la part 1 joue un patch à 4 "
                + "ondes. Puis allez sur la page WAVES.");
        ctx.console().waitEnter("Prêt");
        // a different level for each value of CURRENT_WAVE: the levels read on the SR give the numbering
        int[] levels = { 11, 22, 33, 44 };
        for (int w = 0; w < 4; w++) {
            ctx.device().setWaveParameter(1, w, Parameter.WAVE_LEVEL, levels[w]);
        }
        Thread.sleep(600);
        String read = ctx.console().text("Avec haut / bas, lisez le niveau (LEVEL) des ondes A, B, C et D, et tapez-les "
                + "dans cet ordre séparés par des espaces (ex. 11 22 33 44) :");
        String[] values = read.trim().split("[\\s,;]+");
        StringBuilder map = new StringBuilder("CURRENT_WAVE → onde\n");
        boolean expected = values.length == 4;
        for (int w = 0; w < 4; w++) {
            String found = "?";
            for (int k = 0; k < values.length && k < 4; k++) {
                if (values[k].equals(Integer.toString(levels[w]))) {
                    found = Character.toString('A' + k);
                }
            }
            map.append(w).append(" → ").append(found).append('\n');
            expected &= found.equals(Character.toString('A' + w));
        }
        ctx.show(map.toString());
        ctx.entry().note("Niveaux lus A B C D : " + read);
        ctx.check("CURRENT_WAVE 0, 1, 2, 3 = ondes A, B, C, D (numérotation utilisée par Harmonia)", expected);
        ctx.console().step("Ces changements ne sont que dans le tampon d'édition : rechargez la performance "
                + "sans écrire pour retrouver l'original.");
    }
}
