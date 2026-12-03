package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.core.port.GameClock;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.Objects;

/** Use case: register a new village, starting its simulation at the current game time. */
public final class VillageFounder {

    private final VillageRepository repository;
    private final GameClock clock;
    private final long worldSeed;

    public VillageFounder(VillageRepository repository, GameClock clock, long worldSeed) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.worldSeed = worldSeed;
    }

    public Village found(VillageId id, VillageSite site, String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("village name must not be blank");
        }
        if (repository.find(id).isPresent()) {
            throw new IllegalStateException("village already exists: " + id);
        }
        var village = Village.found(id, site, name.strip(), worldSeed, clock.gameTime());
        repository.save(village);
        return village;
    }
}
