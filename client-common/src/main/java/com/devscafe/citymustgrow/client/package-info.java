/**
 * Client-only presentation: rendering of custom actors, screens, HUD overlays and visual debug
 * (lot plan, threat map, routes). Reacts to the {@code protocol} payloads the server sends and
 * never decides anything about the simulation itself.
 *
 * <p>Depends only on vanilla client classes and {@code protocol}, never on a loader's client API
 * nor on {@code core}/{@code common}: the same code is shared verbatim by Fabric and NeoForge.
 */
package com.devscafe.citymustgrow.client;
