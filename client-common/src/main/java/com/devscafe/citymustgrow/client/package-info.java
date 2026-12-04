/**
 * Client-only presentation: rendering of custom actors, screens, HUD overlays and visual debug
 * (lot plan, threat map, routes). Reacts to {@link com.devscafe.citymustgrow.protocol.Message
 * messages} the server sends; never decides anything about the simulation itself.
 *
 * <p>Depends only on vanilla client classes, never on a loader's client API: the same rendering
 * and screen code is shared verbatim by Fabric and NeoForge.
 */
package com.devscafe.citymustgrow.client;
