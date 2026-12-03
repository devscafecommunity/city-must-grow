package com.devscafe.citymustgrow.common;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Composition root shared by both loaders. Loader entry points only call {@link #bootstrap}
 * with their platform adapter; all wiring of ports to implementations happens here.
 */
public final class CityMustGrow {

    public static final Logger LOG = LoggerFactory.getLogger(CityMustGrowApi.MOD_ID);

    private CityMustGrow() {
    }

    public static void bootstrap(LoaderPlatform platform) {
        LOG.info("City Must Grow bootstrapping on {}", platform.loaderName());
    }
}
