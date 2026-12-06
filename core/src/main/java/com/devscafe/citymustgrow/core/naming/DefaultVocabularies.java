package com.devscafe.citymustgrow.core.naming;

import static java.util.Map.entry;

import com.devscafe.citymustgrow.core.naming.VillageNamer.Vocabulary;
import com.devscafe.citymustgrow.core.village.Landscape;
import java.util.List;
import java.util.Map;

/** Built-in name vocabularies. Will become data-pack driven (and localisable) with the rules engine. */
final class DefaultVocabularies {

    static final Map<Landscape, Vocabulary> PORTUGUESE = Map.ofEntries(
            entry(Landscape.PLAINS, vocabulary(
                    List.of("Vale", "Campo", "Prado", "Ribeira", "Lagoa"),
                    List.of("Verde", "Grande", "Alegre", "Real", "do Sol", "dos Ventos"))),
            entry(Landscape.FOREST, vocabulary(
                    List.of("Bosque", "Carvalhal", "Mata", "Souto"),
                    List.of("Verde", "Grande", "dos Carvalhos", "do Cuco", "da Fonte"))),
            entry(Landscape.TAIGA, vocabulary(
                    List.of("Pinhal", "Abetal", "Serra", "Bosque"),
                    List.of("do Lobo", "da Névoa", "dos Pinheiros", "Grande", "do Urso"))),
            entry(Landscape.SNOWY, vocabulary(
                    List.of("Neve", "Gelo", "Geada", "Cume"),
                    List.of("do Inverno", "do Norte", "das Neves", "Eterno", "Polar"))),
            entry(Landscape.DESERT, vocabulary(
                    List.of("Areia", "Duna", "Oásis", "Poço", "Miragem"),
                    List.of("Ardente", "Grande", "Real", "do Sol", "dos Ventos", "das Areias"))),
            entry(Landscape.SAVANNA, vocabulary(
                    List.of("Acácia", "Planalto", "Savana", "Cerrado"),
                    List.of("Grande", "Ardente", "do Poente", "das Acácias", "do Leão"))),
            entry(Landscape.JUNGLE, vocabulary(
                    List.of("Selva", "Cipó", "Liana", "Mata"),
                    List.of("Verde", "Grande", "das Araras", "do Trovão", "das Orquídeas"))),
            entry(Landscape.SWAMP, vocabulary(
                    List.of("Charco", "Brejo", "Lameiro", "Juncal"),
                    List.of("da Névoa", "dos Salgueiros", "Verde", "do Sapo", "das Garças"))),
            entry(Landscape.MOUNTAIN, vocabulary(
                    List.of("Pedra", "Penha", "Rocha", "Fraga", "Serra"),
                    List.of("Alta", "Negra", "Grande", "do Trovão", "das Águias"))),
            entry(Landscape.COAST, vocabulary(
                    List.of("Porto", "Cais", "Baía", "Enseada", "Farol"),
                    List.of("Névoa", "Azul", "Real", "do Mar", "das Gaivotas"))),
            entry(Landscape.BADLANDS, vocabulary(
                    List.of("Barranco", "Arriba", "Ocre", "Canhão", "Mesa"),
                    List.of("Vermelho", "Ardente", "do Ouro", "dos Abutres", "do Poente"))),
            entry(Landscape.CHERRY, vocabulary(
                    List.of("Cerejal", "Pomar", "Flor", "Encosta"),
                    List.of("Rosa", "da Primavera", "das Pétalas", "Alegre", "das Abelhas"))));

    private DefaultVocabularies() {
    }

    private static Vocabulary vocabulary(List<String> prefixes, List<String> suffixes) {
        return new Vocabulary(prefixes, suffixes);
    }
}
