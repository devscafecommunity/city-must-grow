package com.devscafe.citymustgrow.common.apprentice;

import com.devscafe.citymustgrow.core.apprentice.Chapter;
import com.devscafe.citymustgrow.core.apprentice.Craft;
import com.devscafe.citymustgrow.core.apprentice.Goal;
import com.devscafe.citymustgrow.core.apprentice.Rank;
import com.devscafe.citymustgrow.core.apprentice.Scales;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/** A craft's path as a document to read without the game: every chapter with its lines in both languages and its real thresholds. */
final class PathDocument {

    private PathDocument() {
    }

    private static String conditions(Goal goal) {
        var parts = new ArrayList<String>();
        goal.is().forEach((word, value) -> parts.add(word + " = " + value));
        goal.min().forEach((number, place) -> parts.add(number + " ≥ " + Scales.name(number, place)));
        goal.max().forEach((number, place) -> parts.add(number + " ≤ " + Scales.name(number, place)));
        return "`" + goal.event() + "`: " + String.join(", ", parts) + (goal.count() > 1 ? " (×" + goal.count() + ")" : "")
                + (goal.ordered() ? " (só depois dos anteriores)" : "");
    }

    private static void line(StringBuilder out, String label, Craft craft, String rest, JsonObject portuguese, JsonObject english) {
        String key = craft.key(rest);
        out.append("- **").append(label).append("** (`").append(rest).append("`)\n");
        out.append("  - pt: ").append(portuguese.get(key).getAsString()).append("\n");
        out.append("  - en: ").append(english.get(key).getAsString()).append("\n");
    }

    private static void goals(StringBuilder out, String heading, List<Goal> goals, String kind, Craft craft, Chapter chapter,
                              JsonObject portuguese, JsonObject english) {
        if (goals.isEmpty()) {
            return;
        }
        out.append("\n").append(heading).append("\n\n");
        for (var goal : goals) {
            String key = craft.key(chapter.id() + "." + kind + "." + goal.id());
            out.append("- `").append(goal.id()).append("`: ").append(conditions(goal)).append("\n");
            out.append("  - pt: ").append(portuguese.get(key).getAsString()).append("\n");
            out.append("  - en: ").append(english.get(key).getAsString()).append("\n");
        }
    }

