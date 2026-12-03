package com.devscafe.citymustgrow.common;

/** Port implemented by each loader module; the only loader-specific surface seen by common. */
public interface LoaderPlatform {

    String loaderName();
}
