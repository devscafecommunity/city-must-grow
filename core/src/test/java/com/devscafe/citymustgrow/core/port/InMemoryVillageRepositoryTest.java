package com.devscafe.citymustgrow.core.port;

class InMemoryVillageRepositoryTest extends VillageRepositoryContract {

    @Override
    protected VillageRepository newRepository() {
        return new InMemoryVillageRepository();
    }
}
