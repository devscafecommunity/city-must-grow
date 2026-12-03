package com.devscafe.citymustgrow.api;

/**
 * Public, stable entry point of the City Must Grow extension API.
 *
 * <p>Everything in this module is pure Java and safe for other mods and data pack tooling to
 * depend on. Implementation details live in {@code core} and {@code common} and may change
 * without notice.
 */
public final class CityMustGrowApi {

    /** Namespace used for every identifier owned by the mod (data pack folders, commands). */
    public static final String MOD_ID = "citymustgrow";

    private CityMustGrowApi() {
    }
}
