package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import java.util.List;
import java.util.Objects;

/**
 * Names for the people of a village: a given name and a family name ("Inês Ferreira").
 *
 * <p>Deterministic for a given random state. Children take a family name from their parents, so
 * only newcomers draw one.
 */
public final class PersonNamer {

    private static final List<String> GIVEN = List.of(
            "Afonso", "Alice", "Amélia", "André", "Ana", "Artur", "Beatriz", "Bernardo", "Benedita", "Carlos",
            "Carolina", "Catarina", "Clara", "Diogo", "Duarte", "Eduardo", "Elisa", "Filipa", "Francisco", "Gaspar",
            "Gonçalo", "Graça", "Helena", "Henrique", "Inês", "Isabel", "Joana", "João", "Jorge", "Leonor",
            "Lourenço", "Luísa", "Madalena", "Manuel", "Margarida", "Maria", "Mariana", "Martim", "Matilde", "Miguel",
            "Nuno", "Pedro", "Rafael", "Raquel", "Rita", "Rodrigo", "Rosa", "Salvador", "Sancho", "Simão",
            "Sofia", "Teresa", "Tiago", "Tomás", "Urraca", "Vasco", "Vicente", "Violante");

    private static final List<String> FAMILY = List.of(
            "Almeida", "Alves", "Antunes", "Barbosa", "Barros", "Batista", "Cabral", "Cardoso", "Carvalho", "Castro",
            "Coelho", "Correia", "Costa", "Cruz", "Dias", "Esteves", "Faria", "Fernandes", "Ferreira", "Fonseca",
            "Freitas", "Gaspar", "Gomes", "Gonçalves", "Guerreiro", "Leite", "Lopes", "Macedo", "Machado", "Magalhães",
            "Marques", "Martins", "Matos", "Melo", "Mendes", "Monteiro", "Moreira", "Moura", "Neves", "Nogueira",
            "Nunes", "Oliveira", "Pacheco", "Pereira", "Pimenta", "Pinto", "Ramos", "Reis", "Ribeiro", "Rocha",
            "Rodrigues", "Santos", "Silva", "Soares", "Sousa", "Tavares", "Teixeira", "Valente", "Vieira", "Xavier");

    private final List<String> given;
    private final List<String> family;

    public PersonNamer(List<String> given, List<String> family) {
        this.given = List.copyOf(Objects.requireNonNull(given, "given"));
        this.family = List.copyOf(Objects.requireNonNull(family, "family"));
        if (this.given.isEmpty() || this.family.isEmpty()) {
            throw new IllegalArgumentException("a person namer needs given and family names");
        }
    }

    public static PersonNamer defaults() {
        return new PersonNamer(GIVEN, FAMILY);
    }

    public String given(SimRandom random) {
        return given.get(random.nextInt(given.size()));
    }

    public String family(SimRandom random) {
        return family.get(random.nextInt(family.size()));
    }
}
