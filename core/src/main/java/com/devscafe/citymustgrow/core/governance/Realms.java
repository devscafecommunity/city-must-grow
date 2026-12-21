package com.devscafe.citymustgrow.core.governance;

import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

/**
 * The realms of the world: every royal village and its reign. It answers who governs a village
 * ({@link Governors}): its king if it has one; else its elected mayor, once there are elections.
 */
public final class Realms implements Governors {

    private final Map<VillageId, Reign> reigns = new TreeMap<>();

    public Realms() {
    }

    public Realms(List<Reign> saved) {
        saved.forEach(this::put);
    }

    @Override
    public Ruler ruler(VillageId village) {
        return reign(village).map(Reign::ruler).orElseGet(() -> electedMayor(village));
    }

    @Override
    public boolean governs(UUID player, VillageId village) {
        return reign(village).filter(reign -> reign.king().equals(player)).isPresent() || mayor(player, village);
    }

    /**
     * The village's elected mayor. // WAVE2-ELEICOES: elections are on the roadmap (decision
     * villagers-oficios-e-governacao §7, fatia 5); until then no village has a mayor.
     */
    private static Ruler electedMayor(VillageId village) {
        return Ruler.NONE;
    }

    /** Whether {@code player} is the village's elected mayor. // WAVE2-ELEICOES: never, until there are elections. */
    private static boolean mayor(UUID player, VillageId village) {
        return false;
    }

    public Optional<Reign> reign(VillageId village) {
        return Optional.ofNullable(reigns.get(village));
    }

    /** Puts {@code reign} in force (a coronation, or the reign after a day). */
    public void put(Reign reign) {
        reigns.put(reign.village(), reign);
    }

    /** The village has no king any more (a revolt threw him out, the village is gone). */
    public void end(VillageId village) {
        reigns.remove(village);
    }

    /** Every reign, by village. */
    public List<Reign> all() {
        return List.copyOf(reigns.values());
    }

    /** The villages {@code player} is king of. */
    public List<Reign> of(UUID player) {
        return reigns.values().stream().filter(reign -> reign.king().equals(player)).toList();
    }
}
