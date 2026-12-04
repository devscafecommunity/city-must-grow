package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Map;
import java.util.stream.Stream;

/** Farming: harvest ripe crops one by one; the fields replant them in place. */
public final class CropHarvesting implements WorkSource {

    private final Fields fields;

    public CropHarvesting(Fields fields) {
        this.fields = fields;
    }

    @Override
    public Stream<Worksite> worksitesNear(Position around, int radius) {
        return fields.ripeCropsNear(around, radius).map(CropSite::new);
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
}