    static String of(Craft craft, JsonObject portuguese, JsonObject english) {
        var out = new StringBuilder();
        out.append("# ").append(portuguese.get(craft.key("path")).getAsString()).append(" (gerado)\n\n");
        out.append("> Gerado por `ShippedApprenticeshipsTest` a partir de `apprenticeship/").append(craft.id())
                .append(".json` e dos ficheiros de língua. Não editar à mão: `APPRENTICE_DOC=1 ./gradlew :common:test --tests")
                .append(" '*ShippedApprenticeshipsTest*'` volta a escrevê-lo, e o teste falha quando fica desatualizado.\n\n");
        out.append("- Mestre: quem tem o ofício `").append(craft.profession()).append("`\n");
        out.append("- Livro entregue ao ser aceite: `").append(craft.book()).append("`\n");
        out.append("- Reputação mínima na vila: ").append(craft.minStanding()).append("\n");
        out.append("- Abandonar: ").append(craft.abandonDays()).append(" dias sem que nenhum mestre te aceite, -")
                .append(craft.abandonStanding()).append(" de reputação na vila do mestre\n\n");
        out.append("## Falas gerais do mestre\n\n");
        for (var rest : List.of("offer", "taken_on", "taken_back", "new_master", "colleague", "refuse.bound", "refuse.anothers",
                "refuse.too_soon", "refuse.unwelcome", "not_yet", "taken", "not_this", "late", "abandon_ask", "stay", "abandon", "book_again", "book_poor", "greet.journeyman", "greet.master", "sell.offer", "sell.sold", "sell.no_demand",
                "sell.no_coin", "sell.not_wanted")) {
            line(out, rest, craft, rest, portuguese, english);
        }
        if (craft.id().equals(com.devscafe.citymustgrow.core.apprentice.SmithsCraft.ID)) {
            out.append("\n## O que o grau dá\n\n");
            out.append("| Grau | Guarnições na bancada | Preço nas bancas dos ferreiros | O arsenal compra-lhe armas |\n|---|---|---|---|\n");
            for (var rank : List.of(Rank.APPRENTICE, Rank.JOURNEYMAN, Rank.MASTER)) {
                out.append("| ").append(rank.key()).append(" | ").append(com.devscafe.citymustgrow.core.apprentice.SmithsCraft.fittings(rank))
                        .append(" | ").append(com.devscafe.citymustgrow.core.apprentice.SmithsCraft.price(100, rank)).append("% | ")
                        .append(rank.atLeast(Rank.JOURNEYMAN) ? "sim" : "não").append(" |\n");
            }
            out.append("\nO arsenal paga, do tesouro da vila: ").append(com.devscafe.citymustgrow.core.apprentice.SmithsCraft.POLE_WORTH)
                    .append(" esmeraldas por uma arma de haste comum de ferro, ")
                    .append(com.devscafe.citymustgrow.core.apprentice.SmithsCraft.WHOLE_WORTH)
                    .append(" por uma arma de quatro peças; ×").append(com.devscafe.citymustgrow.core.apprentice.SmithsCraft.STEEL_WORTH)
                    .append(" em aço ou melhor; ×2 equilibrada, ×3 temperada, ×4 obra-prima. Nada abaixo de comum.\n");
        }
        for (int index = 0; index < craft.chapters().size(); index++) {
            var chapter = craft.chapters().get(index);
            String at = chapter.id() + ".";
            out.append("\n## ").append(index + 1).append(". ").append(portuguese.get(craft.key(at + "title")).getAsString())
                    .append(" / ").append(english.get(craft.key(at + "title")).getAsString()).append("\n\n");
            out.append("- Grau em que se faz: ").append(craft.rankAt(index).key());
            if (chapter.grants() != Rank.NONE) {
                out.append("; ao terminar: **").append(chapter.grants().key()).append("**");
            }
            out.append("\n- Capítulo do livro: `").append(chapter.guide()).append("`\n");
            if (chapter.days() > 0) {
                out.append("- Prazo: ").append(chapter.days()).append(" dias (passado o prazo, recomeça)\n");
            }
            var reward = chapter.reward();
            out.append("- Recompensa: ").append(reward.emeralds()).append(" esmeraldas, ").append(reward.standing())
                    .append(" de reputação").append(reward.items().isEmpty() ? "" : ", " + reward.items()).append("\n");
            line(out, "O mestre pede", craft, at + "brief", portuguese, english);
            line(out, "O mestre fecha", craft, at + "done", portuguese, english);
            goals(out, "Objetivos:", chapter.goals(), "goal", craft, chapter, portuguese, english);
            if (!chapter.otherwise().isEmpty()) {
                out.append("\nPrecisa de `").append(chapter.needs()).append("`; se o mundo não o tiver:\n\n");
                line(out, "O mestre pede em vez disso", craft, at + "otherwise", portuguese, english);
                line(out, "O outro mestre diz", craft, at + chapter.needs(), portuguese, english);
                goals(out, "Objetivos alternativos:", chapter.otherwise(), "goal", craft, chapter, portuguese, english);
            }
            goals(out, "Reparos do mestre (uma vez cada, nunca obrigatórios):", chapter.remarks(), "remark", craft, chapter,
                    portuguese, english);
            chapter.choice().ifPresent(choice -> {
                out.append("\nEscolha:\n\n");
                line(out, "O mestre pergunta", craft, at + "choose", portuguese, english);
                for (var option : choice.options()) {
                    out.append("- `").append(option.id()).append("`: conduta ").append(option.conduct()).append(", ")
                            .append(option.emeralds()).append(" esmeraldas, ").append(option.standing()).append(" de reputação\n");
                    out.append("  - pt: ").append(portuguese.get(craft.key(at + "choice." + option.id())).getAsString()).append(" → ")
                            .append(portuguese.get(craft.key(at + "chose." + option.id())).getAsString()).append("\n");
                    out.append("  - en: ").append(english.get(craft.key(at + "choice." + option.id())).getAsString()).append(" → ")
                            .append(english.get(craft.key(at + "chose." + option.id())).getAsString()).append("\n");
                }
            });
        }
        return out.toString();
    }
}
