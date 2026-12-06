package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Farming: harvest ripe crops one by one (the fields replant them in place), then sow the bare
 * hydrated farmland with seeds from the village's stock ({@link Seeds}, R1.11).
 */
public final class CropHarvesting implements WorkSource {

    private final Fields fields;
    private final Optional<Seeds> seeds;

    public CropHarvesting(Fields fields) {
        this(fields, Optional.empty());
    }

    public CropHarvesting(Fields fields, Optional<Seeds> seeds) {
        this.fields = fields;
        this.seeds = seeds;
    }

    @Override
    public Stream<Worksite> worksitesNear(Position around, int radius) {
        Stream<Worksite> ripe = fields.ripeCropsNear(around, radius).map(CropSite::new);
        if (seeds.filter(Seeds::any).isEmpty()) {
            return ripe;
        }
        return Stream.concat(ripe, Stream.of(around).flatMap(center -> fields.bareFarmlandNear(center, radius))
                .map(SowingSite::new));
    }

    private final class CropSite implements Worksite {

        private final Position crop;
        private boolean harvested;

        CropSite(Position crop) {
            this.crop = crop;
        }

        @Override
        public Position location() {
            return crop;
        }

        @Override
        public Map<ResourceId, Integer> workOnce() {
            harvested = true;
            return fields.harvest(crop);
        }

        @Override
        public boolean finished() {
            return harvested;
        }
    }

    private final class SowingSite implements Worksite {

        private final Position farmland;
        private boolean sown;

        SowingSite(Position farmland) {
            this.farmland = farmland;
        }

        @Override
        public Position location() {
            return farmland;
        }

        @Override
        public Map<ResourceId, Integer> workOnce() {
            sown = true;
            seeds.flatMap(Seeds::take).ifPresent(seed -> {
                if (!fields.sow(farmland, seed)) {
                    seeds.get().giveBack(seed);
                }
            });
            return Map.of();
        }

        @Override
        public boolean finished() {
            return sown;
        }
    }
}
