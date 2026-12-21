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

    /**
     * The given names of {@link #GIVEN} that are women's: a person is drawn as a man or a woman by
     * their name, so the face they wear never disagrees with it.
     */
    private static final java.util.Set<String> WOMEN = java.util.Set.of(
            "Alice", "Amélia", "Ana", "Beatriz", "Benedita", "Carolina", "Catarina", "Clara", "Elisa", "Filipa", "Graça",
            "Helena", "Inês", "Isabel", "Joana", "Leonor", "Luísa", "Madalena", "Margarida", "Maria", "Mariana", "Matilde",
            "Raquel", "Rita", "Rosa", "Sofia", "Teresa", "Urraca", "Violante");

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

    /** Whether {@code given} is a woman's name: one of the women's given names, or else ending in "a". */
    public static boolean feminine(String given) {
        return WOMEN.contains(given) || !GIVEN.contains(given) && given.endsWith("a");
    }

    /** The given names, men's and women's, in the order they are drawn from (tests). */
    static List<String> givenNames() {
        return GIVEN;
    }

    public String given(SimRandom random) {
        return given.get(random.nextInt(given.size()));
    }

    public String family(SimRandom random) {
        return family.get(random.nextInt(family.size()));
    }
}
